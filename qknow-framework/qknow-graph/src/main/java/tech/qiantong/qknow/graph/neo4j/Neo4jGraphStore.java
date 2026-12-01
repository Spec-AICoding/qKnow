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

package tech.qiantong.qknow.graph.neo4j;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.neo4j.core.Neo4jClient;

import tech.qiantong.qknow.common.core.page.PageResult;
import tech.qiantong.qknow.graph.api.GraphQuery;
import tech.qiantong.qknow.graph.api.GraphStore;
import tech.qiantong.qknow.graph.config.GraphProperties;
import tech.qiantong.qknow.neo4j.domain.DynamicEntity;
import tech.qiantong.qknow.neo4j.enums.Neo4jLabelEnum;
import tech.qiantong.qknow.neo4j.repository.DynamicRepository;
import tech.qiantong.qknow.neo4j.wrapper.Neo4jBuildWrapper;
import tech.qiantong.qknow.neo4j.wrapper.Neo4jQueryWrapper;

/**
 * {@link GraphStore} 的 Neo4j 实现：纯委托 {@code DynamicRepository}。
 *
 * <p>
 * 本类不做任何语义转换，方法入参到仓库调用的映射保持逐字段一致，
 * 以保证 {@code graph.engine=neo4j} 时行为与改造前完全相同。
 * </p>
 *
 * @author qknow
 */
public class Neo4jGraphStore implements GraphStore {

    private final DynamicRepository dynamicRepository;

    private final Neo4jClient neo4jClient;

    public Neo4jGraphStore(DynamicRepository dynamicRepository, Neo4jClient neo4jClient) {
        this.dynamicRepository = dynamicRepository;
        this.neo4jClient = neo4jClient;
    }

    @Override
    public String engine() {
        return GraphProperties.ENGINE_NEO4J;
    }

    // ==================== 写入 ====================

    @Override
    public void saveAll(List<DynamicEntity> entities) {
        if (entities == null || entities.isEmpty()) {
            return;
        }
        dynamicRepository.saveAll(entities);
    }

    @Override
    public void mergeCreateNode(String labelSpec, Map<String, Object> mergeAttributes, Map<String, Object> attributes) {
        requireLabelSpec(labelSpec);
        dynamicRepository.mergeCreateNode(labelSpec, buildWrapper(),
                mergeAttributes == null ? Map.of() : mergeAttributes,
                attributes == null ? Map.of() : attributes);
    }

    @Override
    public void mergeRelationship(String label, Map<String, Object> startAttributes, Map<String, Object> endAttributes,
            String relationshipType, Map<String, Object> relationshipAttributes) {
        requireLabel(label);
        dynamicRepository.mergeRelationship(label, buildWrapper(), startAttributes, endAttributes,
                relationshipType, relationshipAttributes == null ? Map.of() : relationshipAttributes);
    }

    @Override
    public void mergeRelationshipByIds(String label, Long startId, Long endId, String relationshipType,
            Map<String, Object> relationshipAttributes) {
        requireLabel(label);
        dynamicRepository.mergeRelationship(label, buildWrapper(), startId, endId, relationshipType,
                relationshipAttributes == null ? Map.of() : relationshipAttributes);
    }

    // ==================== 读取 ====================

    @Override
    public DynamicEntity findById(Long id) {
        if (id == null) {
            return null;
        }
        return dynamicRepository.findById(id).orElse(null);
    }

    @Override
    public List<DynamicEntity> findAll() {
        return dynamicRepository.findAll();
    }

    @Override
    public List<DynamicEntity> findAllById(Iterable<Long> ids) {
        if (ids == null) {
            return new ArrayList<>();
        }
        return dynamicRepository.findAllById(ids);
    }

    @Override
    public List<DynamicEntity> findByAttributes(String attribute, Object value) {
        Neo4jQueryWrapper<DynamicEntity> wrapper = queryWrapper();
        wrapper.eq(attribute, value);
        return dynamicRepository.find(wrapper);
    }

    @Override
    public List<DynamicEntity> find(GraphQuery query) {
        return dynamicRepository.find(toWrapper(query));
    }

    @Override
    public PageResult<DynamicEntity> findPage(GraphQuery query) {
        Neo4jQueryWrapper<DynamicEntity> wrapper = toWrapper(query);
        if (query != null && query.getPageSize() > 0) {
            wrapper.page(query.getPageNum(), query.getPageSize());
        }
        return dynamicRepository.findPage(wrapper);
    }

    @Override
    public long count(GraphQuery query) {
        Long total = dynamicRepository.count(toWrapper(query));
        return total == null ? 0L : total;
    }

    // ==================== 统计 ====================

    @Override
    public long countByLabel(String label) {
        String safeLabel = requireLabel(label);
        return neo4jClient.query("MATCH (n:`" + safeLabel + "`) RETURN count(n) AS total")
                .fetchAs(Long.class)
                .one()
                .orElse(0L);
    }

    @Override
    public long countTriplets() {
        return neo4jClient.query("MATCH ()-[r]->() RETURN count(r) AS total")
                .fetchAs(Long.class)
                .one()
                .orElse(0L);
    }

    @Override
    public long countDistinctRelationTypes() {
        return neo4jClient.query("MATCH ()-[r]->() RETURN count(DISTINCT type(r)) AS total")
                .fetchAs(Long.class)
                .one()
                .orElse(0L);
    }

    // ==================== 前端投影 ====================

    @Override
    public List<Map<String, Object>> nodeListMap(GraphQuery query, Set<String> labels) {
        Set<String> safeLabels = labels == null ? Set.of()
                : labels.stream()
                        .map(Neo4jGraphStore::requireLabel)
                        .collect(Collectors.toSet());
        return dynamicRepository.nodeListMap(toWrapper(query), safeLabels);
    }

    @Override
    public List<Map<String, Object>> relListMap(GraphQuery query, Set<String> labels) {
        Set<String> safeLabels = labels == null ? Set.of()
                : labels.stream()
                        .map(Neo4jGraphStore::requireLabel)
                        .collect(Collectors.toSet());
        return dynamicRepository.relListMap(toWrapper(query), safeLabels);
    }

    // ==================== 更新 ====================

    @Override
    public void updateAttributes(String label, Map<String, Object> conditions, Map<String, Object> attributes) {
        requireLabel(label);
        dynamicRepository.updateQuery(buildWrapper(), label,
                conditions == null ? Map.of() : conditions,
                attributes == null ? Map.of() : attributes);
    }

    @Override
    public int deleteNodeAttributeById(Long id, String attributeKey) {
        if (id == null || attributeKey == null || attributeKey.isBlank()) {
            return 0;
        }
        dynamicRepository.deleteNodeAttributeById(id, attributeKey);
        return 1;
    }

    // ==================== 删除 ====================

    @Override
    public void deleteNodeById(Long id) {
        if (id == null) {
            return;
        }
        dynamicRepository.deleteNodeById(id);
    }

    @Override
    public void deleteNodeByIds(List<Long> ids) {
        List<Long> validIds = nonNullIds(ids);
        if (validIds.isEmpty()) {
            return;
        }
        dynamicRepository.deleteNodeByIds(validIds);
    }

    @Override
    public int deleteNodeByAttributes(String label, Map<String, Object> conditions) {
        requireLabel(label);
        Neo4jQueryWrapper<DynamicEntity> wrapper = queryWrapper();
        wrapper.addLabels(label);
        if (conditions != null) {
            conditions.forEach((key, value) -> {
                if (value != null) {
                    wrapper.eq(key, value);
                }
            });
        }
        List<Long> ids = dynamicRepository.find(wrapper).stream()
                .map(DynamicEntity::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            return 0;
        }
        dynamicRepository.deleteNodeByIds(ids);
        return ids.size();
    }

    @Override
    public void deleteRelationshipById(Long relationshipId) {
        if (relationshipId == null) {
            return;
        }
        dynamicRepository.deleteRelationshipById(relationshipId);
    }

    @Override
    public void deleteRelationshipsByIds(List<Long> relationshipIds) {
        List<Long> validIds = nonNullIds(relationshipIds);
        if (validIds.isEmpty()) {
            return;
        }
        dynamicRepository.deleteRelationshipsByIds(validIds);
    }

    // ==================== 内部 ====================

    private Neo4jQueryWrapper<DynamicEntity> queryWrapper() {
        return new Neo4jQueryWrapper<>(DynamicEntity.class);
    }

    private Neo4jBuildWrapper<DynamicEntity> buildWrapper() {
        return new Neo4jBuildWrapper<>(DynamicEntity.class);
    }

    /**
     * 将引擎无关查询条件翻译为 Neo4j 包装器。
     *
     * <p>
     * 父类型查询不追加多余标签，避免生成 {@code (n:DynamicEntity:DynamicEntity)}。
     * </p>
     */
    private Neo4jQueryWrapper<DynamicEntity> toWrapper(GraphQuery query) {
        Neo4jQueryWrapper<DynamicEntity> wrapper = queryWrapper();
        if (query == null) {
            return wrapper;
        }
        if (!query.isParentOnly()) {
            wrapper.addLabels(requireLabel(query.getLabel()));
        }
        query.getEquals().forEach((key, value) -> {
            if (value != null) {
                wrapper.eq(key, value);
            }
        });
        if (query.getLikeProperty() != null && query.getLikeValue() != null) {
            wrapper.like(query.getLikeProperty(), query.getLikeValue());
        }
        return wrapper;
    }

    private static List<Long> nonNullIds(Collection<Long> ids) {
        if (ids == null) {
            return List.of();
        }
        return ids.stream().filter(Objects::nonNull).collect(Collectors.toList());
    }

    /**
     * 校验单个业务标签，防止标签名被外部输入拼接进 Cypher。
     */
    private static String requireLabel(String label) {
        for (Neo4jLabelEnum value : Neo4jLabelEnum.values()) {
            if (value.getLabel().equals(label)) {
                return label;
            }
        }
        throw new IllegalArgumentException("未登记的图标签: " + label + "，合法取值: "
                + java.util.Arrays.toString(java.util.Arrays.stream(Neo4jLabelEnum.values())
                        .map(Neo4jLabelEnum::getLabel).toArray()));
    }

    /**
     * 校验 Neo4j 风格的标签串，例如 {@code "DynamicEntity:ExtUnStruck"}。
     */
    private static void requireLabelSpec(String labelSpec) {
        if (labelSpec == null || labelSpec.isBlank()) {
            throw new IllegalArgumentException("标签串不能为空");
        }
        for (String part : labelSpec.split(":")) {
            if (!part.isBlank()) {
                requireLabel(part.trim());
            }
        }
    }
}
