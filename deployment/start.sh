#!/bin/sh
# Copyright © 2025-present Jiangsu Qiantong Technology Co., Ltd.
#
# This file is part of qKnow Intelligent Agent Building Platform (Open Source Edition).
# qKnow is licensed under Apache License 2.0 with additional qKnow terms.
# See the LICENSE file in the project root for full license information.

# filename: deployment/start.sh
# 后台启动 qKnow 后端服务（qknow-server），并等待端口就绪
#
# 默认值均可用环境变量覆盖，例：
#   PROFILE=prod JVM_XMX=4g SERVER_PORT=9000 sh deployment/start.sh

# ----- 可覆盖配置 -----
HERE="$(cd "$(dirname "$0")" && pwd)"
QKNOW_HOME="${QKNOW_HOME:-$(cd "$HERE/.." && pwd)}"
APP_NAME="${APP_NAME:-qknow-server}"
PROFILE="${PROFILE:-dev}"
# 默认端口取自 qknow-server/src/main/resources/application.yml 的 server.port
SERVER_PORT="${SERVER_PORT:-8099}"
JAR_PATH="${JAR_PATH:-$QKNOW_HOME/qknow-server/target/$APP_NAME.jar}"
JVM_XMS="${JVM_XMS:-512m}"
JVM_XMX="${JVM_XMX:-2g}"
JVM_OPTS="${JVM_OPTS:-}"
JAVA_BIN="${JAVA_BIN:-java}"
# 启动后等待端口就绪的最长秒数
START_TIMEOUT="${START_TIMEOUT:-180}"
# 端口被占用时的复查等待秒数（应对上一次停止的套接字释放延迟）
PORT_GRACE="${PORT_GRACE:-5}"

# pid 与启动日志同目录（已在 .gitignore 中忽略）
LOG_DIR="${LOG_DIR:-$HERE/logs}"
PID_FILE="$LOG_DIR/$APP_NAME.pid"
STDOUT_LOG="$LOG_DIR/stdout.log"

# ----- 前端（vite）配置：START_UI=0 跳过前端启动 -----
UI_DIR="${UI_DIR:-$QKNOW_HOME/qknow-ui}"
UI_PORT="${UI_PORT:-80}"
START_UI="${START_UI:-1}"
# 前端启动后等待端口就绪的最长秒数
UI_START_TIMEOUT="${UI_START_TIMEOUT:-60}"
UI_PID_FILE="$LOG_DIR/qknow-ui.pid"
UI_STDOUT_LOG="$LOG_DIR/ui-stdout.log"

# ----- 加载 .env（mysql / redis / neo4j 连接配置）-----
# 项目根 .env 与 spring.config.import 的 file:.env 使用同一份文件；这里额外导出为
# 进程环境变量，使 yml 中的 ${...} 占位符在任意工作目录下都能取到值
ENV_FILE="${ENV_FILE:-$QKNOW_HOME/.env}"
env_loaded=""
if [ -f "$ENV_FILE" ]; then
    while IFS= read -r line || [ -n "$line" ]; do
        case "$line" in
            ''|'#'*) continue ;;
        esac
        case "$line" in
            *=*) ;;
            *) continue ;;
        esac
        export "${line%%=*}"="${line#*=}"
        env_loaded="yes"
    done < "$ENV_FILE"
fi

[ $# -gt 0 ] && {
    echo "用法: sh deployment/start.sh"
    echo "可用环境变量: PROFILE SERVER_PORT JAR_PATH JVM_XMS JVM_XMX JVM_OPTS JAVA_BIN START_TIMEOUT PORT_GRACE LOG_DIR ENV_FILE START_UI UI_PORT UI_START_TIMEOUT"
    exit 1
}

# 定位运行中的服务进程：优先 pid 文件，回退按命令行匹配
find_app_pid() {
    if [ -f "$PID_FILE" ]; then
        _pid="$(cat "$PID_FILE" 2>/dev/null)"
        if [ -n "$_pid" ] && kill -0 "$_pid" 2>/dev/null; then
            if ps -p "$_pid" -o command= 2>/dev/null | grep -q "$APP_NAME"; then
                echo "$_pid"
                return 0
            fi
        fi
    fi
    # 回退匹配：仅认「可执行文件名为 java* 且命令行含本 jar」的进程，避免误抓 shell 子进程
    ps -eo pid=,command= 2>/dev/null | awk -v app="$APP_NAME.jar" '
        {
            line = $0
            sub("^[ \t]*[0-9]+[ \t]+", "", line)
            split(line, field, " ")
            split(field[1], seg, "/")
            exe = seg[length(seg)]
            if (exe ~ /^java/ && index(line, app) > 0) { print $1; exit }
        }'
}

# 定位运行中的前端进程（仅按命令行匹配，供 start/stop 共用）
find_ui_process() {
    ps -eo pid=,command= 2>/dev/null | awk -v dir="qknow-ui" '
        {
            line = $0
            sub("^[ \t]*[0-9]+[ \t]+", "", line)
            split(line, field, " ")
            exe = field[1]
            split(exe, seg, "/")
            exe = seg[length(seg)]
            if (exe ~ /^node/ && index(line, dir) > 0 && index(line, "vite") > 0) { print $1; exit }
        }'
}

# 定位运行中的前端进程：优先 pid 文件，回退按命令行匹配
find_ui_pid() {
    if [ -f "$UI_PID_FILE" ]; then
        _pid="$(cat "$UI_PID_FILE" 2>/dev/null)"
        if [ -n "$_pid" ] && kill -0 "$_pid" 2>/dev/null; then
            echo "$_pid"
            return 0
        fi
    fi
    find_ui_process
}

# 启动前端 vite（依赖缺失/已在运行时仅提示，不阻断后端结果）
start_ui() {
    if [ "$START_UI" -ne 1 ]; then
        echo "[qKnow] START_UI=0，跳过前端启动"
        return 0
    fi
    if ! command -v node >/dev/null 2>&1 || ! command -v npm >/dev/null 2>&1; then
        echo "[qKnow] 提示: 未找到 node/npm，跳过前端启动（安装 Node 18+ 后可手动 make ui-dev）"
        return 0
    fi
    if [ ! -d "$UI_DIR/node_modules" ]; then
        echo "[qKnow] 提示: 前端依赖未安装，跳过前端启动（请先执行 make ui-install）"
        return 0
    fi
    ui_pid="$(find_ui_pid)"
    if [ -n "$ui_pid" ]; then
        echo "[qKnow] 前端已在运行 (pid=${ui_pid})，访问地址 http://localhost:${UI_PORT}"
        return 0
    fi
    echo "[qKnow] 正在启动前端 (vite) ..."
    ( cd "$UI_DIR" && nohup npm run dev >>"$UI_STDOUT_LOG" 2>&1 & echo $! >"$UI_PID_FILE" )
    i=1
    while [ "$i" -le "$UI_START_TIMEOUT" ]; do
        if ! kill -0 "$(cat "$UI_PID_FILE" 2>/dev/null)" 2>/dev/null; then
            echo "[qKnow] 提示: 前端启动进程已退出（后端不受影响），详情见 $UI_STDOUT_LOG"
            rm -f "$UI_PID_FILE"
            return 1
        fi
        if nc -z 127.0.0.1 "$UI_PORT" 2>/dev/null; then
            echo "[qKnow] 前端启动成功: http://localhost:${UI_PORT}（日志: $UI_STDOUT_LOG）"
            return 0
        fi
        sleep 1
        i=$((i + 1))
    done
    echo "[qKnow] 提示: ${UI_START_TIMEOUT}s 内前端端口 ${UI_PORT} 未就绪（进程仍在运行），详情见 $UI_STDOUT_LOG"
    return 1
}

echo "[qKnow] 启动准备"
echo "  工作目录 : $QKNOW_HOME"
echo "  Profile  : $PROFILE"
echo "  端口     : $SERVER_PORT"
echo "  Jar      : $JAR_PATH"
if [ -n "$env_loaded" ]; then
    echo "  Env      : $ENV_FILE（已加载 MYSQL_URL / SPRING_DATA_REDIS_HOST / NEO4J_URI 等）"
else
    echo "  Env      : 未找到 $ENV_FILE，mysql/redis/neo4j 连接值将为空导致启动失败"
    echo "             请先执行: cp .env.example .env 并填入真实连接信息"
fi

# ----- 前置检查 -----
command -v "$JAVA_BIN" >/dev/null 2>&1 || {
    echo "[qKnow] 错误: 未找到 java，请安装 JDK 17 或指定 JAVA_BIN=/path/to/java"
    exit 1
}

[ -f "$JAR_PATH" ] || {
    echo "[qKnow] 错误: 未找到可执行 jar: $JAR_PATH"
    echo "[qKnow] 请先构建: make pkg （等价于 mvn -Dmaven.test.skip=true clean package）"
    exit 1
}

# 已在运行则拒绝重复启动：indexDir/ 下存在 write.lock，双实例会导致启动失败
running_pid="$(find_app_pid)"
if [ -n "$running_pid" ]; then
    echo "[qKnow] 错误: 服务已在运行 (pid=${running_pid})，请先执行 sh deployment/stop.sh"
    exit 1
fi

# 端口被其他进程占用时提前失败，避免拿到误导性的启动结果
if command -v lsof >/dev/null 2>&1; then
    n=0
    occupy=""
    while [ "$n" -le "$PORT_GRACE" ]; do
        occupy="$(lsof -nP -iTCP:"$SERVER_PORT" -sTCP:LISTEN -t 2>/dev/null | head -1)"
        [ -z "$occupy" ] && break
        [ "$n" -eq "$PORT_GRACE" ] && break
        sleep 1
        n=$((n + 1))
    done
    if [ -n "$occupy" ]; then
        echo "[qKnow] 错误: 端口 ${SERVER_PORT} 已被进程 ${occupy} ($(ps -p "$occupy" -o command= 2>/dev/null | cut -c1-80)) 占用"
        echo "[qKnow] 可改用其他端口: SERVER_PORT=9000 sh deployment/start.sh"
        exit 1
    fi
fi

# ----- 启动 -----
mkdir -p "$LOG_DIR"
# stdout 日志超 50MB 时归档，避免无限增长
if [ -f "$STDOUT_LOG" ] && [ "$(wc -c < "$STDOUT_LOG" 2>/dev/null || echo 0)" -gt 52428800 ]; then
    mv -f "$STDOUT_LOG" "$STDOUT_LOG.$(date '+%Y%m%d%H%M%S')"
fi

# 必须切到项目根：upload/（${user.dir}/upload/）与 logback 的 logs/ 均为相对工作目录路径
cd "$QKNOW_HOME" || exit 1

echo "[qKnow] 正在启动 ..."
nohup "$JAVA_BIN" \
    -Xms"$JVM_XMS" -Xmx"$JVM_XMX" -server \
    -Djava.security.egd=file:/dev/./urandom \
    -Dspring.profiles.active="$PROFILE" \
    $JVM_OPTS \
    -jar "$JAR_PATH" \
    --server.port="$SERVER_PORT" >>"$STDOUT_LOG" 2>&1 &

pid=$!
echo "$pid" >"$PID_FILE"

# ----- 等待端口就绪 -----
i=1
while [ "$i" -le "$START_TIMEOUT" ]; do
    if ! kill -0 "$pid" 2>/dev/null; then
        echo "[qKnow] 启动失败: 进程已退出，最后 40 行日志如下"
        echo "----------------------------------------"
        tail -40 "$STDOUT_LOG" 2>/dev/null
        echo "----------------------------------------"
        rm -f "$PID_FILE"
        exit 1
    fi

    if nc -z 127.0.0.1 "$SERVER_PORT" 2>/dev/null; then
        echo "[qKnow] 启动成功"
        echo "  pid    : $pid"
        echo "  地址   : http://127.0.0.1:$SERVER_PORT"
        echo "  启动日志: $STDOUT_LOG"
        echo "  业务日志: $QKNOW_HOME/logs/ （info.log / warn.log / error.log）"
        start_ui
        exit 0
    fi

    sleep 1
    i=$((i + 1))
    [ $((i % 15)) -eq 0 ] && echo "[qKnow] 等待端口 ${SERVER_PORT} 就绪 ... ${i}s"
done

echo "[qKnow] 启动超时: ${START_TIMEOUT}s 内端口 ${SERVER_PORT} 未就绪，进程仍在运行 (pid=${pid})"
echo "[qKnow] 请查看启动日志确认: tail -f $STDOUT_LOG"
echo "[qKnow] 确认异常后可停止: sh deployment/stop.sh"
exit 1
