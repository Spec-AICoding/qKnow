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

package tech.qiantong.qknow.graph.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import tech.qiantong.qknow.neo4j.domain.DynamicEntity;

/**
 * {@link GraphStore} 契约测试骨架。
 *
 * <p>
 * 同一组用例分别以 Neo4j 与 Nebula 两套实现运行，用于防止两条实现路径在改造后
 * 悄悄分叉。用例只依赖 {@link GraphStore}，不接触任何驱动类型。
 * </p>
 *
 * <p>
 * 运行前提：子类必须提供一个已连通、可写的图存储实例。本骨架默认不跑真实引擎
 * （见两个子类上的 {@code @Disabled} 与启用说明），因此 CI 中不会因为缺少数据库而失败。
 * </p>
 *
 * <p>
 * 隔离策略：每个用例使用一个随机 {@code task_id} 作为命名空间，
 * 结束时就地清理自己写入的数据，不依赖清库。
 * </p>
 *
 * @author qknow
 */
public abstract class GraphStoreContractTest {

    protected static final String LABEL_UNSTRUCTURED = "ExtUnStruck";

    protected static final String RELATION_TYPE = "任职于";

    /** 待测实现。 */
    protected abstract GraphStore store();

    /** 本次用例的命名空间，保证并发与重复执行互不干扰。 */
    private final long taskId = ThreadLocalRandom.current().nextLong(1_000_000_000L, Long.MAX_VALUE);

    @AfterEach
    void cleanUp() {
        store().deleteNodeByAttributes(LABEL_UNSTRUCTURED, Map.of("task_id", taskId));
        store().deleteNodeByAttributes("GraphEntity", Map.of("task_id", taskId));
    }

    @Test
    @DisplayName("saveAll 后可按 vid 读回同一实体")
    void saveAllThenFindById() {
        DynamicEntity entity = unstructuredEntity("张三");
        store().saveAll(List.of(entity));

        assertNotNull(entity.getId(), "写入后必须把顶点标识写回实体");
        DynamicEntity loaded = store().findById(entity.getId());
        assertNotNull(loaded);
        assertEquals("张三", loaded.getName());
        assertTrue(loaded.getLabels().contains(LABEL_UNSTRUCTURED), "业务标签必须保留");
        assertEquals(taskId, asLong(loaded.getDynamicProperties().get("task_id")), "未提升属性必须落库");
    }

    @Test
    @DisplayName("同一批数据写两次，顶点数量不变")
    void saveAllIsIdempotent() {
        List<DynamicEntity> batch = List.of(unstructuredEntity("李四"), unstructuredEntity("王五"));
        store().saveAll(batch);
        long first = store().countByLabel(LABEL_UNSTRUCTURED);

        List<DynamicEntity> replay = List.of(unstructuredEntity("李四"), unstructuredEntity("王五"));
        store().saveAll(replay);
        assertEquals(first, store().countByLabel(LABEL_UNSTRUCTURED), "重复写入必须收敛");
    }

    @Test
    @DisplayName("findByAttributes 命中未提升属性")
    void findByAttributesOnResidualProperty() {
        store().saveAll(List.of(unstructuredEntity("赵六")));
        List<DynamicEntity> found = store().findByAttributes("task_id", taskId);
        assertEquals(1, found.size());
        assertEquals("赵六", found.get(0).getName());
    }

    @Test
    @DisplayName("mergeCreateNode 幂等：同合并键只产生一个顶点")
    void mergeCreateNodeIsIdempotent() {
        Map<String, Object> mergeAttributes = Map.of("task_id", taskId, "name", "孙七");
        Map<String, Object> attributes = Map.of("task_id", taskId, "name", "孙七", "doc_id", 9L);

        store().mergeCreateNode("DynamicEntity:" + LABEL_UNSTRUCTURED, mergeAttributes, attributes);
        store().mergeCreateNode("DynamicEntity:" + LABEL_UNSTRUCTURED, mergeAttributes, attributes);
        assertEquals(1, store().findByAttributes("task_id", taskId).size());
    }

    @Test
    @DisplayName("mergeRelationship 后 relListMap 的 key 与 Neo4j 版一致")
    void mergeRelationshipProjectsSameKeys() {
        store().mergeCreateNode("DynamicEntity:" + LABEL_UNSTRUCTURED,
                Map.of("task_id", taskId, "name", "甲"),
                Map.of("task_id", taskId, "name", "甲"));
        store().mergeCreateNode("DynamicEntity:" + LABEL_UNSTRUCTURED,
                Map.of("task_id", taskId, "name", "乙"),
                Map.of("task_id", taskId, "name", "乙"));
        store().mergeRelationship(LABEL_UNSTRUCTURED,
                Map.of("task_id", taskId, "name", "甲"),
                Map.of("task_id", taskId, "name", "乙"),
                RELATION_TYPE, Map.of("task_id", taskId));

        List<Map<String, Object>> relations = store().relListMap(
                GraphQuery.of(LABEL_UNSTRUCTURED).eq("task_id", taskId), Set.of(LABEL_UNSTRUCTURED));
        assertFalse(relations.isEmpty(), "关系必须可读回");
        Map<String, Object> relation = relations.get(0);
        for (String key : new String[] { "id", "startId", "endId", "startName", "endName", "relationType" }) {
            assertTrue(relation.containsKey(key), "缺少契约 key: " + key);
        }
        assertEquals(RELATION_TYPE, relation.get("relationType"));
        assertEquals("甲", relation.get("startName"));
        assertEquals("乙", relation.get("endName"));
    }

    @Test
    @DisplayName("nodeListMap 输出 id + dynamic_properties_ 前缀，且不含驱动对象")
    void nodeListMapKeepsPrefixContract() {
        store().saveAll(List.of(unstructuredEntity("周八")));
        List<Map<String, Object>> nodes = store().nodeListMap(GraphQuery.of(LABEL_UNSTRUCTURED),
                Set.of(LABEL_UNSTRUCTURED));
        assertEquals(1, nodes.size());
        Map<String, Object> node = nodes.get(0);
        assertTrue(node.containsKey("id"));
        assertTrue(node.keySet().stream().anyMatch(key -> key.startsWith("dynamic_properties_")),
                "属性 key 必须带 dynamic_properties_ 前缀，实际: " + node.keySet());
        node.values().forEach(value -> assertFalse(value != null && value.getClass().getName().startsWith("com.vesoft"),
                "不得泄漏驱动对象"));
    }

    @Test
    @DisplayName("deleteNodeByIds 删除顶点后 findById 返回 null")
    void deleteNodeByIdsRemovesVertex() {
        DynamicEntity entity = unstructuredEntity("吴九");
        store().saveAll(List.of(entity));
        store().deleteNodeByIds(List.of(entity.getId()));
        assertNull(store().findById(entity.getId()));
    }

    @Test
    @DisplayName("deleteRelationshipById 返回成功语义且不影响已有关系")
    void deleteRelationshipByIdIsNoOpSuccess() {
        store().mergeCreateNode("DynamicEntity:" + LABEL_UNSTRUCTURED,
                Map.of("task_id", taskId, "name", "A"),
                Map.of("task_id", taskId, "name", "A"));
        store().mergeCreateNode("DynamicEntity:" + LABEL_UNSTRUCTURED,
                Map.of("task_id", taskId, "name", "B"),
                Map.of("task_id", taskId, "name", "B"));
        store().mergeRelationship(LABEL_UNSTRUCTURED,
                Map.of("task_id", taskId, "name", "A"),
                Map.of("task_id", taskId, "name", "B"),
                RELATION_TYPE, Map.of("task_id", taskId));
        long before = store().countTriplets();

        store().deleteRelationshipById(1L);
        assertEquals(before, store().countTriplets(), "单条关系删除为空操作，存储不得变更");
    }

    // ==================== 辅助 ====================

    /**
     * 构造一条非结构化抽取实体：业务标签 {@code DynamicEntity:ExtUnStruck}，
     * 提升列与未提升属性同时存在。
     */
    protected DynamicEntity unstructuredEntity(String name) {
        DynamicEntity entity = new DynamicEntity();
        Set<String> labels = new LinkedHashSet<>();
        labels.add("DynamicEntity");
        labels.add(LABEL_UNSTRUCTURED);
        entity.setLabels(labels);
        entity.setName(name);
        entity.setReleaseStatus(1);
        entity.setGraphId(1L);

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("name", name);
        properties.put("task_id", taskId);
        properties.put("doc_id", 1L);
        properties.put("paragraph_index", 0);
        properties.put("entity_type", "Person");
        // 未提升属性：走 props_json / 复合属性通道
        properties.put("confidence", 0.92d);
        entity.setDynamicProperties(properties);
        return entity;
    }

    protected long namespace() {
        return taskId;
    }

    private static Long asLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return value == null ? null : Long.valueOf(String.valueOf(value));
    }
}
