#!/usr/bin/env bash
# ------------------------------------------------------------------
# Nebula Schema 初始化脚本
#
# 职责：建 Space（INT64 VID）→ 4 Tag + RELATED 边 → 索引 + REBUILD → 轮询至 FINISHED
# 参数来源：项目根 .env 的 NEBULA_* 变量（与 deployment/start.sh 同款加载逻辑）
# 执行器：jshell + 本地 m2 的 nebula client jar（无需安装 nebula-console）
#
# 用法：
#   sh deployment/init/init-nebula-schema.sh [--space <name>]
#
# 可用环境变量（均有默认值）：
#   NEBULA_PARTITION_NUM    Space 分片数，默认 10（创建后不可改）
#   NEBULA_REPLICA_FACTOR   副本数，默认 1（单 storage 节点必须为 1）
#   NEBULA_HEARTBEAT_WAIT   CREATE SPACE 后等待心跳的秒数，默认 40（2 个心跳周期）
#   NEBULA_INDEX_WAIT_MS    索引 REBUILD 就绪等待上限（毫秒），默认 120000
#   ENV_FILE                .env 路径，默认 <项目根>/.env
#   QKNOW_M2                maven 仓库路径，默认 ~/.m2/repository
# ------------------------------------------------------------------
set -eu

HERE="$(cd "$(dirname "$0")" && pwd)"
QKNOW_HOME="$(cd "$HERE/../.." && pwd)"
ENV_FILE="${ENV_FILE:-$QKNOW_HOME/.env}"

# ----- 加载 .env（与 deployment/start.sh 同款逐行导出） -----
if [ -f "$ENV_FILE" ]; then
    while IFS= read -r line || [ -n "$line" ]; do
        case "$line" in ''|'#'*) continue ;; esac
        case "$line" in *=*) export "${line%%=*}"="${line#*=}" ;; *) continue ;; esac
    done < "$ENV_FILE"
fi

# ----- 参数解析 -----
SPACE="${NEBULA_SPACE:-}"
while [ $# -gt 0 ]; do
    case "$1" in
        --space) SPACE="${2:?--space 缺少值}"; shift 2 ;;
        *) echo "[错误] 未知参数: $1"; echo "用法: $0 [--space <name>]"; exit 1 ;;
    esac
done

HOSTS="${NEBULA_HOSTS:-}"
NUSER="${NEBULA_USER:-}"
NPASS="${NEBULA_PASSWORD:-}"

MISSING=""
[ -z "$HOSTS" ] && MISSING="$MISSING NEBULA_HOSTS"
[ -z "$NUSER" ] && MISSING="$MISSING NEBULA_USER"
[ -z "$NPASS" ] && MISSING="$MISSING NEBULA_PASSWORD"
[ -z "$SPACE" ] && MISSING="$MISSING NEBULA_SPACE"
if [ -n "$MISSING" ]; then
    echo "[错误] 缺少环境变量:$MISSING（检查 $ENV_FILE）"
    exit 1
fi

PARTITION_NUM="${NEBULA_PARTITION_NUM:-10}"
REPLICA_FACTOR="${NEBULA_REPLICA_FACTOR:-1}"
HEARTBEAT_WAIT="${NEBULA_HEARTBEAT_WAIT:-40}"
INDEX_WAIT_MS="${NEBULA_INDEX_WAIT_MS:-120000}"
REBUILD_WAIT_S="${NEBULA_REBUILD_WAIT_S:-25}"

TAG_EDGE_FILE="$QKNOW_HOME/sql/nebula/02_tag_edge.ngql"
INDEX_FILE="$QKNOW_HOME/sql/nebula/03_index.ngql"
for f in "$TAG_EDGE_FILE" "$INDEX_FILE"; do
    [ -f "$f" ] || { echo "[错误] 找不到 DDL 文件: $f"; exit 1; }
done

# ----- 定位 jshell 依赖 jar（优先 m2 中已验证版本，缺省回退目录内最新版） -----
command -v jshell >/dev/null 2>&1 || { echo "[错误] 未找到 jshell，请确认 JDK 17 已安装"; exit 1; }
M2="${QKNOW_M2:-$HOME/.m2/repository}"
pick_jar() { # $1=artifact 目录 $2=版本目录/精确文件名 $3=文件名通配（在版本目录下匹配）
    if [ -n "$2" ] && [ -f "$1/$2" ]; then echo "$1/$2"; return 0; fi
    ls -d "$1"/*/${3:-'*'} 2>/dev/null | grep -v -e sources -e javadoc | sort -V | tail -1
}
CLIENT_JAR="$(pick_jar "$M2/com/vesoft/client" "3.8.4/client-3.8.4.jar" "client-*.jar")"
POOL_JAR="$(pick_jar "$M2/org/apache/commons/commons-pool2" "2.11.1/commons-pool2-2.11.1.jar" "commons-pool2-*.jar")"
SLF4J_JAR="$(pick_jar "$M2/org/slf4j/slf4j-api" "2.0.13/slf4j-api-2.0.13.jar" "slf4j-api-*.jar")"
GUAVA_JAR="$(pick_jar "$M2/com/google/guava/guava" "33.2.1-jre/guava-33.2.1-jre.jar" "guava-33.*-jre.jar")"
DEPS_MISSING=""
for j in "$CLIENT_JAR" "$POOL_JAR" "$SLF4J_JAR" "$GUAVA_JAR"; do
    [ -n "$j" ] && [ -f "$j" ] || DEPS_MISSING="$DEPS_MISSING $j"
done
if [ -n "$DEPS_MISSING" ]; then
    echo "[错误] 缺少依赖 jar:$DEPS_MISSING"
    exit 1
fi
CP="$CLIENT_JAR:$POOL_JAR:$SLF4J_JAR:$GUAVA_JAR"

# ----- 导出给 jshell 子进程的连接与运行参数 -----
export NG_HOSTS="$HOSTS" NG_USER="$NUSER" NG_PASS="$NPASS" NG_SPACE="$SPACE"
export NG_PARTITIONS="$PARTITION_NUM" NG_REPLICAS="$REPLICA_FACTOR" NG_INDEX_WAIT_MS="$INDEX_WAIT_MS"

# ----- DDL 预处理：去注释、去 USE 行（由脚本统一绑定 Space）、按分号拆行 -----
TMP_DIR="$(mktemp -d /tmp/qknow-nebula-init.XXXXXX)"
trap 'rm -rf "$TMP_DIR"' EXIT
# jshell 的 System.exit 不会传递退出码，成败判定依赖输出哨兵标记
check_ng_log() { # $1=日志文件 $2=场景说明
    if grep -q '^\[NG_FAIL\]' "$1"; then
        echo "[错误] $2 失败，详见上方执行器输出"
        exit 1
    fi
    if ! grep -q '^\[NG_OK\]' "$1"; then
        echo "[错误] $2 未正常完成"
        exit 1
    fi
}
prep_ngql() { # $1=ngql 文件 $2=输出文件（每行一条语句）
    sed -e 's/--.*$//' "$1" \
        | grep -ivE '^[[:space:]]*USE[[:space:]]' \
        | tr '\n' ' ' \
        | tr -s ' ' \
        | tr ';' '\n' \
        | sed -e 's/^[[:space:]]*//' -e '/^$/d' > "$2"
}
prep_ngql "$TAG_EDGE_FILE" "$TMP_DIR/tag_edge.txt"
prep_ngql "$INDEX_FILE" "$TMP_DIR/index_all.txt"
# CREATE INDEX 与 REBUILD 之间需要心跳同步（立即 REBUILD 报 -1009 Index not found），拆开执行
if grep '^REBUILD' "$TMP_DIR/index_all.txt" > "$TMP_DIR/index_rebuild.txt"; then
    grep -v '^REBUILD' "$TMP_DIR/index_all.txt" | grep -v '^$' > "$TMP_DIR/index_create.txt"
else
    cp "$TMP_DIR/index_all.txt" "$TMP_DIR/index_rebuild.txt"
    : > "$TMP_DIR/index_create.txt"
fi

echo "== 目标: hosts=$HOSTS space=$SPACE partitions=$PARTITION_NUM replicas=$REPLICA_FACTOR =="

# ① CREATE SPACE（裸会话：Space 尚不存在，不能使用绑定 Space 的 SessionPool）
printf 'CREATE SPACE IF NOT EXISTS `%s` (partition_num=%s, replica_factor=%s, vid_type=INT64)\n' \
    "$SPACE" "$PARTITION_NUM" "$REPLICA_FACTOR" > "$TMP_DIR/create_space.txt"

echo "== 1/5 建 Space =="
NG_FILE="$TMP_DIR/create_space.txt" jshell --class-path "$CP" -q - <<'JSEOF' 2>&1 | tee "$TMP_DIR/step1.log"
import com.vesoft.nebula.client.graph.NebulaPoolConfig;
import com.vesoft.nebula.client.graph.net.NebulaPool;
import com.vesoft.nebula.client.graph.data.HostAddress;
try {
    java.util.List<HostAddress> addrs = new java.util.ArrayList<>();
    for (String h : System.getenv("NG_HOSTS").split(",")) {
        h = h.trim();
        if (h.isEmpty()) continue;
        int i = h.lastIndexOf(':');
        addrs.add(new HostAddress(h.substring(0, i), Integer.parseInt(h.substring(i + 1))));
    }
    NebulaPool pool = new NebulaPool();
    NebulaPoolConfig pcfg = new NebulaPoolConfig();
    pcfg.setMaxConnSize(1);
    if (!pool.init(addrs, pcfg)) {
        System.out.println("[NG_FAIL] pool init: " + System.getenv("NG_HOSTS"));
        System.exit(1);
    }
    var session = pool.getSession(System.getenv("NG_USER"), System.getenv("NG_PASS"), false);
    java.util.List<String> stmts = java.nio.file.Files.readAllLines(
            java.nio.file.Paths.get(System.getenv("NG_FILE")));
    for (String nql : stmts) {
        if (nql.trim().isEmpty()) continue;
        var rs = session.execute(nql);
        if (!rs.isSucceeded()) {
            System.out.println("[NG_FAIL] " + nql + " -> " + rs.getErrorCode() + " " + rs.getErrorMessage());
            session.close(); pool.close(); System.exit(1);
        }
        System.out.println("[ok] " + nql);
    }
    session.close(); pool.close();
    System.out.println("[NG_OK]");
} catch (Throwable t) {
    System.out.println("[NG_FAIL] " + t.getClass().getSimpleName() + ": " + t.getMessage());
    System.exit(1);
}
JSEOF
check_ng_log "$TMP_DIR/step1.log" "建 Space"

echo "== 等待 ${HEARTBEAT_WAIT}s 让 Space 生效（2 个心跳周期）=="
sleep "$HEARTBEAT_WAIT"

# ②/③ 执行 DDL（SessionPool 绑定 Space，语句自动落在目标 Space）
run_statements() { # $1=语句文件 $2=步骤说明
    echo "== $2 =="
    NG_FILE="$1" jshell --class-path "$CP" -q - <<'JSEOF' 2>&1 | tee "$TMP_DIR/step_ddl.log"
import com.vesoft.nebula.client.graph.SessionPool;
import com.vesoft.nebula.client.graph.SessionPoolConfig;
import com.vesoft.nebula.client.graph.data.HostAddress;
try {
    java.util.List<HostAddress> addrs = new java.util.ArrayList<>();
    for (String h : System.getenv("NG_HOSTS").split(",")) {
        h = h.trim();
        if (h.isEmpty()) continue;
        int i = h.lastIndexOf(':');
        addrs.add(new HostAddress(h.substring(0, i), Integer.parseInt(h.substring(i + 1))));
    }
    SessionPoolConfig cfg = new SessionPoolConfig(addrs, System.getenv("NG_SPACE"),
            System.getenv("NG_USER"), System.getenv("NG_PASS"));
    cfg.setMinSessionSize(1).setMaxSessionSize(5).setTimeout(10000).setReconnect(true);
    SessionPool sp = new SessionPool(cfg);
    java.util.List<String> stmts = java.nio.file.Files.readAllLines(
            java.nio.file.Paths.get(System.getenv("NG_FILE")));
    int n = 0;
    for (String s : stmts) {
        s = s.trim();
        if (s.isEmpty()) continue;
        var rs = sp.execute(s);
        if (!rs.isSucceeded()) {
            System.out.println("[NG_FAIL] " + s + " -> " + rs.getErrorCode() + " " + rs.getErrorMessage());
            sp.close(); System.exit(1);
        }
        n++;
        System.out.println("[ok] " + (s.length() > 70 ? s.substring(0, 70) + "...(" + s.length() + "字符)" : s));
    }
    System.out.println("共执行 " + n + " 条语句");
    sp.close();
    System.out.println("[NG_OK]");
} catch (Throwable t) {
    System.out.println("[NG_FAIL] " + t.getClass().getSimpleName() + ": " + t.getMessage());
    System.exit(1);
}
JSEOF
    check_ng_log "$TMP_DIR/step_ddl.log" "$2"
}
run_statements "$TMP_DIR/tag_edge.txt" "2/5 建 Tag 与 Edge（02_tag_edge.ngql）"
run_statements "$TMP_DIR/index_create.txt" "3/5 建索引（03_index.ngql）"

echo "== 等待 ${REBUILD_WAIT_S}s 让索引定义同步到 storage（再触发 REBUILD）=="
sleep "$REBUILD_WAIT_S"
run_statements "$TMP_DIR/index_rebuild.txt" "4/5 触发索引 REBUILD"

# ⑤ 轮询索引状态至 FINISHED，随后打印摘要
# 判定约定：[NG_OK]=全部 FINISHED；[NG_TIMEOUT]=等待超时（不失败，人工核对）；[NG_FAIL]=FAILED 或连接问题
echo "== 5/5 轮询索引状态 =="
set +e
jshell --class-path "$CP" -q - <<'JSEOF' 2>&1 | tee "$TMP_DIR/step_poll.log"
import com.vesoft.nebula.client.graph.SessionPool;
import com.vesoft.nebula.client.graph.SessionPoolConfig;
import com.vesoft.nebula.client.graph.data.HostAddress;
import com.vesoft.nebula.client.graph.data.ResultSet;
import com.vesoft.nebula.client.graph.data.ValueWrapper;
String cell(ValueWrapper v) {
    if (v == null) return "NULL";
    try {
        if (v.isNull()) return "NULL";
        if (v.isString()) return v.asString();
        if (v.isLong()) return String.valueOf(v.asLong());
        if (v.isBoolean()) return String.valueOf(v.asBoolean());
        return String.valueOf(v);
    } catch (Exception e) {
        return String.valueOf(v);
    }
}
void printRows(ResultSet rs) {
    if (rs == null || !rs.isSucceeded()) {
        System.out.println("  (查询失败: " + (rs == null ? "null" : rs.getErrorMessage()) + ")");
        return;
    }
    if (rs.rowsSize() == 0) {
        System.out.println("  (空)");
        return;
    }
    java.util.List<String> keys = rs.keys();
    for (int i = 0; i < rs.rowsSize(); i++) {
        StringBuilder sb = new StringBuilder("  ");
        for (int k = 0; k < keys.size(); k++) {
            if (k > 0) sb.append(" | ");
            sb.append(keys.get(k)).append("=").append(cell(rs.rowValues(i).get(keys.get(k))));
        }
        System.out.println(sb);
    }
}
try {
    java.util.List<HostAddress> addrs = new java.util.ArrayList<>();
    for (String h : System.getenv("NG_HOSTS").split(",")) {
        h = h.trim();
        if (h.isEmpty()) continue;
        int i = h.lastIndexOf(':');
        addrs.add(new HostAddress(h.substring(0, i), Integer.parseInt(h.substring(i + 1))));
    }
    SessionPoolConfig cfg = new SessionPoolConfig(addrs, System.getenv("NG_SPACE"),
            System.getenv("NG_USER"), System.getenv("NG_PASS"));
    cfg.setMinSessionSize(1).setMaxSessionSize(2).setTimeout(10000).setReconnect(true);
    SessionPool sp = new SessionPool(cfg);
    long deadline = System.currentTimeMillis() + Long.parseLong(System.getenv("NG_INDEX_WAIT_MS"));
    boolean allFinished = false;
    while (true) {
        ResultSet ti = sp.execute("SHOW TAG INDEX STATUS");
        ResultSet ei = sp.execute("SHOW EDGE INDEX STATUS");
        if (!ti.isSucceeded() || !ei.isSucceeded()) {
            System.out.println("[NG_FAIL] 索引状态查询失败: " + ti.getErrorMessage() + " / " + ei.getErrorMessage());
            sp.close(); System.exit(1);
        }
        boolean pending = false;
        boolean failed = false;
        for (ResultSet r : new ResultSet[]{ti, ei}) {
            for (int i = 0; i < r.rowsSize(); i++) {
                String name = cell(r.rowValues(i).get("Name"));
                String state = cell(r.rowValues(i).get("Index Status")).toUpperCase();
                System.out.println("[索引] " + name + " = " + state);
                if (state.contains("FAILED")) failed = true;
                if (state.contains("QUEUE") || state.contains("RUNNING")) pending = true;
            }
        }
        if (failed) { System.out.println("[NG_FAIL] index rebuild failed"); sp.close(); System.exit(1); }
        if (!pending) { allFinished = true; break; }
        if (System.currentTimeMillis() >= deadline) break;
        Thread.sleep(2000);
    }
    System.out.println("== 摘要 ==");
    System.out.println("-- SPACES --");
    printRows(sp.execute("SHOW SPACES"));
    System.out.println("-- TAGS --");
    printRows(sp.execute("SHOW TAGS"));
    System.out.println("-- EDGES --");
    printRows(sp.execute("SHOW EDGES"));
    sp.close();
    if (!allFinished) {
        System.out.println("[NG_TIMEOUT] 索引在 " + System.getenv("NG_INDEX_WAIT_MS")
                + "ms 内未全部 FINISHED，可稍后手动执行 SHOW TAG INDEX STATUS 核对");
        System.exit(2);
    }
    System.out.println("[NG_OK]");
} catch (Throwable t) {
    System.out.println("[NG_FAIL] " + t.getClass().getSimpleName() + ": " + t.getMessage());
    System.exit(1);
}
JSEOF
set -e
if grep -q '^\[NG_FAIL\]' "$TMP_DIR/step_poll.log"; then
    echo "[错误] 初始化失败，详见上方执行器输出"
    exit 1
elif grep -q '^\[NG_OK\]' "$TMP_DIR/step_poll.log"; then
    echo "== 初始化完成：Space / Tag / Edge / 索引 全部就绪 =="
else
    echo "== 初始化基本完成，仅索引状态未确认，应用启动自检不依赖索引 =="
fi
