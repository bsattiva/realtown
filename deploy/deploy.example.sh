#!/usr/bin/env bash
set -euo pipefail

TARGET="${1:-user@example.com:/var/www/real-world/}"
MODE="${2:-static}"

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd -- "${SCRIPT_DIR}/.." && pwd)"

cd "${REPO_ROOT}"
npm run build:web

if [[ "${MODE}" == "docker" ]]; then
  docker build -t real-world:latest .
  echo "Docker image built as real-world:latest."
  echo "Copy or push the image, then run deploy/docker-compose.yml on the server."
  exit 0
fi

rsync -avz --delete real/dist/ "${TARGET}"
