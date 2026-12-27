#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${PUBLIC_ORIGIN:?HTTPS origin required}"
export ENABLE_COBALT="${ENABLE_COBALT:-0}"
pids=()
cleanup() { for p in "${pids[@]}"; do kill "$p" 2>/dev/null || true; done; }
trap cleanup EXIT
if [[ "${ENABLE_COBALT:-0}" == 1 ]]; then
    (
        unset VIDEOPARSE_API_KEY
        cd cobalt/api
        export API_URL=http://127.0.0.1:9000/ API_LISTEN_ADDRESS=127.0.0.1 API_PORT=9000
        export FFMPEG_BIN="$(command -v ffmpeg)"
        export DISABLED_SERVICES=bilibili,dailymotion,instagram,facebook,loom,newgrounds,ok,pinterest,reddit,rutube,snapchat,soundcloud,streamable,tiktok,tumblr,twitch,twitter,vimeo,vk,youtube
        exec node --no-node-snapshot src/cobalt.js
    ) &
    pids+=("$!")
    (unset VIDEOPARSE_API_KEY; exec .venv/bin/python -m http.server --bind 127.0.0.1 --directory cobalt/web/build 8777) &
    pids+=("$!")
    for ((i=0;i<30;i++)); do
        if curl -fsS --max-time 2 http://127.0.0.1:9000/ >/dev/null 2>&1; then break; fi
        sleep 1
    done
fi
.venv/bin/python resolver.py &
pids+=("$!")
wait -n
