#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
ref=a636575b09de1fc55d9b8cd98cac88f5f2f16b42
for app in node pnpm git python3 ffmpeg ffprobe; do command -v "$app" >/dev/null; done
[[ ! -e cobalt ]] || { echo 'Use a clean build directory; cobalt already exists.'; exit 1; }
git clone --no-checkout https://github.com/imputnet/cobalt.git cobalt
git -C cobalt checkout --detach "$ref"
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements.txt
if [[ -z "${CHROMIUM_PATH:-}" ]]; then .venv/bin/python -m playwright install chromium --only-shell; fi
.venv/bin/python prepare_cobalt.py cobalt
cd cobalt
pnpm install --filter @imput/cobalt-api... --filter @imput/cobalt-web... --frozen-lockfile --ignore-scripts
cd web
export WEB_DEFAULT_API=http://127.0.0.1:9000 WEB_HOST=127.0.0.1
node_modules/.bin/svelte-kit sync
node_modules/.bin/vite build
