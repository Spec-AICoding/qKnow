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

import java.util.HashMap;
import java.util.Map;

import com.vesoft.nebula.client.graph.data.ResultSet;
import com.vesoft.nebula.client.graph.data.ValueWrapper;

import tech.qiantong.qknow.graph.api.GraphStoreException;

import lombok.extern.slf4j.Slf4j;

/**
 * 索引状态守卫。
 *
 * <p>
 * Nebula 的索引重建是异步的：{@code REBUILD TAG INDEX} 之后状态会经历
 * {@code QUEUE / RUNNING / FINISHED}。依赖索引的查询在索引未就绪时可能返回空结果，
 * 因此执行前必须轮询 {@code SHOW TAG INDEX STATUS}，非 {@code FINISHED} 时等待至超时并抛错，
 * 不允许把「索引未就绪」伪装成「没有数据」。
 * </p>
 *
 * @author qknow
 */
@Slf4j
public class NebulaIndexGuard {

    private static final String FINISHED = "FINISHED";

    private static final long POLL_INTERVAL_MS = 1000L;

    private final NebulaSessionFactory sessionFactory;

    public NebulaIndexGuard(NebulaSessionFactory sessionFactory) {
        this.sessionFactory = sessionFactory;
    }

    /**
     * 确认 Tag 指定列的索引已就绪。
     *
     * @param tag    Tag 名
     * @param column 列名
     * @throws GraphStoreException 索引不存在或等待超时
     */
    public void ensureReady(String tag, String column) {
        String indexName = NebulaSchema.indexOf(tag, column);
        if (indexName == null) {
            return;
        }
        long deadline = System.currentTimeMillis()
                + Math.max(POLL_INTERVAL_MS, sessionFactory.getProperties().getIndexWaitMs());
        String status = null;
        while (System.currentTimeMillis() <= deadline) {
            status = statusOf(indexName, false);
            if (FINISHED.equalsIgnoreCase(status)) {
                return;
            }
            if (status == null) {
                break;
            }
            sleep();
        }
        throw new GraphStoreException("Nebula 索引未就绪: tag=" + tag + ", column=" + column
                + ", index=" + indexName + ", status=" + status
                + "，请先执行 sql/nebula/03_index.ngql 并完成 REBUILD");
    }

    /**
     * 确认多个列的索引就绪。
     */
    public void ensureReady(String tag, Iterable<String> columns) {
        for (String column : columns) {
            ensureReady(tag, column);
        }
    }

    /**
     * 读取索引状态；索引不存在时返回 {@code null}。
     */
    public String statusOf(String indexName, boolean warnIfMissing) {
        ResultSet resultSet = sessionFactory.execute("SHOW TAG INDEX STATUS");
        if (resultSet == null || !resultSet.isSucceeded()) {
            return null;
        }
        Map<String, String> statuses = new HashMap<>();
        for (int i = 0; i < resultSet.rowsSize(); i++) {
            ResultSet.Record record = resultSet.rowValues(i);
            ValueWrapper name = record.get("Name");
            ValueWrapper status = record.get("Index Status");
            if (name != null && name.isString() && status != null && status.isString()) {
                statuses.put(asString(name), asString(status));
            }
        }
        String status = statuses.get(indexName);
        if (status == null && warnIfMissing) {
            log.warn("Nebula 索引不存在: {}，当前索引: {}", indexName, statuses.keySet());
        }
        return status;
    }

    private static String asString(ValueWrapper value) {
        try {
            return value.asString();
        } catch (Exception e) {
            return value.toString();
        }
    }

    private static void sleep() {
        try {
            Thread.sleep(POLL_INTERVAL_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GraphStoreException("等待 Nebula 索引就绪时被中断", e);
        }
    }
}
