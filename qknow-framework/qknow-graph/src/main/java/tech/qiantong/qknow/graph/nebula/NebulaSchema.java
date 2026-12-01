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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Nebula Schema 登记表。
 *
 * <p>
 * 本类与 {@code sql/nebula/02_tag_edge.ngql}、{@code sql/nebula/03_index.ngql} 同源，
 * 是「代码常量 ↔ DDL 脚本」共享契约：新增 Tag、提升列或索引时必须同步修改脚本，
 * 启动自检会比对标签枚举取值与本登记表。
 * </p>
 *
 * <p>
 * 列分区规则（design D4）：公共属性只落在 {@code DynamicEntity}，业务属性只落在业务 Tag，
 * 同一逻辑属性只占用一个存储位置；清单外的属性统一序列化进 {@code props_json}。
 * </p>
 *
 * @author qknow
 */
public final class NebulaSchema {

    /** 父类型 Tag，所有实体顶点都必须挂载。 */
    public static final String TAG_DYNAMIC_ENTITY = "DynamicEntity";

    /** 结构化抽取业务 Tag。 */
    public static final String TAG_EXT_STRUCK = "ExtStruck";

    /** 非结构化抽取业务 Tag。 */
    public static final String TAG_EXT_UNSTRUCK = "ExtUnStruck";

    /** 手工建图业务 Tag。 */
    public static final String TAG_GRAPH_ENTITY = "GraphEntity";

    /**
     * 单一 Edge 类型。Nebula 的 Edge 类型属于 DDL，无法由运行时字符串决定，
     * 因此业务关系名写入 {@link #EDGE_COL_REL_TYPE} 属性（design D6）。
     */
    public static final String EDGE_RELATED = "RELATED";

    /** 关系类型列：承载业务关系名。 */
    public static final String EDGE_COL_REL_TYPE = "rel_type";

    /** JSON 列：承载未提升为独立列的属性。 */
    public static final String COL_PROPS_JSON = "props_json";

    public static final String COL_NAME = "name";
    public static final String COL_RELEASE_STATUS = "release_status";
    public static final String COL_GRAPH_ID = "graph_id";
    public static final String COL_TASK_ID = "task_id";
    public static final String COL_TABLE_NAME = "table_name";
    public static final String COL_PRIMARY_KEY_DATA = "primary_key_data";
    public static final String COL_ENTITY_TYPE = "entity_type";
    public static final String COL_SCHEMA_ID = "schema_id";
    public static final String COL_SCHEMA_NAME = "schema_name";
    public static final String COL_DOC_ID = "doc_id";
    public static final String COL_PARAGRAPH_INDEX = "paragraph_index";

    /**
     * 索引名与 {@code sql/nebula/03_index.ngql} 逐字一致。
     *
     * <p>
     * 依赖索引的查询前由 {@code NebulaIndexGuard} 轮询索引状态，索引缺失时抛错，
     * 不得返回空结果伪装成功。
     * </p>
     */
    public static final String IDX_DYNAMIC_ENTITY_RELEASE_STATUS = "idx_dynamic_entity_release_status";
    public static final String IDX_DYNAMIC_ENTITY_NAME = "idx_dynamic_entity_name";
    public static final String IDX_DYNAMIC_ENTITY_GRAPH_ID = "idx_dynamic_entity_graph_id";
    public static final String IDX_EXT_STRUCK_TASK_ID = "idx_ext_struck_task_id";
    public static final String IDX_EXT_STRUCK_TABLE_PRIMARY_KEY = "idx_ext_struck_table_primary_key";
    public static final String IDX_EXT_UNSTRUCK_TASK_ID = "idx_ext_unstruck_task_id";
    public static final String IDX_EXT_UNSTRUCK_DOC_PARAGRAPH = "idx_ext_unstruck_doc_paragraph";
    public static final String IDX_RELATED_REL_TYPE = "idx_related_rel_type";

    /**
     * Tag → 列清单。{@code props_json} 是每个 Tag 都有的 JSON 列，不计入提升列。
     */
    private static final Map<String, Set<String>> TAG_COLUMNS;

    /**
     * 属性名别名：写入侧部分调用点使用驼峰（如 {@code paragraphIndex}），
     * 而归一化后的物理列名是 {@code paragraph_index}。
     */
    private static final Map<String, String> PROPERTY_ALIASES;

    /**
     * Tag → (列 → 索引名)。只登记可用于下推过滤的提升列；字符串索引带长度，数值索引不带长度。
     */
    private static final Map<String, Map<String, String>> COLUMN_INDEXES;

    /**
     * 数值列：写入与过滤统一按 int64 处理，调用方传字符串标量时需转为 {@code Long}。
     */
    private static final Set<String> NUMERIC_COLUMNS;

    static {
        Map<String, Set<String>> columns = new LinkedHashMap<>();
        columns.put(TAG_DYNAMIC_ENTITY, orderedSet(COL_NAME, COL_RELEASE_STATUS, COL_GRAPH_ID));
        columns.put(TAG_EXT_STRUCK, orderedSet(COL_TASK_ID, COL_TABLE_NAME, COL_PRIMARY_KEY_DATA,
                COL_ENTITY_TYPE, COL_SCHEMA_ID));
        columns.put(TAG_EXT_UNSTRUCK, orderedSet(COL_TASK_ID, COL_DOC_ID, COL_PARAGRAPH_INDEX,
                COL_ENTITY_TYPE, COL_SCHEMA_NAME));
        columns.put(TAG_GRAPH_ENTITY, orderedSet());
        TAG_COLUMNS = Collections.unmodifiableMap(columns);

        Map<String, String> aliases = new LinkedHashMap<>();
        aliases.put("paragraphIndex", COL_PARAGRAPH_INDEX);
        PROPERTY_ALIASES = Collections.unmodifiableMap(aliases);

        Map<String, Map<String, String>> indexes = new LinkedHashMap<>();
        indexes.put(TAG_DYNAMIC_ENTITY, indexMap(
                COL_RELEASE_STATUS, IDX_DYNAMIC_ENTITY_RELEASE_STATUS,
                COL_GRAPH_ID, IDX_DYNAMIC_ENTITY_GRAPH_ID,
                COL_NAME, IDX_DYNAMIC_ENTITY_NAME));
        indexes.put(TAG_EXT_STRUCK, indexMap(
                COL_TASK_ID, IDX_EXT_STRUCK_TASK_ID,
                COL_TABLE_NAME, IDX_EXT_STRUCK_TABLE_PRIMARY_KEY,
                COL_PRIMARY_KEY_DATA, IDX_EXT_STRUCK_TABLE_PRIMARY_KEY));
        indexes.put(TAG_EXT_UNSTRUCK, indexMap(
                COL_TASK_ID, IDX_EXT_UNSTRUCK_TASK_ID,
                COL_DOC_ID, IDX_EXT_UNSTRUCK_DOC_PARAGRAPH,
                COL_PARAGRAPH_INDEX, IDX_EXT_UNSTRUCK_DOC_PARAGRAPH));
        indexes.put(EDGE_RELATED, indexMap(EDGE_COL_REL_TYPE, IDX_RELATED_REL_TYPE));
        COLUMN_INDEXES = Collections.unmodifiableMap(indexes);

        NUMERIC_COLUMNS = orderedSet(COL_RELEASE_STATUS, COL_GRAPH_ID, COL_TASK_ID, COL_DOC_ID,
                COL_PARAGRAPH_INDEX, COL_ENTITY_TYPE, COL_SCHEMA_ID);
    }

    private NebulaSchema() {
    }

    /**
     * 全部 Tag，顺序与 DDL 脚本一致。
     */
    public static Set<String> tags() {
        return TAG_COLUMNS.keySet();
    }

    /**
     * 判断给定名称是否为已登记的 Tag。
     */
    public static boolean isTag(String name) {
        return name != null && TAG_COLUMNS.containsKey(name);
    }

    /**
     * Tag 的提升列清单（不含 {@code props_json}）。
     */
    public static Set<String> promotedColumns(String tag) {
        Set<String> columns = TAG_COLUMNS.get(tag);
        return columns == null ? Collections.emptySet() : columns;
    }

    /**
     * 属性名归一化：驼峰别名统一为物理列名，其余属性原样返回。
     */
    public static String canonicalProperty(String property) {
        if (property == null) {
            return null;
        }
        return PROPERTY_ALIASES.getOrDefault(property, property);
    }

    /**
     * 判定属性应落在哪个 Tag 上。
     *
     * @param property    已归一化的属性名
     * @param businessTag 业务 Tag，可为 null
     * @return 归属 Tag；返回 null 表示该属性应写入 {@code props_json}
     */
    public static String ownerTagOf(String property, String businessTag) {
        if (property == null) {
            return null;
        }
        if (businessTag != null && !TAG_DYNAMIC_ENTITY.equals(businessTag)
                && promotedColumns(businessTag).contains(property)) {
            return businessTag;
        }
        if (promotedColumns(TAG_DYNAMIC_ENTITY).contains(property)) {
            return TAG_DYNAMIC_ENTITY;
        }
        return null;
    }

    /**
     * 解析 {@code "DynamicEntity:ExtUnStruck"} 形式的标签串为有序 Tag 列表。
     *
     * <p>
     * 父类型 Tag 永远排在第一位，保证写入语句的列顺序稳定。
     * </p>
     *
     * @param labelSpec Neo4j 风格的标签串，可能是单个标签
     * @return 去重后的 Tag 列表
     * @throws IllegalArgumentException 出现未登记的标签
     */
    public static List<String> vertexTags(String labelSpec) {
        if (labelSpec == null || labelSpec.isBlank()) {
            return List.of(TAG_DYNAMIC_ENTITY);
        }
        Set<String> tags = new LinkedHashSet<>();
        tags.add(TAG_DYNAMIC_ENTITY);
        for (String raw : labelSpec.split(":")) {
            String tag = raw.trim();
            if (tag.isEmpty()) {
                continue;
            }
            if (!isTag(tag)) {
                throw new IllegalArgumentException("未在 NebulaSchema 登记的标签: " + tag
                        + "，合法取值: " + tags());
            }
            tags.add(tag);
        }
        return new ArrayList<>(tags);
    }

    private static Set<String> orderedSet(String... values) {
        Set<String> set = new LinkedHashSet<>();
        Collections.addAll(set, values);
        return set;
    }

    /**
     * 由业务关系名派生边 rank。
     *
     * <p>
     * Nebula 同一条边由 {@code (src, dst, rank, edge_type)} 唯一确定，只允许一种 Edge 类型，
     * 若 rank 固定为 0，同一对端点上的不同关系类型会互相覆盖。这里对关系名做 SHA-256
     * 取高 31 位作为非负 rank：不同类型得到不同 rank（互不覆盖），同类型稳定复现（写入幂等）。
     * </p>
     *
     * @param relationshipType 业务关系名
     * @return 非负 int32 rank；关系名为空时返回 0
     */
    public static int edgeRankOf(String relationshipType) {
        if (relationshipType == null || relationshipType.isEmpty()) {
            return 0;
        }
        byte[] digest = sha256(relationshipType);
        int value = ((digest[0] & 0xFF) << 24) | ((digest[1] & 0xFF) << 16)
                | ((digest[2] & 0xFF) << 8) | (digest[3] & 0xFF);
        return value & 0x7FFFFFFF;
    }

    /**
     * 列 → 索引名；不存在索引时返回 {@code null}。
     */
    public static String indexOf(String tag, String column) {
        Map<String, String> map = COLUMN_INDEXES.get(tag);
        return map == null ? null : map.get(column);
    }

    /**
     * 判断列是否为数值列（int64）。
     */
    public static boolean isNumericColumn(String column) {
        return column != null && NUMERIC_COLUMNS.contains(column);
    }

    /**
     * 列出声明了指定提升列的全部 Tag（同一列可能在多个 Tag 上存在，如 {@code task_id}）。
     */
    public static List<String> ownersOf(String column) {
        List<String> owners = new ArrayList<>();
        if (column == null) {
            return owners;
        }
        TAG_COLUMNS.forEach((tag, columns) -> {
            if (columns.contains(column)) {
                owners.add(tag);
            }
        });
        return owners;
    }

    private static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 摘要算法不可用", e);
        }
    }

    private static Map<String, String> indexMap(String... pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return map;
    }
}
