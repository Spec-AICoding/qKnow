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

import java.util.List;
import java.util.Map;
import java.util.Set;

import tech.qiantong.qknow.common.core.page.PageResult;
import tech.qiantong.qknow.neo4j.domain.DynamicEntity;

/**
 * 图存储契约。
 *
 * <p>
 * 业务层只依赖本接口，不接触任何图数据库驱动类型。两套实现互斥装配：
 * {@code graph.engine=neo4j}（缺省）装配 Neo4j 委托实现，{@code graph.engine=nebula}
 * 装配 Nebula 实现。
 * </p>
 *
 * <p>
 * 返回值约束：所有方法只返回 JDK 与项目自有类型，不得泄漏驱动对象
 * （{@code org.neo4j.driver.*} / {@code com.vesoft.*}），前端 JSON 结构由
 * {@code Convert} 统一组装。
 * </p>
 *
 * <p>
 * 标签入参可能会以 Neo4j 风格的<b>标签串</b>出现，例如
 * {@code "DynamicEntity:ExtUnStruck"}；实现必须按 {@code NebulaSchema} 登记表解析并
 * 拒绝未登记的名称。
 * </p>
 *
 * @author qknow
 */
public interface GraphStore {

    /**
     * 引擎标识：{@code neo4j} 或 {@code nebula}，用于日志与排障。
     */
    String engine();

    // ==================== 写入 ====================

    /**
     * 按实体当前状态整体保存（upsert）。
     *
     * <p>
     * Neo4j 侧由 Spring Data Neo4j 负责 id 分配与关系序列化；Nebula 侧由实现
     * 派生顶点标识并写回实体，保证同一批数据重复执行结果收敛。
     * </p>
     *
     * @param entities 待保存实体，不能为空集合
     */
    void saveAll(List<DynamicEntity> entities);

    /**
     * 按合并键写入顶点：存在则更新属性，不存在则创建。
     *
     * @param labelSpec       标签串，例如 {@code "DynamicEntity:ExtUnStruck"}
     * @param mergeAttributes 合并键（参与顶点标识派生），键为原始属性名
     * @param attributes      需要写入的属性，键为原始属性名（多为 snake_case）
     */
    void mergeCreateNode(String labelSpec, Map<String, Object> mergeAttributes, Map<String, Object> attributes);

    /**
     * 按端点属性定位两端顶点并写入关系（顶点不存在时先创建）。
     *
     * @param label                  业务标签，用于定位端点
     * @param startAttributes        起点属性（同时作为顶点合并键）
     * @param endAttributes          终点属性（同时作为顶点合并键）
     * @param relationshipType       业务关系名
     * @param relationshipAttributes 关系属性
     */
    void mergeRelationship(String label, Map<String, Object> startAttributes, Map<String, Object> endAttributes,
            String relationshipType, Map<String, Object> relationshipAttributes);

    /**
     * 按顶点标识写入关系，不创建端点。
     *
     * @param label                  业务标签（仅 Neo4j 实现使用）
     * @param startId                起点标识
     * @param endId                  终点标识
     * @param relationshipType       业务关系名
     * @param relationshipAttributes 关系属性
     */
    void mergeRelationshipByIds(String label, Long startId, Long endId, String relationshipType,
            Map<String, Object> relationshipAttributes);

    // ==================== 读取 ====================

    /**
     * 按标识读取单个实体，不存在时返回 {@code null}。
     */
    DynamicEntity findById(Long id);

    /**
     * 读取全部实体。
     *
     * <p>
     * 仅供 Neo4j 兼容路径与统计使用；Nebula 实现设有硬上限并记录 WARN。
     * </p>
     */
    List<DynamicEntity> findAll();

    /**
     * 按标识集合批量读取。
     */
    List<DynamicEntity> findAllById(Iterable<Long> ids);

    /**
     * 按单个属性等值过滤读取，属性名使用存储层原始键名。
     */
    List<DynamicEntity> findByAttributes(String attribute, Object value);

    /**
     * 按条件读取，返回的实体包含其出边（用于图谱组装）。
     */
    List<DynamicEntity> find(GraphQuery query);

    /**
     * 按条件分页读取。
     */
    PageResult<DynamicEntity> findPage(GraphQuery query);

    /**
     * 按条件统计实体数量。
     */
    long count(GraphQuery query);

    // ==================== 统计 ====================

    /**
     * 统计指定标签（Tag）下的顶点数量。
     */
    long countByLabel(String label);

    /**
     * 统计三元组（边）总数。
     */
    long countTriplets();

    /**
     * 统计去重后的关系类型数量。
     */
    long countDistinctRelationTypes();

    // ==================== 前端投影 ====================

    /**
     * 查询节点投影，key 与 Neo4j 模式保持一致：{@code id} + 属性原始键名。
     *
     * <p>
     * Neo4j 模式下属性键带 {@code dynamic_properties_} 前缀，Nebula 实现必须输出
     * 同样的前缀，避免前端契约分叉。
     * </p>
     *
     * @param query  查询条件
     * @param labels 业务标签集合，空集合表示不限标签
     */
    List<Map<String, Object>> nodeListMap(GraphQuery query, Set<String> labels);

    /**
     * 查询关系投影，key 固定为
     * {@code startId} / {@code endId} / {@code startName} / {@code endName} /
     * {@code id} / {@code relationType}。
     *
     * @param query  查询条件
     * @param labels 起点业务标签集合，空集合表示不限标签
     */
    List<Map<String, Object>> relListMap(GraphQuery query, Set<String> labels);

    // ==================== 更新 ====================

    /**
     * 按条件更新属性。
     *
     * @param label      业务标签
     * @param conditions 等值条件（原始属性名）
     * @param attributes 待更新属性（原始属性名）
     */
    void updateAttributes(String label, Map<String, Object> conditions, Map<String, Object> attributes);

    /**
     * 按顶点标识删除某个属性。
     *
     * @return 实际影响数量（Neo4j 实现不保证精确值）
     */
    int deleteNodeAttributeById(Long id, String attributeKey);

    // ==================== 删除 ====================

    /**
     * 按标识删除顶点及其全部关联边。
     */
    void deleteNodeById(Long id);

    /**
     * 按标识集合删除顶点及其全部关联边。
     */
    void deleteNodeByIds(List<Long> ids);

    /**
     * 按属性条件删除顶点及其全部关联边。
     *
     * @param label      业务标签
     * @param conditions 等值条件（原始属性名）
     * @return 实际删除的顶点数量
     */
    int deleteNodeByAttributes(String label, Map<String, Object> conditions);

    /**
     * 按关系标识删除单条关系。
     *
     * <p>
     * Nebula 模式无全局边标识，实现为空操作 + WARN，并返回成功语义。
     * </p>
     */
    void deleteRelationshipById(Long relationshipId);

    /**
     * 按关系标识集合删除关系。
     *
     * <p>
     * Nebula 模式实现为空操作 + WARN，并返回成功语义。
     * </p>
     */
    void deleteRelationshipsByIds(List<Long> relationshipIds);
}
