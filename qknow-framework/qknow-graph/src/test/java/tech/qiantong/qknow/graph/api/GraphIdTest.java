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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@link GraphId} 派生契约：确定性、非负性、可复现性。
 *
 * <p>
 * 这三点是 Nebula 侧「重复写入天然幂等」的前提，任何一项被破坏都会导致
 * 同一批数据重复写入后顶点数量翻倍，因此作为纯单元测试守卫。
 * </p>
 *
 * @author qknow
 */
class GraphIdTest {

    @Test
    @DisplayName("同一业务键派生同一 vid")
    void vidIsDeterministic() {
        String key = GraphId.unstructuredKey("张三", 1L, 2L, 3, "Person");
        assertEquals(GraphId.vid(key), GraphId.vid(key));
    }

    @Test
    @DisplayName("vid 恒为非负数，且落在 63 位区间")
    void vidIsNonNegative() {
        for (int i = 0; i < 2000; i++) {
            long vid = GraphId.vid("entity-" + i);
            assertTrue(vid >= 0L, "vid 必须非负: " + vid);
        }
    }

    @Test
    @DisplayName("不同业务键派生不同 vid（抽样，无碰撞）")
    void vidDiffersPerKey() {
        Set<Long> vids = new HashSet<>();
        for (int i = 0; i < 2000; i++) {
            vids.add(GraphId.vid("entity-" + i));
        }
        assertEquals(2000, vids.size());
    }

    @Test
    @DisplayName("业务键为空时直接拒绝，避免派生出一个稳定的空键 vid")
    void vidRejectsBlankKey() {
        assertThrows(IllegalArgumentException.class, () -> GraphId.vid(null));
        assertThrows(IllegalArgumentException.class, () -> GraphId.vid(""));
    }

    @Test
    @DisplayName("关系标识由两端 vid 与关系类型共同决定")
    void edgeIdDependsOnEndpointsAndType() {
        long start = GraphId.vid("a");
        long end = GraphId.vid("b");
        long edge = GraphId.edgeId(start, end, "任职于");
        assertEquals(edge, GraphId.edgeId(start, end, "任职于"));
        assertNotEquals(edge, GraphId.edgeId(end, start, "任职于"));
        assertNotEquals(edge, GraphId.edgeId(start, end, "隶属于"));
        assertTrue(edge >= 0L);
    }

    @Test
    @DisplayName("业务键用 | 拼接，null 视为空串")
    void businessKeysUseStableSeparator() {
        assertEquals("张三|1|2|3|Person", GraphId.unstructuredKey("张三", 1L, 2L, 3, "Person"));
        assertEquals("t|k|1", GraphId.structuredKey("t", "k", 1L));
        assertEquals("t||1", GraphId.structuredKey("t", null, 1L));
        assertTrue(GraphId.manualKey().startsWith("manual:"));
    }
}
