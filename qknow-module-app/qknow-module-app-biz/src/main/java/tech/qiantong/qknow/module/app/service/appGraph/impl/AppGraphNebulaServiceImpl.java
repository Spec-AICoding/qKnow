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

package tech.qiantong.qknow.module.app.service.appGraph.impl;

import static tech.qiantong.qknow.neo4j.enums.Neo4jLabelEnum.get;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import jakarta.annotation.Resource;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;

import tech.qiantong.qknow.common.core.domain.AjaxResult;
import tech.qiantong.qknow.common.core.page.PageResult;
import tech.qiantong.qknow.common.utils.StringUtils;
import tech.qiantong.qknow.graph.api.GraphQuery;
import tech.qiantong.qknow.graph.api.GraphStore;
import tech.qiantong.qknow.module.app.controller.admin.appGraph.vo.AppGraphPageReqVO;
import tech.qiantong.qknow.module.app.controller.admin.appGraph.vo.AppGraphRelationshipSaveReqVO;
import tech.qiantong.qknow.module.app.controller.admin.appGraph.vo.AppGraphVO;
import tech.qiantong.qknow.module.app.controller.admin.appGraph.vo.DeleteNodeAttributeVO;
import tech.qiantong.qknow.module.app.enums.ReleaseStatus;
import tech.qiantong.qknow.module.app.service.appGraph.AppGraphService;
import tech.qiantong.qknow.neo4j.domain.DynamicEntity;
import tech.qiantong.qknow.neo4j.enums.GraphLabelEnum;
import tech.qiantong.qknow.neo4j.enums.Neo4jLabelEnum;
import tech.qiantong.qknow.neo4j.utils.Convert;

import lombok.extern.slf4j.Slf4j;

/**
 * 镜像自 {@code AppGraphServiceImpl.java}（qKnow 2.4.3），上游变更需同步。
 *
 * <p>
 * 与 Neo4j 版差异：全部改为调用 {@link GraphStore}，不再注入 {@code DynamicRepository}，
 * 也不再使用 {@code Neo4jQueryWrapper} / {@code Neo4jBuildWrapper}。查询条件、JSON 组装、
 * 分页语义与上游保持一致。
 * </p>
 *
 * <p>
 * 三处刻意的行为差异（均为 Nebula 语义所必需，已在 design 中定案）：
 * </p>
 * <ol>
 * <li>{@code getGraphDataStatistics}（design 6.4）：Neo4j 版 {@code findAll()}
 * 后内存统计，
 * Nebula 版改为按 Tag 计数 + 关系计数，避免把全图拉进堆内存；</li>
 * <li>{@code addTripletRel}（design D11）：Neo4j 版把「关系 id」当顶点 id 传给
 * {@code deleteNodeByIds}（现存缺陷），Nebula 版<b>忽略</b> {@code relationshipIds}，
 * 只做幂等边写入；Nebula 侧边由 {@code (src, dst, rank, RELATED)} 唯一确定，重复写入自然收敛；</li>
 * <li>{@code addNode}：Neo4j 版用 {@code entityMap.get(String id)} 查
 * {@code Map<Long, ...>}，
 * 恒为 null（本地图永不复用已有顶点）。Nebula 侧顶点标识必须复用，否则每次保存都会
 * 派生新 VID 产生重复顶点，因此改为按 {@code Long} 取已有实体。</li>
 * </ol>
 *
 * @author qknow
 */
@Slf4j
@Service
@ConditionalOnProperty(name = "graph.engine", havingValue = "nebula")
public class AppGraphNebulaServiceImpl implements AppGraphService {

    @Resource
    private GraphStore graphStore;

    @Override
    public Map<String, Object> getGraph(AppGraphVO appGraphVO) {
        GraphQuery query = buildQuery(appGraphVO.getEntityType(), appGraphVO.getEntityId());
        List<DynamicEntity> dynamicEntities = graphStore.find(query);
        JSONObject dynamicEntityJSONObject = Convert.toDynamicEntityJSONObject(dynamicEntities);
        Map<String, Object> hashMap = new HashMap<>();
        hashMap.put("entities", dynamicEntityJSONObject.get("entities"));
        hashMap.put("relationships", dynamicEntityJSONObject.get("relationships"));
        return hashMap;
    }

    @Override
    public PageResult<JSONObject> getGraphPage(AppGraphPageReqVO appGraphVO) {
        GraphQuery query = buildQuery(appGraphVO.getEntityType(), appGraphVO.getEntityId());
        if (StringUtils.isNotEmpty(appGraphVO.getName())) {
            query.like("name", appGraphVO.getName());
        }
        query.page(appGraphVO.getPageNum(), appGraphVO.getPageSize());
        PageResult<DynamicEntity> page = graphStore.findPage(query);
        JSONObject dynamicEntityJSONObject = Convert.toDynamicEntityJSONObject(page.getRows());
        JSONArray jsonArray = dynamicEntityJSONObject.getJSONArray("entities");
        return new PageResult<>(jsonArray.toList(JSONObject.class), page.getTotal());
    }

    /**
     * 统计（实体数量、关系类型数量、三元组数量）。
     *
     * <p>
     * 不做全量拉取：实体数走 COUNT 下推，关系类型数与三元组数走边计数。
     * </p>
     */
    @Override
    public Map<String, Object> getGraphDataStatistics(AppGraphVO appGraphVO) {
        Map<String, Object> result = Maps.newHashMap();
        result.put("entityCount", graphStore.count(GraphQuery.create()));
        result.put("relationshipCount", graphStore.countDistinctRelationTypes());
        result.put("tripletCount", graphStore.countTriplets());
        return result;
    }

    @Override
    public Boolean addNode(JSONArray jsonArray) {
        Set<Long> idSet = jsonArray.stream()
                .map(obj -> (JSONObject) obj)
                .filter(jsonObject -> jsonObject.containsKey("id") && jsonObject.get("id") != null)
                .map(jsonObject -> jsonObject.getLong("id"))
                .collect(Collectors.toSet());
        List<DynamicEntity> graphEntityList = graphStore.findAllById(idSet);
        Map<Long, DynamicEntity> entityMap = graphEntityList.stream()
                .collect(Collectors.toMap(DynamicEntity::getId, entity -> entity));
        List<DynamicEntity> entityList = Lists.newArrayList();
        for (int i = 0; i < jsonArray.size(); i++) {
            JSONObject jsonObject = jsonArray.getJSONObject(i);
            // 必须按 Long 取：Nebula 侧顶点标识由业务键派生，复用已有标识才能保证重复保存收敛
            Long id = jsonObject.getLong("id");
            DynamicEntity graphEntity;
            if (id != null) {
                graphEntity = entityMap.get(id);
            } else {
                graphEntity = new DynamicEntity();
                graphEntity.setReleaseStatus(ReleaseStatus.UNPUBLISHED.getValue());
                graphEntity.setCreatorId(jsonObject.getLong("creatorId"));
                graphEntity.setCreateTime(jsonObject.getDate("createTime"));
                graphEntity.setCreateBy(jsonObject.getString("createBy"));
                jsonObject.remove("creatorId");
                jsonObject.remove("createTime");
                jsonObject.remove("createBy");
            }
            if (graphEntity == null) {
                // 标识存在但顶点已不存在：按新增处理，避免 NPE
                graphEntity = new DynamicEntity();
                graphEntity.setReleaseStatus(ReleaseStatus.UNPUBLISHED.getValue());
            }
            // 标签
            graphEntity.addLabels(GraphLabelEnum.get(jsonObject.getInteger("entityType")).getLabel());
            // 固定字段
            graphEntity.setName(jsonObject.getString("name"));
            jsonObject.remove("name");
            jsonObject.remove("graphId");

            // 动态属性
            for (Map.Entry<String, Object> entry : jsonObject.entrySet()) {
                if (!"id".equals(entry.getKey())) {
                    graphEntity.putDynamicProperties(Convert.camelToSnake(entry.getKey()), entry.getValue());
                }
            }
            entityList.add(graphEntity);
        }
        graphStore.saveAll(entityList);
        return true;
    }

    /**
     * 新增/编辑三元组。
     *
     * <p>
     * Nebula 无全局关系标识，{@code relationshipIds} 无意义，直接忽略（design D11）：
     * 不做「先删后建」，只做幂等边写入。同端点同关系类型重复提交不会产生重复边。
     * </p>
     */
    @Override
    public Boolean addTripletRel(List<AppGraphRelationshipSaveReqVO> graphRelationshipSaveReqVOList) {
        // 取出所有的实体id
        Set<Long> idSet = graphRelationshipSaveReqVOList.stream()
                .flatMap(user -> Stream.of(user.getEntityId1(), user.getEntityId2()))
                .collect(Collectors.toSet());
        // 查询出所有的实体
        List<DynamicEntity> graphEntityList = graphStore.findAllById(idSet);
        Set<Long> existingIds = graphEntityList.stream()
                .map(DynamicEntity::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        graphRelationshipSaveReqVOList.forEach(vo -> {
            if (StringUtils.isBlank(vo.getRelationshipType())) {
                return;
            }
            if (!existingIds.contains(vo.getEntityId1()) || !existingIds.contains(vo.getEntityId2())) {
                log.warn("新增三元组时端点顶点不存在，已跳过: start={}, end={}, relType={}",
                        vo.getEntityId1(), vo.getEntityId2(), vo.getRelationshipType());
                return;
            }
            graphStore.mergeRelationshipByIds(GraphLabelEnum.GRAPHENTITY.getLabel(),
                    vo.getEntityId1(), vo.getEntityId2(), vo.getRelationshipType(), Map.of());
        });
        return true;
    }

    @Override
    public AjaxResult deleteNodeAttributeById(DeleteNodeAttributeVO deleteNodeAttributeVO) {
        graphStore.deleteNodeAttributeById(deleteNodeAttributeVO.getNodeId(), deleteNodeAttributeVO.getAttributeKey());
        return AjaxResult.success("操作成功");
    }

    @Override
    public AjaxResult updateReleaseStatus(AppGraphVO appGraphVO) {
        Neo4jLabelEnum neo4jLabelEnum = get(appGraphVO.getEntityType());
        if (neo4jLabelEnum != null) {
            String label = neo4jLabelEnum.getLabel();
            Map<String, Object> paramMap = new LinkedHashMap<>();
            paramMap.put(neo4jLabelEnum.getEntityIdName(), appGraphVO.getEntityId());
            Map<String, Object> updateMap = new LinkedHashMap<>();
            // 发布状态 0未发布 1已发布
            updateMap.put("release_status", appGraphVO.getReleaseStatus());
            graphStore.updateAttributes(label, paramMap, updateMap);
        }
        return AjaxResult.success("操作成功");
    }

    @Override
    public AjaxResult deleteNode(Long id) {
        graphStore.deleteNodeById(id);
        return AjaxResult.success("删除成功");
    }

    @Override
    public Boolean deleteNodeByIds(Long[] ids) {
        graphStore.deleteNodeByIds(Arrays.asList(ids));
        return true;
    }

    @Override
    public AjaxResult deleteRelationshipById(Long id) {
        graphStore.deleteRelationshipById(id);
        return AjaxResult.success("删除成功");
    }

    @Override
    public AjaxResult deleteRelationshipsByIds(Long[] ids) {
        graphStore.deleteRelationshipsByIds(Arrays.asList(ids));
        return AjaxResult.success("删除成功");
    }

    // ==================== 内部工具 ====================

    /**
     * 与 Neo4j 版一致的条件组装：
     * 父类型（{@code entityType} 为空或等于 DynamicEntity）只按发布状态过滤；
     * 业务类型额外按标签与实体归属列过滤（{@code ExtStruck/ExtUnStruck} → {@code task_id}，
     * {@code GraphEntity} → {@code graph_id}）。
     */
    private static GraphQuery buildQuery(Integer entityType, Long entityId) {
        Neo4jLabelEnum label = get(entityType);
        if (label == null || Neo4jLabelEnum.DYNAMICENTITY.eq(label.getCode())) {
            return GraphQuery.create().eq("release_status", ReleaseStatus.PUBLISHED.getValue());
        }
        GraphQuery query = GraphQuery.of(label.getLabel());
        if (entityId != null) {
            query.eq(label.getEntityIdName(), entityId);
        }
        return query;
    }
}
