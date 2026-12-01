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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;

/**
 * 引擎无关的图标识派生工具。
 *
 * <p>
 * Nebula 模式下的顶点标识（VID）由实体业务键做 SHA-256 后取高 63 位得到，恒为非负 Long：
 * 与 Neo4j 的 {@code Long id} 契约一致，前端与 {@code @PathVariable Long id} 无需改动；
 * 同时因为派生是确定性的，重复写入天然幂等，替代了 Nebula 侧缺失的跨语句事务。
 * </p>
 *
 * <p>
 * 关系标识仅用于前端渲染（vis.js 需要 id），不承担删除定位职责。
 * </p>
 *
 * @author qknow
 */
public final class GraphId {

    /**
     * 63 位非负整数的上界：2^63 - 1。
     */
    public static final long MAX_ID = Long.MAX_VALUE;

    private GraphId() {
    }

    /**
     * 由实体业务键派生顶点标识。
     *
     * @param entityKey 业务键，不可为空
     * @return 落在 [0, 2^63) 区间的确定性的非负 Long
     */
    public static long vid(String entityKey) {
        if (entityKey == null || entityKey.isEmpty()) {
            throw new IllegalArgumentException("实体业务键不能为空");
        }
        byte[] digest = sha256(entityKey);
        long value = 0L;
        for (int i = 0; i < 8; i++) {
            value = (value << 8) | (digest[i] & 0xFFL);
        }
        // 保留高 63 位，保证恒为非负数
        return value & MAX_ID;
    }

    /**
     * 由端点标识与关系类型派生关系标识（仅供展示）。
     */
    public static long edgeId(long startVid, long endVid, String relationshipType) {
        return vid(startVid + "->" + endVid + ":" + (relationshipType == null ? "" : relationshipType));
    }

    /**
     * 非结构化抽取实体的业务键：{@code name|task_id|doc_id|paragraph_index|entity_type}。
     */
    public static String unstructuredKey(Object name, Object taskId, Object docId, Object paragraphIndex,
            Object entityType) {
        return join(name, taskId, docId, paragraphIndex, entityType);
    }

    /**
     * 结构化抽取实体的业务键：{@code table_name|primary_key_data|task_id}。
     */
    public static String structuredKey(Object tableName, Object primaryKeyData, Object taskId) {
        return join(tableName, primaryKeyData, taskId);
    }

    /**
     * 手工新增实体的业务键：{@code manual:<uuid>}。
     */
    public static String manualKey() {
        return "manual:" + UUID.randomUUID();
    }

    /**
     * 由已存在的标识还原顶点标识：Neo4j 模式下 id 即节点内部标识，两种引擎都直接透传。
     */
    public static long ofExisting(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("顶点标识不能为空");
        }
        return id;
    }

    private static String join(Object... parts) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                sb.append('|');
            }
            sb.append(parts[i] == null ? "" : parts[i]);
        }
        return sb.toString();
    }

    private static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("当前 JDK 不支持 SHA-256", e);
        }
    }
}
