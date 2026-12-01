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
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Data;

/**
 * NebulaGraph 连接参数。
 *
 * <p>
 * 所有取值只来自根目录 {@code .env} 的 {@code NEBULA_*} 占位符，
 * 配置文件中不得出现明文地址、账号或密码。
 * </p>
 *
 * <p>
 * 校验由 {@link #validate()} 显式触发（而不是 Bean Validation），
 * 以保证 {@code graph.engine=neo4j} 时不会因为缺少 Nebula 变量而启动失败。
 * </p>
 *
 * @author qknow
 */
@Data
@ConfigurationProperties(prefix = "graph.nebula")
public class NebulaProperties {

    /** 必填：graphd 地址列表，逗号分隔，例如 {@code 127.0.0.1:9669}。 */
    public static final String KEY_HOSTS = "NEBULA_HOSTS";

    /** 必填：登录用户。 */
    public static final String KEY_USER = "NEBULA_USER";

    /** 必填：登录密码。 */
    public static final String KEY_PASSWORD = "NEBULA_PASSWORD";

    /** 必填：目标 Space 名。 */
    public static final String KEY_SPACE = "NEBULA_SPACE";

    private String hosts;

    private String user;

    private String password;

    private String space;

    /** 连接池最大连接数。 */
    private int poolMaxSize = 10;

    /** 单次请求超时（毫秒）。 */
    private long timeoutMs = 5000L;

    /** 写入分片阈值，单条 nGQL 语句承载的最大行数。 */
    private int batchSize = 200;

    /** 需要应用层过滤时的结果集上限，超过阈值截断并记录 WARN。 */
    private int queryLimit = 10000;

    /** 依赖索引的查询前等待索引就绪的最长时间（毫秒）。 */
    private long indexWaitMs = 30000L;

    /**
     * 校验必填项，一次性列出全部缺失变量。
     *
     * @throws IllegalStateException 存在缺失项
     */
    public void validate() {
        List<String> missing = new ArrayList<>();
        if (isBlank(hosts)) {
            missing.add(KEY_HOSTS);
        }
        if (isBlank(user)) {
            missing.add(KEY_USER);
        }
        if (isBlank(password)) {
            missing.add(KEY_PASSWORD);
        }
        if (isBlank(space)) {
            missing.add(KEY_SPACE);
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException("graph.engine=nebula 时以下环境变量不能为空: "
                    + String.join(", ", missing));
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
