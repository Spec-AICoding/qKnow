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
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.vesoft.nebula.client.graph.SessionPool;
import com.vesoft.nebula.client.graph.SessionPoolConfig;
import com.vesoft.nebula.client.graph.data.HostAddress;
import com.vesoft.nebula.client.graph.data.ResultSet;

import tech.qiantong.qknow.graph.api.GraphStoreException;

import lombok.extern.slf4j.Slf4j;

/**
 * Nebula 连接池与会话管理。
 *
 * <p>
 * {@link SessionPoolConfig} 在构造时即绑定 Space，因此不需要再显式执行 {@code USE <space>}；
 * 池大小、超时与重连策略全部来自 {@link NebulaProperties}。
 * </p>
 *
 * <p>
 * 启动时做一次连通性校验：连接池初始化失败或探测语句失败都直接抛
 * {@link GraphStoreException}，避免应用带着不可用的图存储启动。
 * </p>
 *
 * @author qknow
 */
@Slf4j
public class NebulaSessionFactory implements AutoCloseable {

    private final NebulaProperties properties;

    private final SessionPool sessionPool;

    public NebulaSessionFactory(NebulaProperties properties) {
        properties.validate();
        this.properties = properties;

        // 3.8.x 签名为 (addresses, spaceName, username, password)：spaceName 在第 2 位，
        // 四个参数均为 String，顺序错位不会报编译错，只会在认证阶段以 username=密码值 失败
        SessionPoolConfig config = new SessionPoolConfig(parseHosts(properties.getHosts()),
                properties.getSpace(), properties.getUser(), properties.getPassword())
                .setMinSessionSize(1)
                .setMaxSessionSize(Math.max(1, properties.getPoolMaxSize()))
                .setTimeout((int) Math.max(1000L, properties.getTimeoutMs()))
                .setReconnect(true);
        this.sessionPool = new SessionPool(config);
        if (!this.sessionPool.init()) {
            throw new GraphStoreException("Nebula 连接池初始化失败: hosts=" + properties.getHosts()
                    + ", space=" + properties.getSpace() + "，请确认 graphd 可达且 Space 已创建");
        }
        verifyConnection();
        log.info("Nebula 连接已就绪: hosts={}, space={}, poolMaxSize={}",
                properties.getHosts(), properties.getSpace(), properties.getPoolMaxSize());
    }

    /**
     * 执行 nGQL（无参数）。
     */
    public ResultSet execute(String nql) {
        try {
            return sessionPool.execute(nql);
        } catch (Exception e) {
            throw new GraphStoreException("Nebula 语句执行失败: " + brief(nql) + " -> " + e.getMessage(), e);
        }
    }

    /**
     * 执行带命名参数的 nGQL。
     */
    public ResultSet execute(String nql, Map<String, Object> params) {
        if (params == null || params.isEmpty()) {
            return execute(nql);
        }
        try {
            return sessionPool.execute(nql, params);
        } catch (Exception e) {
            throw new GraphStoreException("Nebula 语句执行失败: " + brief(nql) + " -> " + e.getMessage(), e);
        }
    }

    /**
     * 执行 nGQL 并要求成功，失败时抛出带错误码与语句摘要的异常。
     */
    public ResultSet executeChecked(String nql) {
        ResultSet resultSet = execute(nql);
        requireSuccess(resultSet, nql);
        return resultSet;
    }

    /**
     * 执行带参数的 nGQL 并要求成功。
     */
    public ResultSet executeChecked(String nql, Map<String, Object> params) {
        ResultSet resultSet = execute(nql, params);
        requireSuccess(resultSet, nql);
        return resultSet;
    }

    public NebulaProperties getProperties() {
        return properties;
    }

    @Override
    public void close() {
        try {
            sessionPool.close();
        } catch (Exception e) {
            log.warn("Nebula 连接池关闭异常: {}", e.getMessage());
        }
    }

    /**
     * 从 {@code host:port,host:port} 解析图数据库地址。
     */
    static List<HostAddress> parseHosts(String hosts) {
        List<HostAddress> addresses = new ArrayList<>();
        if (hosts == null) {
            return addresses;
        }
        for (String raw : Arrays.stream(hosts.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                .collect(Collectors.toList())) {
            int idx = raw.lastIndexOf(':');
            if (idx <= 0 || idx == raw.length() - 1) {
                throw new GraphStoreException("NEBULA_HOSTS 格式非法: [" + raw + "]，应为 host:port");
            }
            addresses.add(new HostAddress(raw.substring(0, idx), Integer.parseInt(raw.substring(idx + 1))));
        }
        if (addresses.isEmpty()) {
            throw new GraphStoreException("NEBULA_HOSTS 不能为空");
        }
        return addresses;
    }

    /**
     * 探测连接：执行一条不触达任何 Schema 的语句。
     */
    private void verifyConnection() {
        ResultSet resultSet = execute("RETURN 1 AS ok");
        if (!resultSet.isSucceeded()) {
            close();
            throw new GraphStoreException("Nebula 连通性校验失败: " + resultSet.getErrorCode()
                    + " : " + resultSet.getErrorMessage());
        }
    }

    static void requireSuccess(ResultSet resultSet, String nql) {
        if (resultSet != null && !resultSet.isSucceeded()) {
            throw new GraphStoreException("Nebula 语句执行失败(" + resultSet.getErrorCode() + "): "
                    + resultSet.getErrorMessage() + "，语句: " + brief(nql));
        }
    }

    static String brief(String nql) {
        if (nql == null) {
            return "";
        }
        String single = nql.replaceAll("\\s+", " ").trim();
        return single.length() <= 200 ? single : single.substring(0, 200) + "...";
    }
}
