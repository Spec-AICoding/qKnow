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

/**
 * 图存储执行异常。
 *
 * <p>
 * 用于把底层驱动异常转换为带上下文（Space / Tag / 列 / 语句摘要）的运行时异常，
 * 便于排障时定位到具体对象，而不是拿到一句笼统的连接失败。
 * </p>
 *
 * @author qknow
 */
public class GraphStoreException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public GraphStoreException(String message) {
        super(message);
    }

    public GraphStoreException(String message, Throwable cause) {
        super(message, cause);
    }
}
