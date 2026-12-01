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
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.alibaba.fastjson2.JSON;

/**
 * nGQL 语句生成器。
 *
 * <p>
 * 所有属性引用一律显式限定为 {@code v.<Tag>.<col>}（design 实现要点），并遵守下列
 * 在目标实例上实测确认的约束：
 * </p>
 * <ul>
 * <li>{@code MATCH (v:<Tag>) WHERE v.<Tag>.<col> == x} 在该 Tag 没有任何索引时报
 * {@code IndexNotFound}，因此生成器<b>不输出 Tag 约束</b>，统一用 {@code MATCH (v)} +
 * {@code v.<Tag>.props_json IS NOT NULL} 表达「顶点挂载某 Tag」，条件恒定可用；</li>
 * <li>{@code ORDER BY} 只接受投影列名，因此分页先投影 {@code id(v) AS vid} 再排序；</li>
 * <li>版本 3.x 的 {@code MATCH} 不支持 {@code SKIP}，分页只能用
 * {@code LIMIT offset + size}；</li>
 * <li>VID 恒为 {@code Long}，可直接内联进语句；属性值一律走命名参数，避免转义问题。</li>
 * </ul>
 *
 * @author qknow
 */
public class NebulaNqlBuilder {

    /** 顶点标识投影列别名，也是唯一允许的排序项。 */
    public static final String VID_ALIAS = "vid";

    /** 一条待执行语句。 */
    public static final class Statement {

        private final String nql;

        private final Map<String, Object> params;

        Statement(String nql, Map<String, Object> params) {
            this.nql = nql;
            this.params = params;
        }

        public String getNql() {
            return nql;
        }

        public Map<String, Object> getParams() {
            return params;
        }
    }

    /**
     * 查询条件：nGQL 谓词片段 + 命名参数。
     */
    public static final class Condition {

        private final List<String> expressions = new ArrayList<>();

        private final Map<String, Object> params = new LinkedHashMap<>();

        /** 要求顶点挂载指定 Tag。 */
        public Condition tag(String tag) {
            expressions.add(tagExists(tag));
            return this;
        }

        /** 要求顶点挂载给定 Tag 中的任意一个（OR 语义）。 */
        public Condition tagOr(Collection<String> tags) {
            if (tags == null || tags.isEmpty()) {
                return this;
            }
            if (tags.size() == 1) {
                return tag(tags.iterator().next());
            }
            List<String> parts = new ArrayList<>();
            for (String tag : tags) {
                parts.add(tagExists(tag));
            }
            expressions.add("(" + String.join(" OR ", parts) + ")");
            return this;
        }

        /** 等值条件，属性归属 Tag 由调用方按列分区规则给出。 */
        public Condition eq(String tag, String column, Object value) {
            if (value == null) {
                return this;
            }
            String name = "c" + params.size();
            expressions.add(qualified(tag, column) + " == $" + name);
            params.put(name, normalize(value));
            return this;
        }

        /** 集合条件，等价于 SQL 的 IN。 */
        public Condition in(String tag, String column, Collection<?> values) {
            if (values == null || values.isEmpty()) {
                return this;
            }
            String name = "c" + params.size();
            expressions.add(qualified(tag, column) + " IN $" + name);
            params.put(name, normalizeCollection(values));
            return this;
        }

        public boolean isEmpty() {
            return expressions.isEmpty();
        }

        /** 生成 {@code WHERE a AND b} 片段；无条件时返回空串。 */
        public String whereClause() {
            return expressions.isEmpty() ? "" : " WHERE " + String.join(" AND ", expressions);
        }

        public String whereClause(String prefix) {
            return expressions.isEmpty() ? "" : " " + prefix + " " + String.join(" AND ", expressions);
        }

        public Map<String, Object> params() {
            return params;
        }
    }

    /** 「顶点挂载某 Tag」的等价谓词：所有写入都会带上 props_json，故非空即挂载。 */
    public static String tagExists(String tag) {
        return qualified(tag, NebulaSchema.COL_PROPS_JSON) + " IS NOT NULL";
    }

    /** 显式限定的属性引用 {@code v.Tag.col}。 */
    public static String qualified(String tag, String column) {
        return "v.`" + tag + "`.`" + column + "`";
    }

    /** UPDATE 语句中的属性引用：无顶点别名前缀，形式为 {@code Tag.col}。 */
    public static String qualifiedForUpdate(String tag, String column) {
        return "`" + tag + "`.`" + column + "`";
    }

    // ==================== 顶点写入 ====================

    /**
     * 单顶点写入：每个 Tag 生成一条 {@code INSERT VERTEX}。
     *
     * <p>
     * Nebula 的同一 Tag 再次插入会覆盖该 Tag 的全部列，因此本方法只用于
     * 属性集完整的写入路径（{@code saveAll} / {@code mergeCreateNode}）。
     * </p>
     */
    public List<Statement> insertVertex(long vid, Map<String, Map<String, Object>> tagValues) {
        List<Statement> statements = new ArrayList<>();
        tagValues.forEach((tag, values) -> {
            if (tag == null || values == null || values.isEmpty()) {
                return;
            }
            Map<String, Object> params = new LinkedHashMap<>();
            List<String> columns = new ArrayList<>();
            List<String> placeholders = new ArrayList<>();
            for (Map.Entry<String, Object> entry : values.entrySet()) {
                String name = "p" + params.size();
                columns.add("`" + entry.getKey() + "`");
                placeholders.add("$" + name);
                params.put(name, normalize(entry.getValue()));
            }
            String nql = "INSERT VERTEX `" + tag + "`(" + String.join(",", columns) + ") VALUES "
                    + vid + ":(" + String.join(",", placeholders) + ")";
            statements.add(new Statement(nql, params));
        });
        return statements;
    }

    /**
     * 多顶点同构写入：相同 Tag、相同列集合的顶点合并为一条语句。
     *
     * @param tag     目标 Tag
     * @param columns 列清单，必须与每个 {@code rows} 元素的值顺序一致
     * @param rows    顶点标识 → 该行的列值（按 {@code columns} 顺序）
     */
    public Statement insertVertices(String tag, List<String> columns, List<VertexRow> rows) {
        Map<String, Object> params = new LinkedHashMap<>();
        List<String> quotedColumns = new ArrayList<>();
        for (String column : columns) {
            quotedColumns.add("`" + column + "`");
        }
        List<String> values = new ArrayList<>();
        for (VertexRow row : rows) {
            List<String> placeholders = new ArrayList<>();
            for (Object value : row.getValues()) {
                String name = "p" + params.size();
                placeholders.add("$" + name);
                params.put(name, normalize(value));
            }
            values.add(row.getVid() + ":(" + String.join(",", placeholders) + ")");
        }
        String nql = "INSERT VERTEX `" + tag + "`(" + String.join(",", quotedColumns) + ") VALUES "
                + String.join(",", values);
        return new Statement(nql, params);
    }

    /**
     * 单 Tag 部分列更新：{@code UPDATE VERTEX <vid> SET Tag.col = $p, ...}。
     *
     * <p>
     * 实测一条语句只能更新一个 Tag 的列，多 Tag 更新必须拆成多条。
     * </p>
     */
    public Statement updateVertex(long vid, String tag, Map<String, Object> values) {
        Map<String, Object> params = new LinkedHashMap<>();
        List<String> assignments = new ArrayList<>();
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            if (entry.getValue() == null) {
                // 删除属性：内联 NULL，避免参数值为 null 时的驱动类型差异
                assignments.add(qualifiedForUpdate(tag, entry.getKey()) + " = NULL");
                continue;
            }
            String name = "u" + params.size();
            assignments.add(qualifiedForUpdate(tag, entry.getKey()) + " = $" + name);
            params.put(name, normalize(entry.getValue()));
        }
        String nql = "UPDATE VERTEX " + vid + " SET " + String.join(", ", assignments);
        return new Statement(nql, params);
    }

    // ==================== 顶点读取 ====================

    /** 按标识读取单个顶点。 */
    public Statement selectVertexById(long vid) {
        return new Statement("MATCH (v) WHERE id(v) == " + vid + " RETURN v", new LinkedHashMap<>());
    }

    /** 按标识集合读取顶点。 */
    public Statement selectVerticesByIds(Collection<Long> vids) {
        return new Statement("MATCH (v) WHERE id(v) IN " + inlineIds(vids) + " RETURN v", new LinkedHashMap<>());
    }

    /** 全量扫描（受硬上限保护）。 */
    public Statement selectVertices(int limit) {
        return new Statement("MATCH (v) RETURN v LIMIT " + limit, new LinkedHashMap<>());
    }

    /** 条件扫描，返回顶点实体。 */
    public Statement selectVertices(Condition condition, int limit) {
        String nql = "MATCH (v)" + condition.whereClause() + " RETURN v LIMIT " + limit;
        return new Statement(nql, condition.params());
    }

    /**
     * 条件扫描，仅投影顶点标识并按标识升序返回。
     *
     * <p>
     * 用作分页第一段查询：{@code MATCH} 不支持 SKIP，只能取 {@code LIMIT offset + size}
     * 后在应用层截取。
     * </p>
     */
    public Statement selectVertexIds(Condition condition, int limit) {
        String nql = "MATCH (v)" + condition.whereClause() + " RETURN id(v) AS " + VID_ALIAS
                + " ORDER BY " + VID_ALIAS + " ASC LIMIT " + limit;
        return new Statement(nql, condition.params());
    }

    /** 条件计数。 */
    public Statement countVertices(Condition condition) {
        String nql = "MATCH (v)" + condition.whereClause() + " RETURN count(v) AS c";
        return new Statement(nql, condition.params());
    }

    /** 条件删除顶点，级联删除关联边。 */
    public Statement deleteVertices(Collection<Long> vids) {
        return new Statement("DELETE VERTEX " + inlineIds(vids) + " WITH EDGE", new LinkedHashMap<>());
    }

    // ==================== 边 ====================

    /** 单条边写入，{@code (src, dst, rank, type)} 相同即覆盖，天然幂等。 */
    public Statement insertEdge(long startVid, long endVid, int rank, Map<String, Object> properties) {
        Map<String, Object> params = new LinkedHashMap<>();
        List<String> columns = new ArrayList<>();
        List<String> placeholders = new ArrayList<>();
        for (Map.Entry<String, Object> entry : properties.entrySet()) {
            String name = "p" + params.size();
            columns.add("`" + entry.getKey() + "`");
            placeholders.add("$" + name);
            params.put(name, normalize(entry.getValue()));
        }
        String nql = "INSERT EDGE `" + NebulaSchema.EDGE_RELATED + "`(" + String.join(",", columns) + ") VALUES "
                + startVid + "->" + endVid + "@" + rank + ":(" + String.join(",", placeholders) + ")";
        return new Statement(nql, params);
    }

    /**
     * 关系列表：起点为满足条件的顶点，只投影前端需要的字段。
     *
     * <p>
     * 与 Neo4j 侧 {@code relListMap} 同形：{@code startId} / {@code startName} /
     * {@code endId} / {@code endName} / {@code relationType}。
     * </p>
     */
    public Statement selectEdges(Condition condition, int limit) {
        String nql = "MATCH (a)-[e:`" + NebulaSchema.EDGE_RELATED + "`]->(b)" + edgeWhere(condition)
                + edgeColumns() + " LIMIT " + limit;
        return new Statement(nql, condition.params());
    }

    /**
     * 按起点标识集合读取关系，用于为顶点集合装配 {@code relationshipEntityMap}。
     */
    public Statement selectEdgesByStartIds(Collection<Long> startVids) {
        String nql = "MATCH (a)-[e:`" + NebulaSchema.EDGE_RELATED + "`]->(b) WHERE id(a) IN "
                + inlineIds(startVids) + edgeColumns();
        return new Statement(nql, new LinkedHashMap<>());
    }

    /** 关系总数。 */
    public Statement countEdges() {
        return new Statement("MATCH ()-[e:`" + NebulaSchema.EDGE_RELATED + "`]->() RETURN count(e) AS c",
                new LinkedHashMap<>());
    }

    /** 关系类型去重数。 */
    public Statement countDistinctRelationTypes() {
        return new Statement("MATCH ()-[e:`" + NebulaSchema.EDGE_RELATED + "`]->() RETURN count(DISTINCT e.`"
                + NebulaSchema.EDGE_COL_REL_TYPE + "`) AS c", new LinkedHashMap<>());
    }

    // ==================== 内部工具 ====================

    /** 关系投影列，与 Neo4j 侧 {@code relListMap} 的 key 同名。 */
    private static String edgeColumns() {
        return " RETURN id(a) AS startId, a.`" + NebulaSchema.TAG_DYNAMIC_ENTITY + "`.`" + NebulaSchema.COL_NAME
                + "` AS startName, id(b) AS endId, b.`" + NebulaSchema.TAG_DYNAMIC_ENTITY + "`.`"
                + NebulaSchema.COL_NAME + "` AS endName, e.`" + NebulaSchema.EDGE_COL_REL_TYPE + "` AS relationType";
    }

    /** 关系条件使用 {@code a.<Tag>.<col>} 限定，因此把顶点别名 v 换成 a。 */
    private static String edgeWhere(Condition condition) {
        return condition.isEmpty() ? "" : condition.whereClause().replace("v.`", "a.`");
    }

    private static String inlineIds(Collection<Long> vids) {
        List<String> ids = new ArrayList<>();
        for (Long vid : vids) {
            if (vid != null) {
                ids.add(String.valueOf(vid));
            }
        }
        if (ids.isEmpty()) {
            // 空集合时给一个必然不命中的 VID，避免生成非法语句
            ids.add("-1");
        }
        return "[" + String.join(",", ids) + "]";
    }

    /**
     * 参数值归一化：整型统一为 {@code Long}（Nebula int64），浮点统一为 {@code Double}，
     * 复杂对象序列化为 JSON 文本，保证驱动不因 Java 类型差异报错。
     */
    static Object normalize(Object value) {
        if (value == null || value instanceof String || value instanceof Boolean || value instanceof Long
                || value instanceof Double) {
            return value;
        }
        if (value instanceof Integer || value instanceof Short || value instanceof Byte) {
            return ((Number) value).longValue();
        }
        if (value instanceof Float) {
            return ((Number) value).doubleValue();
        }
        if (value instanceof Number) {
            return value;
        }
        if (value instanceof Collection || value instanceof Object[]) {
            return normalizeCollection(value instanceof Collection ? (Collection<?>) value : List.of((Object[]) value));
        }
        return JSON.toJSONString(value);
    }

    static List<Object> normalizeCollection(Collection<?> values) {
        List<Object> result = new ArrayList<>(values.size());
        for (Object value : values) {
            result.add(normalize(value));
        }
        return result;
    }

    /**
     * 单行顶点写入数据。
     */
    public static final class VertexRow {

        private final long vid;

        private final List<Object> values;

        public VertexRow(long vid, List<Object> values) {
            this.vid = vid;
            this.values = values;
        }

        public long getVid() {
            return vid;
        }

        public List<Object> getValues() {
            return values;
        }
    }
}
