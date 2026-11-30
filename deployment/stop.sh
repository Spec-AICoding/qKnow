#!/bin/sh
# Copyright © 2025-present Jiangsu Qiantong Technology Co., Ltd.
#
# This file is part of qKnow Intelligent Agent Building Platform (Open Source Edition).
# qKnow is licensed under Apache License 2.0 with additional qKnow terms.
# See the LICENSE file in the project root for full license information.

# filename: deployment/stop.sh
# 优雅停止 qKnow 后端服务：先 SIGTERM，超时未退出再 SIGKILL
#
# 默认值均可用环境变量覆盖，例：
#   STOP_TIMEOUT=60 sh deployment/stop.sh
# 注意：APP_NAME / LOG_DIR 需与 start.sh 保持一致

# ----- 可覆盖配置 -----
HERE="$(cd "$(dirname "$0")" && pwd)"
APP_NAME="${APP_NAME:-qknow-server}"
# SIGTERM 后优雅退出等待秒数，超时才强杀
STOP_TIMEOUT="${STOP_TIMEOUT:-30}"

LOG_DIR="${LOG_DIR:-$HERE/logs}"
PID_FILE="$LOG_DIR/$APP_NAME.pid"

# ----- 前端（vite）：STOP_UI=0 仅停后端 -----
STOP_UI="${STOP_UI:-1}"
# SIGTERM 后前端优雅退出等待秒数，超时才强杀
UI_STOP_TIMEOUT="${UI_STOP_TIMEOUT:-10}"
UI_PID_FILE="$LOG_DIR/qknow-ui.pid"

[ $# -gt 0 ] && {
    echo "用法: sh deployment/stop.sh"
    echo "可用环境变量: STOP_TIMEOUT LOG_DIR APP_NAME STOP_UI UI_STOP_TIMEOUT"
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

# 停止后端（退出码改为返回码，供主流程汇总）
stop_backend() {
    pid="$(find_app_pid)"
    if [ -z "$pid" ]; then
        echo "[qKnow] 服务未在运行（无 pid 文件、无匹配进程），无需停止"
        rm -f "$PID_FILE"
        return 0
    fi

    echo "[qKnow] 停止服务 pid=${pid}，发送 SIGTERM，最多等待 ${STOP_TIMEOUT}s ..."
    kill "$pid" 2>/dev/null

    i=0
    while [ "$i" -lt "$STOP_TIMEOUT" ]; do
        if ! kill -0 "$pid" 2>/dev/null; then
            rm -f "$PID_FILE"
            echo "[qKnow] 停止成功（优雅退出，耗时 ${i}s）"
            return 0
        fi
        sleep 1
        i=$((i + 1))
    done

    echo "[qKnow] ${STOP_TIMEOUT}s 内未退出，发送 SIGKILL 强制结束 pid=${pid}"
    kill -9 "$pid" 2>/dev/null

    i=0
    while [ "$i" -lt 10 ]; do
        if ! kill -0 "$pid" 2>/dev/null; then
            rm -f "$PID_FILE"
            echo "[qKnow] 停止成功（强制结束）"
            return 0
        fi
        sleep 1
        i=$((i + 1))
    done

    echo "[qKnow] 停止失败: pid=${pid} 仍存在，请手动确认进程状态"
    return 1
}

# 定位运行中的前端进程（仅按命令行匹配）
find_ui_process() {
    ps -eo pid=,command= 2>/dev/null | awk -v dir="qknow-ui" '
        {
            line = $0
            sub("^[ \\t]*[0-9]+[ \\t]+", "", line)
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

# 停止前端 vite；npm 为 vite 父进程，强杀后需兜底清扫孤儿 vite 子进程
stop_ui() {
    if [ "$STOP_UI" -ne 1 ]; then
        echo "[qKnow] STOP_UI=0，跳过前端停止"
        return 0
    fi
    ui_pid="$(find_ui_pid)"
    if [ -z "$ui_pid" ]; then
        echo "[qKnow] 前端未在运行，无需停止"
        rm -f "$UI_PID_FILE"
        return 0
    fi
    echo "[qKnow] 停止前端 pid=${ui_pid}，发送 SIGTERM，最多等待 ${UI_STOP_TIMEOUT}s ..."
    kill "$ui_pid" 2>/dev/null

    i=0
    while [ "$i" -lt "$UI_STOP_TIMEOUT" ]; do
        if ! kill -0 "$ui_pid" 2>/dev/null; then
            break
        fi
        sleep 1
        i=$((i + 1))
    done
    if kill -0 "$ui_pid" 2>/dev/null; then
        echo "[qKnow] ${UI_STOP_TIMEOUT}s 内未退出，发送 SIGKILL 强制结束 pid=${ui_pid}"
        kill -9 "$ui_pid" 2>/dev/null
    fi
    rm -f "$UI_PID_FILE"

    # 孤儿兜底：npm 父进程退出后 vite 子进程可能残留并继续占用端口
    sleep 1
    residual="$(find_ui_process)"
    if [ -n "$residual" ]; then
        echo "[qKnow] 清理残留 vite 进程 pid=${residual}"
        kill -9 "$residual" 2>/dev/null
    fi
    echo "[qKnow] 前端已停止"
    return 0
}

# ----- 主流程：后端与前端独立停止，退出码取后端结果 -----
BACKEND_RC=0
stop_backend || BACKEND_RC=$?
stop_ui
exit "$BACKEND_RC"
