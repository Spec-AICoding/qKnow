#!/usr/bin/env bash
# PreToolUse(Edit|Write) 护栏：阻止编辑密钥/生产配置（不含 .env，按用户要求）
input="$(cat -)"
if printf '%s' "$input" | grep -qiE '"file_path"[[:space:]]*:[[:space:]]*"[^"]*(id_rsa|id_ed25519|\.pem|\.key|secrets?/|application-prod\.yml)[^"]*"'; then
  echo "[qKnow hook] Blocked: editing a sensitive file (keys / prod config)." >&2
  exit 2
fi
exit 0
