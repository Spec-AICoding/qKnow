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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.vesoft.nebula.client.graph.data.Node;
import com.vesoft.nebula.client.graph.data.ValueWrapper;

import tech.qiantong.qknow.graph.api.GraphId;
import tech.qiantong.qknow.graph.api.GraphStoreException;
import tech.qiantong.qknow.neo4j.domain.DynamicEntity;

/**
 * {@code DynamicEntity} 与 Nebula 顶点之间的双向映射。
 *
 * <p>
 * 职责边界：
 * </p>
 * <ul>
 * <li>列分区（design D4）：公共属性落 {@code DynamicEntity}，业务属性落业务 Tag，
 * 清单外属性统一序列化进 {@code props_json}；</li>
 * <li>顶点标识派生（design D5）：业务键做 SHA-256 取高 63 位，保证写入幂等；</li>
 * <li>键名保持不变：存储层保留写入时的原始属性名，驼峰转换仍由 {@code Convert} 承担。</li>
 * </ul>
 *
 * @author qknow
 */
public class NebulaMapper {

    /**
     * 与 Neo4j 侧
     * {@code @CompositeProperty(prefix = "dynamic_properties", delimiter = "_")}
     * 保持一致的前缀，保证 {@code nodeListMap} 的 key 在两套引擎下同名。
     */
    public static final String DYNAMIC_PROPERTY_PREFIX = "dynamic_properties_";

    /**
     * 驼峰别名，仅用于派生业务键时兼容未归一化的入参。
     */
    private static final String ALIAS_PARAGRAPH_INDEX = "paragraphIndex";

    /**
     * 顶点写入计划。
     */
    public static final class VertexPlan {

        private final long vid;

        private final Map<String, Map<String, Object>> tagValues;

        VertexPlan(long vid, Map<String, Map<String, Object>> tagValues) {
            this.vid = vid;
            this.tagValues = tagValues;
        }

        public long getVid() {
            return vid;
        }

        public Map<String, Map<String, Object>> getTagValues() {
            return tagValues;
        }

        public List<String> tags() {
            return new ArrayList<>(tagValues.keySet());
        }
    }

    /**
     * 边写入计划。
     */
    public static final class EdgePlan {

        private final long startVid;

        private final long endVid;

        private final String relationshipType;

        private final int rank;

        private final Map<String, Object> properties;

        EdgePlan(long startVid, long endVid, String relationshipType, int rank, Map<String, Object> properties) {
            this.startVid = startVid;
            this.endVid = endVid;
            this.relationshipType = relationshipType;
            this.rank = rank;
            this.properties = properties;
        }

        public long getStartVid() {
            return startVid;
        }

        public long getEndVid() {
            return endVid;
        }

        public String getRelationshipType() {
            return relationshipType;
        }

        public int getRank() {
            return rank;
        }

        public Map<String, Object> getProperties() {
            return properties;
        }
    }

    // ==================== 写入映射 ====================

    /**
     * 将实体（{@code saveAll} 路径）转换为顶点写入计划。
     */
    public VertexPlan planFromEntity(DynamicEntity entity) {
        Map<String, Object> properties = new LinkedHashMap<>();
        putIfNotNull(properties, NebulaSchema.COL_NAME, entity.getName());
        putIfNotNull(properties, NebulaSchema.COL_RELEASE_STATUS, entity.getReleaseStatus());
        putIfNotNull(properties, NebulaSchema.COL_GRAPH_ID, entity.getGraphId());
        if (entity.getDynamicProperties() != null) {
            properties.putAll(entity.getDynamicProperties());
        }

        List<String> tags = NebulaSchema.vertexTags(labelSpecOf(entity.getLabels()));
        long vid = entity.getId() != null ? entity.getId() : GraphId.vid(requireBusinessKey(properties));
        entity.setId(vid);
        return new VertexPlan(vid, partition(tags, properties));
    }

    /**
     * 将合并键与待写属性（{@code mergeCreateNode} 路径）转换为顶点写入计划。
     *
     * @param labelSpec  Neo4j 风格标签串，例如 {@code "DynamicEntity:ExtUnStruck"}
     * @param mergeKeys  参与顶点标识派生的合并键
     * @param attributes 待写入属性
     */
    public VertexPlan planFromMerge(String labelSpec, Map<String, Object> mergeKeys, Map<String, Object> attributes) {
        List<String> tags = NebulaSchema.vertexTags(labelSpec);
        Map<String, Object> merged = new LinkedHashMap<>();
        if (mergeKeys != null) {
            merged.putAll(mergeKeys);
        }
        if (attributes != null) {
            merged.putAll(attributes);
        }

        String businessKey = businessKey(mergeKeys);
        if (businessKey == null) {
            businessKey = businessKey(merged);
        }
        if (businessKey == null) {
            throw new IllegalArgumentException("无法派生顶点标识，合并键: " + keySetOf(mergeKeys)
                    + "，属性键: " + keySetOf(attributes));
        }
        return new VertexPlan(GraphId.vid(businessKey), partition(tags, merged));
    }

    /**
     * 将两个端点属性转换为按标识写入的边计划。
     */
    public EdgePlan planEdgeByAttributes(Map<String, Object> startAttributes, Map<String, Object> endAttributes,
            String relationshipType, Map<String, Object> relationshipAttributes) {
        String startKey = businessKey(startAttributes);
        String endKey = businessKey(endAttributes);
        if (startKey == null || endKey == null) {
            throw new IllegalArgumentException("关系端点缺少业务键，无法派生顶点标识，起点: "
                    + keySetOf(startAttributes) + "，终点: " + keySetOf(endAttributes));
        }
        return planEdge(GraphId.vid(startKey), GraphId.vid(endKey), relationshipType, relationshipAttributes);
    }

    /**
     * 按标识生成边计划。
     *
     * <p>
     * Nebula 的边由 {@code (src, dst, rank, edge_type)} 唯一确定，rank 由业务关系名派生，
     * 保证同一对端点上的不同关系类型互不覆盖，同类型关系重复写入天然幂等（design D6）。
     * </p>
     */
    public EdgePlan planEdge(long startVid, long endVid, String relationshipType,
            Map<String, Object> relationshipAttributes) {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put(NebulaSchema.EDGE_COL_REL_TYPE, relationshipType);
        Map<String, Object> residual = new LinkedHashMap<>();
        if (relationshipAttributes != null) {
            relationshipAttributes.forEach((key, value) -> {
                if (value != null) {
                    residual.put(NebulaSchema.canonicalProperty(key), value);
                }
            });
        }
        if (!residual.isEmpty()) {
            properties.put(NebulaSchema.COL_PROPS_JSON, JSON.toJSONString(residual));
        }
        return new EdgePlan(startVid, endVid, relationshipType,
                NebulaSchema.edgeRankOf(relationshipType), properties);
    }

    // ==================== 读取映射 ====================

    /**
     * 将 Nebula 顶点还原为实体：合并多 Tag 属性，展开 {@code props_json}。
     */
    public DynamicEntity toEntity(Node node) {
        DynamicEntity entity = new DynamicEntity();
        entity.setId(node.getId().asLong());

        Set<String> labels = new LinkedHashSet<>();
        labels.add(NebulaSchema.TAG_DYNAMIC_ENTITY);
        Map<String, Object> dynamicProperties = new LinkedHashMap<>();

        for (String tag : tagNamesOf(node)) {
            if (!NebulaSchema.TAG_DYNAMIC_ENTITY.equals(tag)) {
                labels.add(tag);
            }
            Map<String, ValueWrapper> properties = propertiesOf(node, tag);
            if (properties == null) {
                continue;
            }
            for (Map.Entry<String, ValueWrapper> entry : properties.entrySet()) {
                String column = entry.getKey();
                if (NebulaSchema.COL_PROPS_JSON.equals(column)) {
                    mergeJson(dynamicProperties, plain(entry.getValue()));
                    continue;
                }
                Object value = plain(entry.getValue());
                if (value == null) {
                    continue;
                }
                if (NebulaSchema.COL_NAME.equals(column)) {
                    entity.setName(String.valueOf(value));
                } else if (NebulaSchema.COL_RELEASE_STATUS.equals(column)) {
                    entity.setReleaseStatus(asInteger(value));
                } else if (NebulaSchema.COL_GRAPH_ID.equals(column)) {
                    entity.setGraphId(asLong(value));
                }
                dynamicProperties.put(column, value);
            }
        }

        entity.setLabels(labels);
        entity.setDynamicProperties(dynamicProperties);
        return entity;
    }

    /**
     * 将 Nebula 顶点投影为前端结构：{@code id} + {@code dynamic_properties_*}。
     *
     * <p>
     * key 与 Neo4j 的 {@code node.asMap()} 保持一致，避免前端契约分叉。
     * </p>
     */
    public Map<String, Object> toNodeMap(Node node) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", node.getId().asLong());
        for (String tag : tagNamesOf(node)) {
            Map<String, ValueWrapper> properties = propertiesOf(node, tag);
            if (properties == null) {
                continue;
            }
            for (Map.Entry<String, ValueWrapper> entry : properties.entrySet()) {
                String column = entry.getKey();
                Object value = plain(entry.getValue());
                if (value == null) {
                    continue;
                }
                if (NebulaSchema.COL_PROPS_JSON.equals(column)) {
                    JSONObject json = parseJson(value);
                    if (json != null) {
                        json.forEach((key, innerValue) -> map.put(DYNAMIC_PROPERTY_PREFIX + key, innerValue));
                    }
                    continue;
                }
                map.put(DYNAMIC_PROPERTY_PREFIX + column, value);
            }
        }
        return map;
    }

    /**
     * 展开顶点的全部逻辑属性（提升列 + {@code props_json}），用于应用层过滤。
     */
    public Map<String, Object> toPropertyMap(Node node) {
        Map<String, Object> properties = new LinkedHashMap<>();
        for (String tag : tagNamesOf(node)) {
            Map<String, ValueWrapper> tagProperties = propertiesOf(node, tag);
            if (tagProperties == null) {
                continue;
            }
            for (Map.Entry<String, ValueWrapper> entry : tagProperties.entrySet()) {
                String column = entry.getKey();
                Object value = plain(entry.getValue());
                if (value == null) {
                    continue;
                }
                if (NebulaSchema.COL_PROPS_JSON.equals(column)) {
                    mergeJson(properties, value);
                    continue;
                }
                properties.put(column, value);
            }
        }
        return properties;
    }

    // ==================== 通用工具 ====================

    /**
     * 从属性集派生业务键；无法识别时返回 {@code null}。
     *
     * <p>
     * 结构化：{@code table_name|primary_key_data|task_id}；
     * 非结构化：{@code name|task_id|doc_id|paragraph_index|entity_type}。
     * </p>
     */
    public static String businessKey(Map<String, Object> properties) {
        if (properties == null || properties.isEmpty()) {
            return null;
        }
        Object taskId = properties.get(NebulaSchema.COL_TASK_ID);
        Object tableName = properties.get(NebulaSchema.COL_TABLE_NAME);
        if (taskId != null && tableName != null) {
            return GraphId.structuredKey(tableName, properties.get(NebulaSchema.COL_PRIMARY_KEY_DATA), taskId);
        }
        Object docId = properties.get(NebulaSchema.COL_DOC_ID);
        Object paragraphIndex = properties.containsKey(NebulaSchema.COL_PARAGRAPH_INDEX)
                ? properties.get(NebulaSchema.COL_PARAGRAPH_INDEX)
                : properties.get(ALIAS_PARAGRAPH_INDEX);
        Object entityType = properties.get(NebulaSchema.COL_ENTITY_TYPE);
        Object name = properties.get(NebulaSchema.COL_NAME);
        if (taskId != null && docId != null && entityType != null && name != null) {
            return GraphId.unstructuredKey(name, taskId, docId, paragraphIndex, entityType);
        }
        return null;
    }

    /**
     * 读取顶点的 Tag 名集合。
     *
     * <p>
     * 客户端把该访问器声明为抛出 {@code UnsupportedEncodingException}，
     * 统一在此转为 {@link GraphStoreException}，避免异常扩散到每个调用点。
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

    /**
     * 将 {@link ValueWrapper} 转为普通 Java 值；{@code NULL} 返回 {@code null}。
     */
    public static Object plain(ValueWrapper value) {
        if (value == null || value.isNull()) {
            return null;
        }
        try {
            if (value.isBoolean()) {
                return value.asBoolean();
            }
            if (value.isLong()) {
                return value.asLong();
            }
            if (value.isDouble()) {
                return value.asDouble();
            }
            if (value.isString()) {
                return value.asString();
            }
            if (value.isList()) {
                List<Object> list = new ArrayList<>();
                value.asList().forEach(item -> list.add(plain(item)));
                return list;
            }
            if (value.isSet()) {
                List<Object> list = new ArrayList<>();
                value.asSet().forEach(item -> list.add(plain(item)));
                return list;
            }
            if (value.isMap()) {
                Map<String, Object> map = new LinkedHashMap<>();
                value.asMap().forEach((key, item) -> map.put(key, plain(item)));
                return map;
            }
            if (value.isDate()) {
                return value.asDate().toString();
            }
            if (value.isDateTime()) {
                return value.asDateTime().toString();
            }
            return value.toString();
        } catch (Exception e) {
            return value.toString();
        }
    }

    private static Map<String, Map<String, Object>> partition(List<String> tags, Map<String, Object> properties) {
        Map<String, Map<String, Object>> tagValues = new LinkedHashMap<>();
        for (String tag : tags) {
            tagValues.put(tag, new LinkedHashMap<>());
        }
        String businessTag = tags.stream()
                .filter(tag -> !NebulaSchema.TAG_DYNAMIC_ENTITY.equals(tag))
                .findFirst()
                .orElse(null);

        Map<String, Object> residual = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : properties.entrySet()) {
            if (entry.getValue() == null) {
                continue;
            }
            String column = NebulaSchema.canonicalProperty(entry.getKey());
            String ownerTag = NebulaSchema.ownerTagOf(column, businessTag);
            if (ownerTag == null) {
                residual.put(column, entry.getValue());
            } else {
                tagValues.get(ownerTag).put(column, entry.getValue());
            }
        }

        // 每个 Tag 都写 props_json：它既承载未提升属性，也是「顶点挂载该 Tag」的判定依据
        String json = residual.isEmpty() ? "{}" : JSON.toJSONString(residual);
        tagValues.values().forEach(values -> values.put(NebulaSchema.COL_PROPS_JSON, json));
        return tagValues;
    }

    private static String requireBusinessKey(Map<String, Object> properties) {
        String key = businessKey(properties);
        if (key == null) {
            return GraphId.manualKey();
        }
        return key;
    }

    private static String labelSpecOf(Collection<String> labels) {
        if (labels == null || labels.isEmpty()) {
            return null;
        }
        return String.join(":", labels);
    }

    private static String keySetOf(Map<String, Object> map) {
        return map == null ? "[]" : map.keySet().toString();
    }

    private static void putIfNotNull(Map<String, Object> target, String key, Object value) {
        if (value != null) {
            target.put(key, value);
        }
    }

    @SuppressWarnings("unchecked")
    private static void mergeJson(Map<String, Object> target, Object value) {
        JSONObject json = parseJson(value);
        if (json != null) {
            target.putAll((Map<String, Object>) json);
        }
    }

    private static JSONObject parseJson(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof JSONObject) {
            return (JSONObject) value;
        }
        if (value instanceof Map) {
            return new JSONObject((Map<String, Object>) value);
        }
        String text = String.valueOf(value);
        if (text.isBlank()) {
            return null;
        }
        try {
            return JSON.parseObject(text);
        } catch (Exception e) {
            return null;
        }
    }

    private static Integer asInteger(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        try {
            return Integer.valueOf(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long asLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        try {
            return Long.valueOf(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
