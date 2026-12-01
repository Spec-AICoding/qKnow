/*
 * Copyright © 2025-present Jiangsu Qiantong Technology Co., Ltd.
 *
 * This file is part of qKnow Intelligent Agent Building Platform (Open Source Edition).
 *
 * qKnow is licensed under Apache License 2.0 with additional qKnow terms.
 * You may use qKnow for commercial purposes, but you may not remove, hide,
 * modify, or replace the qKnow logo, copyright notices, license notices,
 * or attribution information without a separate commercial license.
 *
 * White-label use, OEM distribution, rebranding, or presenting qKnow as
 * another product requires separate commercial authorization from
 * Jiangsu Qiantong Technology Co., Ltd.
 *
 * Business License: https://community.qknow.ai/business/policy.html
 * See the LICENSE file in the project root for full license information.
 */

package tech.qiantong.qknow.graph.nebula;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.vesoft.nebula.client.graph.data.Node;
import com.vesoft.nebula.client.graph.data.ResultSet;
import com.vesoft.nebula.client.graph.data.ValueWrapper;

import tech.qiantong.qknow.common.core.page.PageResult;
import tech.qiantong.qknow.graph.api.GraphId;
import tech.qiantong.qknow.graph.api.GraphQuery;
import tech.qiantong.qknow.graph.api.GraphStore;
import tech.qiantong.qknow.graph.api.GraphStoreException;
import tech.qiantong.qknow.neo4j.domain.DynamicEntity;
import tech.qiantong.qknow.neo4j.domain.relationship.DynamicEntityRelationship;
import tech.qiantong.qknow.neo4j.enums.Neo4jLabelEnum;

import lombok.extern.slf4j.Slf4j;

/**
 * NebulaGraph 版图存储实现。
 *
 * <p>
 * 实现约束（均已在目标实例上实测确认）：
 * </p>
 * <ul>
 * <li>一律使用 {@code MATCH (v)} 而不加 Tag
 * 约束：{@code MATCH (v:<Tag>) WHERE v.<Tag>.<col> == x}
 * 在该 Tag 无索引时直接报 {@code IndexNotFound}，而无限定的 {@code v.<Tag>.<col>} 谓词恒定可用；</li>
 * <li>{@code ORDER BY} 只接受投影列名，分页拆成「取 vid 列表 → 按 vid 取实体」两段；</li>
 * <li>{@code MATCH} 不支持 {@code SKIP}，只能 {@code LIMIT offset + size}
 * 后在应用层截取；</li>
 * <li>{@code UPDATE VERTEX} 一条语句只能更新一个 Tag，多 Tag 更新按 Tag 拆语句；</li>
 * <li>Nebula 无全局边 id，单条关系删除按 design D6 降级为 no-op + WARN。</li>
 * </ul>
 *
 * @author qknow
 */
@Slf4j
public class NebulaGraphStore implements GraphStore {

    private static final String ENGINE = "nebula";

    private static final String COUNT_ALIAS = "c";

    private static final String COL_START_ID = "startId";

    private static final String COL_START_NAME = "startName";

    private static final String COL_END_ID = "endId";

    private static final String COL_END_NAME = "endName";

    private static final String COL_RELATION_TYPE = "relationType";

    private static final String INDEX_FINISHED = "FINISHED";

    private static final int MAX_RETRY = 2;

    private static final long RETRY_BACKOFF_MS = 200L;

    private final NebulaSessionFactory sessionFactory;

    private final NebulaProperties properties;

    private final NebulaNqlBuilder nql;

    private final NebulaMapper mapper = new NebulaMapper();

    private final NebulaIndexGuard indexGuard;

    public NebulaGraphStore(NebulaSessionFactory sessionFactory, NebulaProperties properties) {
        this.sessionFactory = sessionFactory;
        this.properties = properties;
        this.nql = new NebulaNqlBuilder();
        this.indexGuard = new NebulaIndexGuard(sessionFactory);
        verifySchema();
    }

    @Override
    public String engine() {
        return ENGINE;
    }

    // ==================== 写入 ====================

    @Override
    public void saveAll(List<DynamicEntity> entities) {
        if (entities == null || entities.isEmpty()) {
            return;
        }
        List<NebulaMapper.VertexPlan> plans = new ArrayList<>(entities.size());
        for (DynamicEntity entity : entities) {
            plans.add(mapper.planFromEntity(entity));
        }
        writeVertices(plans);
    }

    @Override
    public void mergeCreateNode(String labelSpec, Map<String, Object> mergeAttributes, Map<String, Object> attributes) {
        writeVertices(Collections.singletonList(mapper.planFromMerge(labelSpec, mergeAttributes, attributes)));
    }

    @Override
    public void mergeRelationship(String label, Map<String, Object> startAttributes, Map<String, Object> endAttributes,
            String relationshipType, Map<String, Object> relationshipAttributes) {
        writeEdge(
                mapper.planEdgeByAttributes(startAttributes, endAttributes, relationshipType, relationshipAttributes));
    }

    @Override
    public void mergeRelationshipByIds(String label, Long startId, Long endId, String relationshipType,
            Map<String, Object> relationshipAttributes) {
        if (startId == null || endId == null) {
            throw new IllegalArgumentException("关系端点标识不能为空: startId=" + startId + ", endId=" + endId);
        }
        writeEdge(mapper.planEdge(startId, endId, relationshipType, relationshipAttributes));
    }

    // ==================== 顶点读取 ====================

    @Override
    public DynamicEntity findById(Long id) {
        if (id == null) {
            return null;
        }
        List<Node> nodes = queryNodes(nql.selectVertexById(id));
        return nodes.isEmpty() ? null : mapper.toEntity(nodes.get(0));
    }

    @Override
    public List<DynamicEntity> findAll() {
        List<Node> nodes = queryNodes(nql.selectVertices(properties.getQueryLimit()));
        warnIfTruncated(nodes.size(), "findAll");
        return toEntities(nodes);
    }

    @Override
    public List<DynamicEntity> findAllById(Iterable<Long> ids) {
        List<Long> vids = new ArrayList<>();
        if (ids != null) {
            for (Long id : ids) {
                if (id != null) {
                    vids.add(id);
                }
            }
        }
        if (vids.isEmpty()) {
            return new ArrayList<>();
        }
        List<DynamicEntity> entities = new ArrayList<>(vids.size());
        for (List<Long> slice : partition(vids, properties.getBatchSize())) {
            entities.addAll(toEntities(queryNodes(nql.selectVerticesByIds(slice))));
        }
        return entities;
    }

    @Override
    public List<DynamicEntity> findByAttributes(String attribute, Object value) {
        String column = NebulaSchema.canonicalProperty(attribute);
        List<String> owners = NebulaSchema.ownersOf(column);
        Object adapted = adapt(column, value);
        if (owners.isEmpty()) {
            // 非提升列：下推到 props_json 无法走索引，退化为全扫描 + 应用层过滤
            List<Node> nodes = queryNodes(nql.selectVertices(properties.getQueryLimit()));
            warnIfTruncated(nodes.size(), "findByAttributes(" + column + ")");
            List<Node> matched = new ArrayList<>();
            for (Node node : nodes) {
                if (valueEquals(adapted, mapper.toPropertyMap(node).get(column))) {
                    matched.add(node);
                }
            }
            return toEntities(matched);
        }
        Map<Long, Node> merged = new LinkedHashMap<>();
        for (String owner : owners) {
            NebulaNqlBuilder.Condition condition = new NebulaNqlBuilder.Condition()
                    .tag(owner)
                    .eq(owner, column, adapted);
            for (Node node : queryNodes(nql.selectVertices(condition, properties.getQueryLimit()))) {
                merged.putIfAbsent(node.getId().asLong(), node);
            }
        }
        return toEntities(new ArrayList<>(merged.values()));
    }

    @Override
    public List<DynamicEntity> find(GraphQuery query) {
        ConditionPlan plan = buildPlan(query);
        List<Node> nodes = queryNodes(nql.selectVertices(plan.condition, properties.getQueryLimit()));
        warnIfTruncated(nodes.size(), "find");
        nodes = applyResidual(nodes, plan, query);
        List<DynamicEntity> entities = toEntities(nodes);
        attachRelationships(entities);
        return entities;
    }

    @Override
    public PageResult<DynamicEntity> findPage(GraphQuery query) {
        int pageSize = query.getPageSize();
        if (pageSize <= 0) {
            List<DynamicEntity> all = find(query);
            return new PageResult<>(all, (long) all.size());
        }
        ConditionPlan plan = buildPlan(query);
        int offset = query.getOffset();
        long total;
        List<DynamicEntity> page;
        if (plan.fullyPushedDown(query)) {
            // 条件全部下推：先按 vid 排序取窗口，再按窗口取实体，分页精确
            total = queryCount(nql.countVertices(plan.condition));
            List<Long> vids = queryVids(nql.selectVertexIds(plan.condition, offset + pageSize));
            List<Long> window = slice(vids, offset, pageSize);
            page = toEntities(orderedNodes(window, fetchNodes(window)));
        } else {
            // 存在无法下推的条件：全量拉取后在应用层过滤再截取
            List<Node> nodes = queryNodes(nql.selectVertices(plan.condition, properties.getQueryLimit()));
            warnIfTruncated(nodes.size(), "findPage");
            nodes = applyResidual(nodes, plan, query);
            total = nodes.size();
            page = toEntities(slice(nodes, offset, pageSize));
        }
        attachRelationships(page);
        return new PageResult<>(page, total);
    }

    @Override
    public long count(GraphQuery query) {
        ConditionPlan plan = buildPlan(query);
        if (plan.fullyPushedDown(query)) {
            return queryCount(nql.countVertices(plan.condition));
        }
        List<Node> nodes = queryNodes(nql.selectVertices(plan.condition, properties.getQueryLimit()));
        warnIfTruncated(nodes.size(), "count");
        return applyResidual(nodes, plan, query).size();
    }

    @Override
    public long countByLabel(String label) {
        NebulaNqlBuilder.Condition condition = new NebulaNqlBuilder.Condition();
        String businessTag = businessTagOf(label);
        if (businessTag != null) {
            condition.tag(businessTag);
        }
        return queryCount(nql.countVertices(condition));
    }

    @Override
    public long countTriplets() {
        return queryCount(nql.countEdges());
    }

    @Override
    public long countDistinctRelationTypes() {
        return queryCount(nql.countDistinctRelationTypes());
    }

    @Override
    public List<Map<String, Object>> nodeListMap(GraphQuery query, Set<String> labels) {
        ConditionPlan plan = buildPlan(query);
        if (labels != null && !labels.isEmpty()) {
            plan.condition.tagOr(labels);
        }
        List<Node> nodes = queryNodes(nql.selectVertices(plan.condition, properties.getQueryLimit()));
        warnIfTruncated(nodes.size(), "nodeListMap");
        nodes = applyResidual(nodes, plan, query);
        List<Map<String, Object>> result = new ArrayList<>(nodes.size());
        for (Node node : nodes) {
            result.add(mapper.toNodeMap(node));
        }
        return result;
    }

    @Override
    public List<Map<String, Object>> relListMap(GraphQuery query, Set<String> labels) {
        ConditionPlan plan = buildPlan(query);
        if (labels != null && !labels.isEmpty()) {
            plan.condition.tagOr(labels);
        }
        List<Long> startVids = resolveVids(plan, query);
        if (startVids.isEmpty()) {
            return new ArrayList<>();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (List<Long> slice : partition(startVids, properties.getBatchSize())) {
            result.addAll(toRelMaps(nql.selectEdgesByStartIds(slice)));
        }
        return result;
    }

    // ==================== 更新与删除 ====================

    @Override
    public void updateAttributes(String label, Map<String, Object> conditions, Map<String, Object> attributes) {
        if (attributes == null || attributes.isEmpty()) {
            return;
        }
        String businessTag = businessTagOf(label);
        ConditionPlan plan = new ConditionPlan();
        if (businessTag != null) {
            plan.condition.tag(businessTag);
        }
        applyEquals(plan, conditions, businessTag);
        List<Long> vids = resolveVids(plan, null);
        if (vids.isEmpty()) {
            return;
        }

        Map<String, Map<String, Object>> byTag = new LinkedHashMap<>();
        Map<String, Object> residual = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : attributes.entrySet()) {
            String column = NebulaSchema.canonicalProperty(entry.getKey());
            String owner = NebulaSchema.ownerTagOf(column, businessTag);
            if (owner == null) {
                residual.put(column, entry.getValue());
            } else {
                byTag.computeIfAbsent(owner, key -> new LinkedHashMap<>()).put(column, entry.getValue());
            }
        }

        Map<Long, Node> nodes = residual.isEmpty() ? Collections.emptyMap() : fetchNodes(vids);
        for (Long vid : vids) {
            for (Map.Entry<String, Map<String, Object>> entry : byTag.entrySet()) {
                execute(nql.updateVertex(vid, entry.getKey(), entry.getValue()));
            }
            if (!residual.isEmpty()) {
                mergeResidualJson(vid, nodes.get(vid), residual);
            }
        }
    }

    @Override
    public int deleteNodeAttributeById(Long id, String attributeKey) {
        if (id == null) {
            return 0;
        }
        Node node = fetchNode(id);
        if (node == null) {
            return 0;
        }
        String column = NebulaSchema.canonicalProperty(attributeKey);
        for (String tag : orderedTags(tagNamesOf(node))) {
            if (NebulaSchema.promotedColumns(tag).contains(column)) {
                Map<String, Object> values = new LinkedHashMap<>();
                values.put(column, null);
                execute(nql.updateVertex(id, tag, values));
                return 1;
            }
        }
        boolean removed = false;
        for (String tag : tagNamesOf(node)) {
            Map<String, Object> json = readPropsJson(node, tag);
            if (json.remove(column) == null) {
                continue;
            }
            Map<String, Object> values = new LinkedHashMap<>();
            values.put(NebulaSchema.COL_PROPS_JSON, JSON.toJSONString(json));
            execute(nql.updateVertex(id, tag, values));
            removed = true;
        }
        return removed ? 1 : 0;
    }

    @Override
    public void deleteNodeById(Long id) {
        if (id == null) {
            return;
        }
        execute(nql.deleteVertices(Collections.singletonList(id)));
    }

    @Override
    public void deleteNodeByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        for (List<Long> slice : partition(ids, properties.getBatchSize())) {
            execute(nql.deleteVertices(slice));
        }
    }

    @Override
    public int deleteNodeByAttributes(String label, Map<String, Object> conditions) {
        String businessTag = businessTagOf(label);
        ConditionPlan plan = new ConditionPlan();
        if (businessTag != null) {
            plan.condition.tag(businessTag);
        }
        applyEquals(plan, conditions, businessTag);
        List<Long> vids = resolveVids(plan, null);
        if (vids.isEmpty()) {
            return 0;
        }
        deleteNodeByIds(vids);
        return vids.size();
    }

    @Override
    public void deleteRelationshipById(Long relationshipId) {
        // Nebula 无全局边 id，design D6：降级为 no-op，返回成功以免中断前端 await 链路
        log.warn("Nebula 模式不支持按关系标识删除单条边，已忽略: relationshipId={}", relationshipId);
    }

    @Override
    public void deleteRelationshipsByIds(List<Long> relationshipIds) {
        log.warn("Nebula 模式不支持按关系标识批量删除边，已忽略: relationshipIds={}", relationshipIds);
    }

    // ==================== 写入辅助 ====================

    private void writeVertices(List<NebulaMapper.VertexPlan> plans) {
        Map<String, VertexGroup> groups = new LinkedHashMap<>();
        for (NebulaMapper.VertexPlan plan : plans) {
            long vid = plan.getVid();
            plan.getTagValues().forEach((tag, values) -> {
                if (values == null || values.isEmpty()) {
                    return;
                }
                List<String> columns = new ArrayList<>(values.keySet());
                Collections.sort(columns);
                String groupKey = tag + "|" + String.join(",", columns);
                VertexGroup group = groups.computeIfAbsent(groupKey, key -> new VertexGroup(tag, columns));
                List<Object> row = new ArrayList<>(columns.size());
                for (String column : columns) {
                    row.add(values.get(column));
                }
                group.rows.add(new NebulaNqlBuilder.VertexRow(vid, row));
            });
        }
        for (VertexGroup group : groups.values()) {
            for (List<NebulaNqlBuilder.VertexRow> slice : partition(group.rows, properties.getBatchSize())) {
                execute(nql.insertVertices(group.tag, group.columns, slice));
            }
        }
    }

    private void writeEdge(NebulaMapper.EdgePlan plan) {
        execute(nql.insertEdge(plan.getStartVid(), plan.getEndVid(), plan.getRank(), plan.getProperties()));
    }

    /**
     * 把未提升属性合并进顶点的 {@code props_json}。
     */
    private void mergeResidualJson(Long vid, Node node, Map<String, Object> residual) {
        if (node == null) {
            node = fetchNode(vid);
        }
        if (node == null || tagNamesOf(node).isEmpty()) {
            log.warn("更新属性时顶点不存在，已跳过: vid={}", vid);
            return;
        }
        for (String tag : tagNamesOf(node)) {
            Map<String, Object> json = readPropsJson(node, tag);
            json.putAll(residual);
            Map<String, Object> values = new LinkedHashMap<>();
            values.put(NebulaSchema.COL_PROPS_JSON, JSON.toJSONString(json));
            execute(nql.updateVertex(vid, tag, values));
        }
    }

    // ==================== 查询辅助 ====================

    /**
     * 按查询条件构建下推谓词，无法下推的属性留在 {@code residual} 交由应用层过滤。
     */
    private ConditionPlan buildPlan(GraphQuery query) {
        ConditionPlan plan = new ConditionPlan();
        String businessTag = businessTagOf(query.getLabel());
        if (businessTag != null) {
            plan.condition.tag(businessTag);
        }
        applyEquals(plan, query.getEquals(), businessTag);
        return plan;
    }

    private void applyEquals(ConditionPlan plan, Map<String, Object> conditions, String businessTag) {
        if (conditions == null || conditions.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Object> entry : conditions.entrySet()) {
            String column = NebulaSchema.canonicalProperty(entry.getKey());
            String owner = NebulaSchema.ownerTagOf(column, businessTag);
            if (owner == null) {
                plan.residual.put(column, entry.getValue());
            } else {
                plan.condition.eq(owner, column, adapt(column, entry.getValue()));
            }
        }
    }

    /**
     * 应用层过滤：未提升属性与模糊匹配。
     */
    private List<Node> applyResidual(List<Node> nodes, ConditionPlan plan, GraphQuery query) {
        boolean hasLike = query != null && query.getLikeProperty() != null && query.getLikeValue() != null;
        if (plan.residual.isEmpty() && !hasLike) {
            return nodes;
        }
        String likeColumn = hasLike ? NebulaSchema.canonicalProperty(query.getLikeProperty()) : null;
        List<Node> filtered = new ArrayList<>();
        for (Node node : nodes) {
            Map<String, Object> values = mapper.toPropertyMap(node);
            boolean matched = true;
            for (Map.Entry<String, Object> entry : plan.residual.entrySet()) {
                if (!valueEquals(adapt(entry.getKey(), entry.getValue()), values.get(entry.getKey()))) {
                    matched = false;
                    break;
                }
            }
            if (matched && hasLike) {
                Object actual = values.get(likeColumn);
                matched = actual != null
                        && String.valueOf(actual).contains(String.valueOf(query.getLikeValue()));
            }
            if (matched) {
                filtered.add(node);
            }
        }
        return filtered;
    }

    /**
     * 解析满足条件的起点标识集合；条件无法完全下推时先取实体再过滤。
     */
    private List<Long> resolveVids(ConditionPlan plan, GraphQuery query) {
        if (plan.fullyPushedDown(query)) {
            return queryVids(nql.selectVertexIds(plan.condition, properties.getQueryLimit()));
        }
        List<Node> nodes = queryNodes(nql.selectVertices(plan.condition, properties.getQueryLimit()));
        warnIfTruncated(nodes.size(), "resolveVids");
        nodes = applyResidual(nodes, plan, query);
        List<Long> vids = new ArrayList<>(nodes.size());
        for (Node node : nodes) {
            vids.add(node.getId().asLong());
        }
        return vids;
    }

    private List<Map<String, Object>> toRelMaps(NebulaNqlBuilder.Statement statement) {
        ResultSet resultSet = execute(statement);
        List<Map<String, Object>> result = new ArrayList<>(resultSet.rowsSize());
        for (int i = 0; i < resultSet.rowsSize(); i++) {
            ResultSet.Record record = resultSet.rowValues(i);
            Long startId = asLong(record.get(COL_START_ID));
            Long endId = asLong(record.get(COL_END_ID));
            String relationType = asString(record.get(COL_RELATION_TYPE));
            if (startId == null || endId == null || relationType == null) {
                continue;
            }
            Map<String, Object> map = new LinkedHashMap<>();
            map.put(COL_START_ID, startId);
            map.put(COL_END_ID, endId);
            map.put(COL_START_NAME, asString(record.get(COL_START_NAME)));
            map.put(COL_END_NAME, asString(record.get(COL_END_NAME)));
            // Nebula 无全局边 id，按 D6 由 (起点, 终点, 关系类型) 派生，仅用于展示
            map.put("id", GraphId.edgeId(startId, endId, relationType));
            map.put(COL_RELATION_TYPE, relationType);
            result.add(map);
        }
        return result;
    }

    /**
     * 为顶点装配 {@code relationshipEntityMap}，保持与 Neo4j 侧
     * {@code OPTIONAL MATCH (n)-[r]->(related)} 一致的出边语义。
     */
    private void attachRelationships(List<DynamicEntity> entities) {
        if (entities == null || entities.isEmpty()) {
            return;
        }
        Map<Long, DynamicEntity> byId = new LinkedHashMap<>();
        for (DynamicEntity entity : entities) {
            if (entity.getId() != null) {
                byId.putIfAbsent(entity.getId(), entity);
            }
        }
        if (byId.isEmpty()) {
            return;
        }
        for (List<Long> slice : partition(new ArrayList<>(byId.keySet()), properties.getBatchSize())) {
            ResultSet resultSet = execute(nql.selectEdgesByStartIds(slice));
            for (int i = 0; i < resultSet.rowsSize(); i++) {
                ResultSet.Record record = resultSet.rowValues(i);
                Long startId = asLong(record.get(COL_START_ID));
                Long endId = asLong(record.get(COL_END_ID));
                String relationType = asString(record.get(COL_RELATION_TYPE));
                DynamicEntity start = startId == null ? null : byId.get(startId);
                if (start == null || endId == null || relationType == null) {
                    continue;
                }
                DynamicEntity endNode = new DynamicEntity();
                endNode.setId(endId);
                Map<String, Object> endProperties = new LinkedHashMap<>();
                String endName = asString(record.get(COL_END_NAME));
                // Convert 会直接读取 endNode.dynamicProperties 的 name，缺省补空串避免空指针
                endProperties.put(NebulaSchema.COL_NAME, endName == null ? "" : endName);
                endNode.setDynamicProperties(endProperties);

                DynamicEntityRelationship relationship = new DynamicEntityRelationship();
                relationship.setId(GraphId.edgeId(startId, endId, relationType));
                relationship.setEndNode(endNode);

                Map<String, List<DynamicEntityRelationship>> relationshipMap = start.getRelationshipEntityMap();
                if (relationshipMap == null) {
                    relationshipMap = new LinkedHashMap<>();
                    start.setRelationshipEntityMap(relationshipMap);
                }
                relationshipMap.computeIfAbsent(relationType, key -> new ArrayList<>()).add(relationship);
            }
        }
    }

    // ==================== 执行与结果解析 ====================

    private ResultSet execute(NebulaNqlBuilder.Statement statement) {
        RuntimeException last = null;
        for (int attempt = 0; attempt <= MAX_RETRY; attempt++) {
            try {
                return sessionFactory.executeChecked(statement.getNql(), statement.getParams());
            } catch (RuntimeException e) {
                last = e;
                if (attempt == MAX_RETRY) {
                    break;
                }
                log.warn("Nebula 语句执行失败，准备重试({}/{}): {}", attempt + 1, MAX_RETRY, e.getMessage());
                sleepQuietly(RETRY_BACKOFF_MS * (attempt + 1));
            }
        }
        throw last == null ? new GraphStoreException("Nebula 语句执行失败") : last;
    }

    private List<Node> queryNodes(NebulaNqlBuilder.Statement statement) {
        ResultSet resultSet = execute(statement);
        List<Node> nodes = new ArrayList<>(resultSet.rowsSize());
        for (int i = 0; i < resultSet.rowsSize(); i++) {
            Node node = toNode(resultSet.rowValues(i));
            if (node != null) {
                nodes.add(node);
            }
        }
        return nodes;
    }

    private Map<Long, Node> fetchNodes(Collection<Long> vids) {
        Map<Long, Node> nodes = new LinkedHashMap<>();
        if (vids == null || vids.isEmpty()) {
            return nodes;
        }
        for (List<Long> slice : partition(new ArrayList<>(vids), properties.getBatchSize())) {
            for (Node node : queryNodes(nql.selectVerticesByIds(slice))) {
                nodes.put(node.getId().asLong(), node);
            }
        }
        return nodes;
    }

    private Node fetchNode(long vid) {
        List<Node> nodes = queryNodes(nql.selectVertexById(vid));
        return nodes.isEmpty() ? null : nodes.get(0);
    }

    private List<Long> queryVids(NebulaNqlBuilder.Statement statement) {
        ResultSet resultSet = execute(statement);
        List<Long> vids = new ArrayList<>(resultSet.rowsSize());
        for (int i = 0; i < resultSet.rowsSize(); i++) {
            Long vid = asLong(resultSet.rowValues(i).get(NebulaNqlBuilder.VID_ALIAS));
            if (vid != null) {
                vids.add(vid);
            }
        }
        return vids;
    }

    private long queryCount(NebulaNqlBuilder.Statement statement) {
        ResultSet resultSet = execute(statement);
        if (resultSet.rowsSize() == 0) {
            return 0L;
        }
        Long value = asLong(resultSet.rowValues(0).get(COUNT_ALIAS));
        return value == null ? 0L : value;
    }

    private List<DynamicEntity> toEntities(List<Node> nodes) {
        List<DynamicEntity> entities = new ArrayList<>(nodes.size());
        for (Node node : nodes) {
            entities.add(mapper.toEntity(node));
        }
        return entities;
    }

    /**
     * 按给定顺序重排实体，用于「先取 vid 再取实体」的分页路径。
     */
    private List<Node> orderedNodes(List<Long> orderedVids, Map<Long, Node> nodes) {
        List<Node> result = new ArrayList<>(orderedVids.size());
        for (Long vid : orderedVids) {
            Node node = nodes.get(vid);
            if (node != null) {
                result.add(node);
            }
        }
        return result;
    }

    private static Node toNode(ResultSet.Record record) {
        ValueWrapper value = record.get("v");
        if (value == null || value.isNull() || !value.isVertex()) {
            return null;
        }
        try {
            return value.asNode();
        } catch (Exception e) {
            return null;
        }
    }

    // ==================== Schema 自检 ====================

    /**
     * 启动自检：标签枚举与 {@code NebulaSchema} 登记表必须一一对应，Space 中必须已建好四个 Tag。
     */
    private void verifySchema() {
        Set<String> declaredByEnum = new LinkedHashSet<>();
        for (Neo4jLabelEnum label : Neo4jLabelEnum.values()) {
            declaredByEnum.add(label.getLabel());
        }
        Set<String> registered = new LinkedHashSet<>(NebulaSchema.tags());

        Set<String> missingInRegistry = new LinkedHashSet<>(declaredByEnum);
        missingInRegistry.removeAll(registered);
        Set<String> extraInRegistry = new LinkedHashSet<>(registered);
        extraInRegistry.removeAll(declaredByEnum);
        if (!missingInRegistry.isEmpty() || !extraInRegistry.isEmpty()) {
            throw new GraphStoreException("标签枚举与 NebulaSchema 登记表不一致：枚举缺登记=" + missingInRegistry
                    + "，登记多出=" + extraInRegistry + "，请同步 sql/nebula/02_tag_edge.ngql");
        }

        ResultSet resultSet = sessionFactory.executeChecked("SHOW TAGS");
        Set<String> actual = new LinkedHashSet<>();
        for (int i = 0; i < resultSet.rowsSize(); i++) {
            String name = asString(resultSet.rowValues(i).get("Name"));
            if (name != null) {
                actual.add(name);
            }
        }
        Set<String> absent = new LinkedHashSet<>(registered);
        absent.removeAll(actual);
        if (!absent.isEmpty()) {
            throw new GraphStoreException("Nebula Space 缺少 Tag: " + absent + "（实际 Tag: " + actual
                    + "），请先执行 sql/nebula/02_tag_edge.ngql，系统不会自动建表");
        }

        for (String tag : NebulaSchema.tags()) {
            for (String column : NebulaSchema.promotedColumns(tag)) {
                String indexName = NebulaSchema.indexOf(tag, column);
                if (indexName == null) {
                    continue;
                }
                String status = indexGuard.statusOf(indexName, false);
                if (!INDEX_FINISHED.equalsIgnoreCase(status)) {
                    // 查询不依赖索引（无 Tag 约束的限定谓词恒定可用），索引只影响性能，故不阻断启动
                    log.warn("Nebula 索引未就绪: tag={}, column={}, index={}, status={}，"
                            + "请执行 sql/nebula/03_index.ngql 并完成 REBUILD", tag, column, indexName, status);
                }
            }
        }
        log.info("Nebula Schema 自检通过: space={}, tags={}", properties.getSpace(), registered);
    }

    // ==================== 通用工具 ====================

    private void warnIfTruncated(int size, String operation) {
        if (size >= properties.getQueryLimit()) {
            log.warn("Nebula {} 的结果达到硬上限 {}，已截断，建议缩小查询范围", operation, properties.getQueryLimit());
        }
    }

    /**
     * 数值列遇到字符串标量时转 {@code Long}，避免「写入 int64、过滤传字符串」导致恒不命中。
     */
    private static Object adapt(String column, Object value) {
        if (value == null || !NebulaSchema.isNumericColumn(column)) {
            return value;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        String text = String.valueOf(value).trim();
        if (!text.isEmpty() && text.matches("-?\\d+")) {
            try {
                return Long.valueOf(text);
            } catch (NumberFormatException e) {
                return value;
            }
        }
        return value;
    }

    private static boolean valueEquals(Object expected, Object actual) {
        if (expected == null || actual == null) {
            return false;
        }
        if (expected instanceof Number && actual instanceof Number) {
            return ((Number) expected).longValue() == ((Number) actual).longValue();
        }
        return String.valueOf(expected).equals(String.valueOf(actual));
    }

    private static String businessTagOf(String label) {
        if (label == null || label.isBlank()) {
            return null;
        }
        String business = null;
        for (String tag : NebulaSchema.vertexTags(label)) {
            if (!NebulaSchema.TAG_DYNAMIC_ENTITY.equals(tag)) {
                business = tag;
            }
        }
        return business;
    }

    private static List<String> orderedTags(Collection<String> tagNames) {
        List<String> ordered = new ArrayList<>();
        if (tagNames == null) {
            return ordered;
        }
        for (String tag : tagNames) {
            if (!NebulaSchema.TAG_DYNAMIC_ENTITY.equals(tag)) {
                ordered.add(tag);
            }
        }
        if (tagNames.contains(NebulaSchema.TAG_DYNAMIC_ENTITY)) {
            ordered.add(NebulaSchema.TAG_DYNAMIC_ENTITY);
        }
        return ordered;
    }

    /**
     * 读取顶点的 Tag 名集合。
     *
     * <p>
     * 当前客户端把这些访问器声明为抛出 {@code UnsupportedEncodingException}，
     * 统一在此转成 {@link GraphStoreException}，避免异常扩散到每个调用点。
     * </p>
     */
    private static List<String> tagNamesOf(Node node) {
        try {
            return node.tagNames();
        } catch (Exception e) {
            throw new GraphStoreException("读取 Nebula 顶点的 Tag 失败", e);
        }
    }

    private static Map<String, ValueWrapper> propertiesOf(Node node, String tag) {
        try {
            return node.properties(tag);
        } catch (Exception e) {
            throw new GraphStoreException("读取 Nebula 顶点属性失败: tag=" + tag, e);
        }
    }

    private static Map<String, Object> readPropsJson(Node node, String tag) {
        Map<String, ValueWrapper> tagProperties = propertiesOf(node, tag);
        if (tagProperties == null) {
            return new LinkedHashMap<>();
        }
        ValueWrapper raw = tagProperties.get(NebulaSchema.COL_PROPS_JSON);
        if (raw == null || raw.isNull()) {
            return new LinkedHashMap<>();
        }
        try {
            JSONObject json = JSON.parseObject(raw.asString());
            return json == null ? new LinkedHashMap<>() : new LinkedHashMap<>(json);
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    private static Long asLong(ValueWrapper value) {
        if (value == null || value.isNull()) {
            return null;
        }
        try {
            return value.asLong();
        } catch (Exception e) {
            return null;
        }
    }

    private static String asString(ValueWrapper value) {
        if (value == null || value.isNull()) {
            return null;
        }
        try {
            return value.asString();
        } catch (Exception e) {
            return value.toString();
        }
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static <T> List<List<T>> partition(List<T> values, int size) {
        int chunk = Math.max(1, size);
        List<List<T>> slices = new ArrayList<>();
        for (int i = 0; i < values.size(); i += chunk) {
            slices.add(new ArrayList<>(values.subList(i, Math.min(values.size(), i + chunk))));
        }
        return slices;
    }

    private static <T> List<T> slice(List<T> values, int offset, int size) {
        if (offset >= values.size()) {
            return new ArrayList<>();
        }
        int end = size <= 0 ? values.size() : Math.min(values.size(), offset + size);
        return new ArrayList<>(values.subList(offset, end));
    }

    /**
     * 查询条件计划：可下推谓词 + 需应用层过滤的残余条件。
     */
    private static final class ConditionPlan {

        private final NebulaNqlBuilder.Condition condition = new NebulaNqlBuilder.Condition();

        private final Map<String, Object> residual = new LinkedHashMap<>();

        private boolean fullyPushedDown(GraphQuery query) {
            boolean hasLike = query != null && query.getLikeProperty() != null && query.getLikeValue() != null;
            return residual.isEmpty() && !hasLike;
        }
    }

    /**
     * 同构写入分组：相同 Tag 与相同列集合的顶点合并进同一条 {@code INSERT VERTEX}。
     */
    private static final class VertexGroup {

        private final String tag;

        private final List<String> columns;

        private final List<NebulaNqlBuilder.VertexRow> rows = new ArrayList<>();

        private VertexGroup(String tag, List<String> columns) {
            this.tag = tag;
            this.columns = columns;
        }
    }
}
