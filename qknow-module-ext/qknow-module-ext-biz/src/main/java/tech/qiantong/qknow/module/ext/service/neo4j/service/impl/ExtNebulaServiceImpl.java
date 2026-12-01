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

package tech.qiantong.qknow.module.ext.service.neo4j.service.impl;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.annotation.Resource;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.alibaba.fastjson2.JSONObject;
import com.fasterxml.jackson.databind.ObjectMapper;

import tech.qiantong.qknow.common.core.domain.AjaxResult;
import tech.qiantong.qknow.common.utils.StringUtils;
import tech.qiantong.qknow.graph.api.GraphQuery;
import tech.qiantong.qknow.graph.api.GraphStore;
import tech.qiantong.qknow.module.app.enums.ReleaseStatus;
import tech.qiantong.qknow.module.ext.dal.dataobject.extNeo4j.ExtNeo4j;
import tech.qiantong.qknow.module.ext.dal.dataobject.extUnstruck.ExtUnstruckExtractionMergeDO;
import tech.qiantong.qknow.module.ext.dal.dataobject.extraction.ExtExtractionDO;
import tech.qiantong.qknow.module.ext.extEnum.ExtReleaseStatus;
import tech.qiantong.qknow.module.ext.extEnum.ExtractType;
import tech.qiantong.qknow.module.ext.service.neo4j.service.ExtNeo4jService;
import tech.qiantong.qknow.neo4j.domain.DynamicEntity;
import tech.qiantong.qknow.neo4j.enums.Neo4jLabelEnum;

import lombok.extern.slf4j.Slf4j;

/**
 * 镜像自 {@code ExtNeo4jServiceImpl.java}（qKnow 2.4.3），上游变更需同步。
 *
 * <p>
 * 与 Neo4j 版的差异只有「怎么落到存储」这一层：全部改为调用 {@link GraphStore}，
 * 不再注入任何驱动或仓库类型（{@code Driver} / {@code Neo4jClient} /
 * {@code DynamicRepository}），
 * 也不拼裸 Cypher。业务判断、循环粒度、逐条 try/catch 与日志级别与上游保持一致，
 * 不引入新的失败语义。
 * </p>
 *
 * <p>
 * 语义差异（design D6 / D11 已定案）：
 * </p>
 * <ul>
 * <li>{@code deleteRelationship}：Nebula 无全局边标识，实现为空操作 + WARN + 返回成功；</li>
 * <li>{@code updateRelationship}：先按旧关系标识删除（空操作）再幂等建新边，
 * 由于边由 {@code (src, dst, rank, RELATED)} 唯一确定，重复执行不会产生重复关系；</li>
 * <li>{@code deleteNodeAttribute}：Neo4j 版用裸 Cypher 直接 REMOVE，Nebula 版先按条件定位顶点，
 * 再按「提升列优先、否则改 props_json」的规则删属性。</li>
 * </ul>
 *
 * @author qknow
 */
@Slf4j
@Service
@Transactional(readOnly = false)
@ConditionalOnProperty(name = "graph.engine", havingValue = "nebula")
public class ExtNebulaServiceImpl implements ExtNeo4jService {

    /** 结构化抽取实体标签名。 */
    private static final String LABEL_STRUCTURED = Neo4jLabelEnum.STRUCTURED.getLabel();

    /** 非结构化抽取实体标签名。 */
    private static final String LABEL_UNSTRUCTURED = Neo4jLabelEnum.UNSTRUCTURED.getLabel();

    /** 手工建图实体标签名。 */
    private static final String LABEL_GRAPH_ENTITY = Neo4jLabelEnum.GRAPHENTITY.getLabel();

    /** 未结构化抽取实体写入时使用的「父类型 + 业务类型」标签串。 */
    private static final String LABEL_SPEC_UNSTRUCTURED = Neo4jLabelEnum.DYNAMICENTITY.getLabel() + ":"
            + LABEL_UNSTRUCTURED;

    /** 结构化抽取实体写入时使用的标签串。 */
    private static final String LABEL_SPEC_STRUCTURED = Neo4jLabelEnum.DYNAMICENTITY.getLabel() + ":"
            + LABEL_STRUCTURED;

    @Resource
    private GraphStore graphStore;

    @Override
    public AjaxResult insertExtractionList(List<ExtExtractionDO> extractionList) {
        // 把 ObjectMapper 提到循环外，避免重复创建
        ObjectMapper objectMapper = new ObjectMapper();
        String label = LABEL_SPEC_UNSTRUCTURED;

        for (ExtExtractionDO extractionDO : extractionList) {
            try {
                String head = extractionDO.getHead();
                String tail = extractionDO.getTail();
                // 头节点为空直接跳过整条
                if (head == null || head.isBlank()) {
                    continue;
                }

                // ========== 1、构建并创建【头节点】==========
                ExtUnstruckExtractionMergeDO.Node startMerge = new ExtUnstruckExtractionMergeDO.Node();
                startMerge.setName(head);
                startMerge.setTask_id(extractionDO.getTaskId());
                startMerge.setDoc_id(extractionDO.getDocId());
                startMerge.setParagraphIndex(extractionDO.getParagraphIndex());
                startMerge.setEntity_type(ExtractType.UNSTRUCTURED.getValue());
                ConcurrentHashMap<String, Object> startMergeMap = objectMapper.readValue(
                        JSONObject.toJSONString(startMerge), ConcurrentHashMap.class);

                // 公共属性
                ConcurrentHashMap<String, Object> propertiesMap = new ConcurrentHashMap<>();
                propertiesMap.put("task_id", extractionDO.getTaskId());
                propertiesMap.put("entity_type", ExtractType.UNSTRUCTURED.getValue());
                propertiesMap.put("release_status", ExtReleaseStatus.UNPUBLISHED.getStatus());
                propertiesMap.put("doc_id", extractionDO.getDocId());
                propertiesMap.put("paragraph_index", extractionDO.getParagraphIndex());
                propertiesMap.put("confidence", extractionDO.getConfidence());
                propertiesMap.put("workspace_id",
                        extractionDO.getWorkspaceId() == null ? "" : extractionDO.getWorkspaceId());

                if (extractionDO.getStartSchemaId() != null) {
                    propertiesMap.put("schema_id", extractionDO.getStartSchemaId());
                }
                if (StringUtils.isNotBlank(extractionDO.getStartTextIds())) {
                    propertiesMap.put("text_ids", extractionDO.getStartTextIds());
                }

                // 头节点完整属性
                ConcurrentHashMap<String, Object> startMap = new ConcurrentHashMap<>();
                startMap.put("name", head);
                startMap.putAll(propertiesMap);

                // 必建头节点
                graphStore.mergeCreateNode(label, startMergeMap, startMap);

                // ========== 2、尾节点为空：不建尾节点、不建关系 ==========
                if (tail == null || tail.isBlank()) {
                    continue;
                }

                // ========== 3、尾节点有值：正常建尾节点 + 关系 ==========
                ExtUnstruckExtractionMergeDO.Node endMerge = new ExtUnstruckExtractionMergeDO.Node();
                endMerge.setName(tail);
                endMerge.setTask_id(extractionDO.getTaskId());
                endMerge.setDoc_id(extractionDO.getDocId());
                endMerge.setParagraphIndex(extractionDO.getParagraphIndex());
                endMerge.setEntity_type(ExtractType.UNSTRUCTURED.getValue());
                ConcurrentHashMap<String, Object> endMergeMap = objectMapper.readValue(
                        JSONObject.toJSONString(endMerge), ConcurrentHashMap.class);

                if (extractionDO.getEndSchemaId() != null) {
                    propertiesMap.put("schema_id", extractionDO.getEndSchemaId());
                }
                if (StringUtils.isNotBlank(extractionDO.getEndTextIds())) {
                    propertiesMap.put("text_ids", extractionDO.getEndTextIds());
                }
                // 尾节点完整属性
                ConcurrentHashMap<String, Object> endMap = new ConcurrentHashMap<>();
                endMap.put("name", tail);
                endMap.putAll(propertiesMap);

                graphStore.mergeCreateNode(label, endMergeMap, endMap);

                // ========== 关系为空，不创建关系 ==========
                if (extractionDO.getRelation() == null || extractionDO.getRelation().isBlank()) {
                    continue;
                }

                // 构建关系属性并创建关系
                ConcurrentHashMap<String, Object> relMa = new ConcurrentHashMap<>();
                relMa.put("task_id", extractionDO.getTaskId());
                relMa.put("entity_type", ExtractType.UNSTRUCTURED.getValue());
                graphStore.mergeRelationship(LABEL_UNSTRUCTURED, startMergeMap, endMergeMap,
                        extractionDO.getRelation(), relMa);

            } catch (Exception e) {
                log.error("数据导入到Neo4j异常:{}", e.getMessage(), e);
            }
        }
        return AjaxResult.success();
    }

    /**
     * 删除节点的某个属性。
     *
     * <p>
     * Neo4j 版直接 {@code REMOVE n.<key>}；Nebula 无该语法，改为「先定位顶点再删属性」。
     * 定位条件里的 {@code data_id} 未提升为独立列，会走 props_json 的应用层过滤，
     * 因此这一条路径的代价是全扫描，只在人工纠错时触发。
     * </p>
     */
    @Override
    public AjaxResult deleteNodeAttribute(Long taskId, Integer extractType, String tableName,
            Integer dataId, String attributeKey) {
        GraphQuery query = GraphQuery.of(labelOf(extractType)).eq("task_id", taskId)
                .eq("entity_type", extractType).eq("table_name", tableName).eq("data_id", dataId);
        for (DynamicEntity entity : graphStore.find(query)) {
            if (entity.getId() != null) {
                graphStore.deleteNodeAttributeById(entity.getId(), attributeKey);
            }
        }
        return AjaxResult.success("操作成功");
    }

    /**
     * 删除关系。
     *
     * <p>
     * Nebula 无全局边标识，{@link GraphStore#deleteRelationshipById} 为空操作 + WARN，
     * 但对外仍返回成功，保证前端行为与 Neo4j 模式一致（design D6）。
     * </p>
     */
    @Override
    public AjaxResult deleteRelationship(Long relationshipId) {
        graphStore.deleteRelationshipById(relationshipId);
        return AjaxResult.success("操作成功");
    }

    /**
     * 修改关系：先删旧边（空操作）再幂等建新边。
     */
    @Override
    public AjaxResult updateRelationship(ExtNeo4j.UpdateRelationship updateRelationship) {
        graphStore.deleteRelationshipById(updateRelationship.getRelationshipId());

        if (Integer.valueOf(1).equals(updateRelationship.getExtractType())) {
            // 结构化抽取：按（data_id + task_id + table_name）定位两端顶点
            Long startId = resolveVid(LABEL_STRUCTURED, updateRelationship.getStartId(),
                    updateRelationship.getTaskId(), updateRelationship.getStartTableName());
            Long endId = resolveVid(LABEL_STRUCTURED, updateRelationship.getEndId(),
                    updateRelationship.getTaskId(), updateRelationship.getEndTableName());
            if (startId == null || endId == null) {
                log.warn("修改关系时端点顶点不存在，已跳过: start={}, end={}, taskId={}",
                        updateRelationship.getStartId(), updateRelationship.getEndId(), updateRelationship.getTaskId());
                return AjaxResult.success("操作成功");
            }
            Map<String, Object> relMa = new LinkedHashMap<>();
            relMa.put("task_id", updateRelationship.getTaskId());
            graphStore.mergeRelationshipByIds(LABEL_STRUCTURED, startId, endId,
                    updateRelationship.getRelationship(), relMa);
        } else if (Integer.valueOf(2).equals(updateRelationship.getExtractType())) {
            // 非结构化抽取：startId / endId 本身就是顶点标识
            Map<String, Object> relMa = new LinkedHashMap<>();
            relMa.put("task_id", updateRelationship.getTaskId());
            if (updateRelationship.getStartId() != null && updateRelationship.getEndId() != null) {
                graphStore.mergeRelationshipByIds(LABEL_UNSTRUCTURED, updateRelationship.getStartId(),
                        updateRelationship.getEndId(), updateRelationship.getRelationship(), relMa);
            }
        }
        return AjaxResult.success("操作成功");
    }

    @Override
    public AjaxResult updateNodeAttribute(Long taskId, String tableName, Integer dataId,
            String attributeKey, String attributeValue) {
        Map<String, Object> paramMap = new LinkedHashMap<>();
        paramMap.put("task_id", taskId);
        paramMap.put("table_name", tableName);
        paramMap.put("data_id", dataId);
        Map<String, Object> updateMap = new LinkedHashMap<>();
        updateMap.put(attributeKey, attributeValue);
        graphStore.updateAttributes(LABEL_STRUCTURED, paramMap, updateMap);
        return AjaxResult.success("操作成功");
    }

    @Override
    public AjaxResult updateByTaskIdAndExtractType(Long taskId, Integer extractType, Integer releaseStatus) {
        Map<String, Object> paramMap = new LinkedHashMap<>();
        paramMap.put("task_id", taskId);
        paramMap.put("entity_type", extractType);
        Map<String, Object> updateMap = new LinkedHashMap<>();
        updateMap.put("release_status", releaseStatus);

        switch (extractType) {
            case 1:
                graphStore.updateAttributes(LABEL_STRUCTURED, paramMap, updateMap);
                break;
            case 2:
                graphStore.updateAttributes(LABEL_UNSTRUCTURED, paramMap, updateMap);
                break;
            default:
                break;
        }
        return AjaxResult.success("操作成功");
    }

    @Override
    public AjaxResult selectByTaskId(Long taskId, Integer extractType) {
        Set<String> labelSet = Set.of(LABEL_STRUCTURED);
        GraphQuery query = GraphQuery.of(LABEL_STRUCTURED).eq("task_id", taskId);
        return successResult(graphStore.nodeListMap(query, labelSet), graphStore.relListMap(query, labelSet));
    }

    @Override
    public AjaxResult getExtExtraction(ExtExtractionDO extExtractionDO) {
        Long taskId = Long.valueOf(extExtractionDO.getTaskId());
        Set<String> labelSet = Set.of(LABEL_UNSTRUCTURED);
        GraphQuery query = GraphQuery.of(LABEL_UNSTRUCTURED).eq("task_id", taskId);
        return successResult(graphStore.nodeListMap(query, labelSet), graphStore.relListMap(query, labelSet));
    }

    @Override
    public AjaxResult deleteNode(Long id) {
        graphStore.deleteNodeById(id);
        return AjaxResult.success();
    }

    @Override
    public AjaxResult deleteExtUnStruck(ExtExtractionDO extExtractionDO) {
        graphStore.deleteNodeByAttributes(LABEL_UNSTRUCTURED,
                Map.of("task_id", extExtractionDO.getTaskId()));
        return AjaxResult.success("删除成功");
    }

    @Override
    public AjaxResult deleteExtStruck(ExtExtractionDO extExtractionDO) {
        graphStore.deleteNodeByAttributes(LABEL_STRUCTURED,
                Map.of("task_id", extExtractionDO.getTaskId()));
        return AjaxResult.success("删除成功");
    }

    @Override
    public AjaxResult getExtractionAllData() {
        GraphQuery query = GraphQuery.create()
                .eq("release_status", ReleaseStatus.PUBLISHED.getValue());
        Set<String> labelSet = Set.of(LABEL_UNSTRUCTURED, LABEL_STRUCTURED, LABEL_GRAPH_ENTITY);
        return successResult(graphStore.nodeListMap(query, labelSet), graphStore.relListMap(query, labelSet));
    }

    // ==================== 内部工具 ====================

    /**
     * 抽取类型 → 业务标签。Neo4j 版此处硬编码历史标签 {@code ExtExtraction}，
     * Nebula 侧必须落到登记过的业务 Tag 上，因此按类型显式映射。
     */
    private static String labelOf(Integer extractType) {
        return Integer.valueOf(2).equals(extractType) ? LABEL_UNSTRUCTURED : LABEL_STRUCTURED;
    }

    /**
     * 按属性条件定位顶点标识；命中多条时取第一条（与 Neo4j 版的 MATCH 语义一致）。
     *
     * <p>
     * {@code dataId} 取 {@link Long}：Neo4j 侧 {@code ExtNeo4j.UpdateRelationship}
     * 的两个端点为 Long，
     * Nebula 侧 {@code data_id} 存于 props_json，比较由 {@code valueEquals} 做 LONG 宽松匹配。
     * </p>
     */
    private Long resolveVid(String label, Long dataId, Long taskId, String tableName) {
        if (dataId == null) {
            return null;
        }
        GraphQuery query = GraphQuery.of(label)
                .eq("data_id", dataId)
                .eq("task_id", taskId)
                .eq("table_name", tableName);
        List<DynamicEntity> entities = graphStore.find(query);
        return entities.isEmpty() ? null : entities.get(0).getId();
    }

    private static AjaxResult successResult(List<Map<String, Object>> entities,
            List<Map<String, Object>> relationships) {
        HashMap<String, Object> hashMap = new HashMap<>();
        hashMap.put("entities", entities);
        hashMap.put("relationships", relationships);
        return AjaxResult.success("获取成功", hashMap);
    }
}
