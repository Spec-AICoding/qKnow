#!/usr/bin/env bash
# ------------------------------------------------------------------
# Nebula Space 清空脚本（危险操作）
#
# 默认行为：清空指定 Space 内全部 Tag 索引、Edge 索引、Tag、Edge（连同数据），
#           保留 Space 本身，可继续用 init-nebula-schema.sh 重建
# --drop-space：额外把整个 Space 删除（DROP SPACE）
# 防护：Space 名必须显式作为第一个参数传入；删除前打印现有对象清单并要求
#       交互输入 yes 确认（--yes 仅供自动化场景跳过确认）
# 连接参数：项目根 .env 的 NEBULA_HOSTS / NEBULA_USER / NEBULA_PASSWORD
# 用法：
#   sh deployment/init/wipe-nebula-space.sh <space名> [--drop-space] [--yes]
# ------------------------------------------------------------------
set -eu

HERE="$(cd "$(dirname "$0")" && pwd)"
QKNOW_HOME="$(cd "$HERE/../.." && pwd)"
ENV_FILE="${ENV_FILE:-$QKNOW_HOME/.env}"

if [ $# -lt 1 ]; then
    echo "用法: $0 <space名> [--drop-space] [--yes]"
    exit 1
fi

SPACE="$1"; shift
DROP_SPACE=0
YES=0
while [ $# -gt 0 ]; do
    case "$1" in
        --drop-space) DROP_SPACE=1; shift ;;
        --yes) YES=1; shift ;;
        *) echo "[错误] 未知参数: $1"; exit 1 ;;
    esac
done
case "$SPACE" in
    --*) echo "[错误] 第一个参数应为 Space 名（不是选项）"; exit 1 ;;
esac
if [ -z "$SPACE" ]; then
    echo "[错误] Space 名不能为空"
    exit 1
fi

# ----- 加载 .env（与 deployment/start.sh 同款逐行导出） -----
if [ -f "$ENV_FILE" ]; then
    while IFS= read -r line || [ -n "$line" ]; do
        case "$line" in ''|'#'*) continue ;; esac
        case "$line" in *=*) export "${line%%=*}"="${line#*=}" ;; *) continue ;; esac
    done < "$ENV_FILE"
fi

HOSTS="${NEBULA_HOSTS:-}"
NUSER="${NEBULA_USER:-}"
NPASS="${NEBULA_PASSWORD:-}"
MISSING=""
[ -z "$HOSTS" ] && MISSING="$MISSING NEBULA_HOSTS"
[ -z "$NUSER" ] && MISSING="$MISSING NEBULA_USER"
[ -z "$NPASS" ] && MISSING="$MISSING NEBULA_PASSWORD"
if [ -n "$MISSING" ]; then
    echo "[错误] 缺少环境变量:$MISSING（检查 $ENV_FILE）"
    exit 1
fi

# ----- 定位 jshell 依赖 jar（与 init-nebula-schema.sh 同逻辑） -----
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

export NG_HOSTS="$HOSTS" NG_USER="$NUSER" NG_PASS="$NPASS" NG_SPACE="$SPACE"
WIPE_LOG="$(mktemp /tmp/qknow-nebula-wipe.XXXXXX)"
trap 'rm -f "$WIPE_LOG"' EXIT

# 预览与执行共用一个 jshell 程序，NG_MODE 控制行为：
#   DRY  —— 只打印 Space 内现有对象清单，不执行任何删除
#   APPLY —— 先删索引再删 Tag/Edge（DROP TAG 自带其数据）；NG_DROP_SPACE=1 时最后 DROP SPACE
run_wipe() { # $1=DRY|APPLY  $2=0|1
    NG_MODE="$1" NG_DROP_SPACE="$2" jshell --class-path "$CP" -q - <<'JSEOF' 2>&1 | tee "$WIPE_LOG"
import com.vesoft.nebula.client.graph.SessionPool;
import com.vesoft.nebula.client.graph.SessionPoolConfig;
import com.vesoft.nebula.client.graph.net.NebulaPool;
import com.vesoft.nebula.client.graph.NebulaPoolConfig;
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
java.util.List<String> names(ResultSet rs) {
    java.util.List<String> out = new java.util.ArrayList<>();
    if (rs != null && rs.isSucceeded()) {
        // SHOW TAGS/EDGES 返回 Name 列，SHOW TAG/EDGE INDEXES 返回 Index Name 列
        String col = rs.getColumnNames().contains("Name") ? "Name" : "Index Name";
        for (int i = 0; i < rs.rowsSize(); i++) {
            out.add(cell(rs.rowValues(i).get(col)));
        }
    }
    return out;
}
java.util.List<HostAddress> parseAddrs() {
    java.util.List<HostAddress> out = new java.util.ArrayList<>();
    for (String h : System.getenv("NG_HOSTS").split(",")) {
        h = h.trim();
        if (h.isEmpty()) continue;
        int i = h.lastIndexOf(':');
        out.add(new HostAddress(h.substring(0, i), Integer.parseInt(h.substring(i + 1))));
    }
    return out;
}
try {
    SessionPoolConfig cfg = new SessionPoolConfig(parseAddrs(), System.getenv("NG_SPACE"),
            System.getenv("NG_USER"), System.getenv("NG_PASS"));
    cfg.setMinSessionSize(1).setMaxSessionSize(2).setTimeout(10000).setReconnect(true);
    SessionPool sp = new SessionPool(cfg);
    java.util.List<String> tagIdx = names(sp.execute("SHOW TAG INDEXES"));
    java.util.List<String> edgeIdx = names(sp.execute("SHOW EDGE INDEXES"));
    java.util.List<String> tags = names(sp.execute("SHOW TAGS"));
    java.util.List<String> edges = names(sp.execute("SHOW EDGES"));
    System.out.println("Space [" + System.getenv("NG_SPACE") + "] 现有对象:");
    System.out.println("  Tag 索引 : " + tagIdx);
    System.out.println("  Edge 索引: " + edgeIdx);
    System.out.println("  Tags     : " + tags);
    System.out.println("  Edges    : " + edges);
    if ("DRY".equals(System.getenv("NG_MODE"))) {
        System.out.println("[预览模式] 未执行任何删除");
        sp.close();
        System.out.println("[NG_OK]");
        System.exit(0);
    }
    int n = 0;
    for (String name : tagIdx) {
        var rs = sp.execute("DROP TAG INDEX IF EXISTS `" + name + "`");
        if (!rs.isSucceeded()) {
            System.out.println("[NG_FAIL] DROP TAG INDEX " + name + " -> " + rs.getErrorMessage());
            sp.close(); System.exit(1);
        }
        n++;
    }
    for (String name : edgeIdx) {
        var rs = sp.execute("DROP EDGE INDEX IF EXISTS `" + name + "`");
        if (!rs.isSucceeded()) {
            System.out.println("[NG_FAIL] DROP EDGE INDEX " + name + " -> " + rs.getErrorMessage());
            sp.close(); System.exit(1);
        }
        n++;
    }
    for (String name : tags) {
        var rs = sp.execute("DROP TAG IF EXISTS `" + name + "`");
        if (!rs.isSucceeded()) {
            System.out.println("[NG_FAIL] DROP TAG " + name + " -> " + rs.getErrorMessage());
            sp.close(); System.exit(1);
        }
        n++;
    }
    for (String name : edges) {
        var rs = sp.execute("DROP EDGE IF EXISTS `" + name + "`");
        if (!rs.isSucceeded()) {
            System.out.println("[NG_FAIL] DROP EDGE " + name + " -> " + rs.getErrorMessage());
            sp.close(); System.exit(1);
        }
        n++;
    }
    System.out.println("[ok] 已删除 " + n + " 个对象（索引/Tag/Edge 连同数据）");
    sp.close();
    if ("1".equals(System.getenv("NG_DROP_SPACE"))) {
        NebulaPool pool = new NebulaPool();
        NebulaPoolConfig pcfg = new NebulaPoolConfig();
        pcfg.setMaxConnSize(1);
        if (!pool.init(parseAddrs(), pcfg)) {
            System.out.println("[错误] 裸会话连接池初始化失败");
            System.exit(1);
        }
        var session = pool.getSession(System.getenv("NG_USER"), System.getenv("NG_PASS"), false);
        String nql = "DROP SPACE IF EXISTS `" + System.getenv("NG_SPACE") + "`";
        var rs = session.execute(nql);
        if (!rs.isSucceeded()) {
            System.out.println("[NG_FAIL] " + nql + " -> " + rs.getErrorMessage());
            session.close(); pool.close(); System.exit(1);
        }
        System.out.println("[ok] " + nql);
        session.close(); pool.close();
    }
    System.out.println("[NG_OK]");
} catch (Throwable t) {
    System.out.println("[NG_FAIL] " + t.getClass().getSimpleName() + ": " + t.getMessage());
    System.exit(1);
}
JSEOF
}

echo "== 目标: hosts=$HOSTS space=$SPACE dropSpace=$DROP_SPACE =="

# ① 预览：打印将要删除的对象清单（Space 不存在时此处直接报错终止）
run_wipe DRY 0
if grep -q '^\[NG_FAIL\]' "$WIPE_LOG" || ! grep -q '^\[NG_OK\]' "$WIPE_LOG"; then
    echo "[错误] 预览阶段失败，详见上方输出"
    exit 1
fi

# ② 交互确认（--yes 跳过）
if [ "$YES" -ne 1 ]; then
    if [ "$DROP_SPACE" -eq 1 ]; then
        printf "确认删除 Space [%s] 本身及其全部内容？输入 yes 执行: " "$SPACE"
    else
        printf "确认清空 Space [%s] 内全部索引/Tag/Edge（保留 Space）？输入 yes 执行: " "$SPACE"
    fi
    read -r CONFIRM
    [ "$CONFIRM" = "yes" ] || { echo "已取消，未做任何修改"; exit 1; }
fi

# ③ 执行清空
run_wipe APPLY "$DROP_SPACE"
if grep -q '^\[NG_FAIL\]' "$WIPE_LOG" || ! grep -q '^\[NG_OK\]' "$WIPE_LOG"; then
    echo "[错误] 清空失败，详见上方输出"
    exit 1
fi
echo "== 完成 =="
