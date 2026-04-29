#!/usr/bin/env bash
set -euo pipefail

APP_NAME="${COPILOT_APPLICATION_NAME:-trade-bot}"
ENV_NAME="${COPILOT_ENVIRONMENT_NAME:-dev}"
SERVICE_NAME="${COPILOT_SERVICE_NAME:-sector-api}"
REGION="${AWS_REGION:-us-east-1}"
DOMAIN_NAME="${SERVICE_DOMAIN_NAME:-dev.okapi.market}"

cd "$(dirname "$0")/.."

if ! command -v aws >/dev/null 2>&1; then
  echo "aws CLI is required." >&2
  exit 1
fi

if ! command -v copilot >/dev/null 2>&1; then
  echo "AWS Copilot CLI is required." >&2
  exit 1
fi

if ! command -v docker >/dev/null 2>&1; then
  echo "Docker is required." >&2
  exit 1
fi

# Copilot v1.34 does not always understand AWS CLI login_session directly.
# Export temporary AWS credentials for this process only; do not print them.
set +x
eval "$(aws configure export-credentials --format env)"
export AWS_REGION="$REGION"
export AWS_DEFAULT_REGION="$REGION"

mkdir -p copilot/environments

if [ ! -f "copilot/.workspace" ]; then
  copilot app init "$APP_NAME"
fi

if ! copilot env show --app "$APP_NAME" --name "$ENV_NAME" >/dev/null 2>&1; then
  copilot env init --app "$APP_NAME" --name "$ENV_NAME" --region "$REGION" --default-config
else
  mkdir -p "copilot/environments/$ENV_NAME"
  copilot env show --app "$APP_NAME" --name "$ENV_NAME" --manifest > "copilot/environments/$ENV_NAME/manifest.yml"
fi

if [ ! -f "copilot/$SERVICE_NAME/manifest.yml" ]; then
  copilot svc init \
    --app "$APP_NAME" \
    --name "$SERVICE_NAME" \
    --svc-type "Load Balanced Web Service" \
    --dockerfile ./Dockerfile \
    --port 8080
fi

if [ ! -f "copilot/$SERVICE_NAME/addons/snapshots.yml" ]; then
  copilot storage init \
    --name snapshots \
    --storage-type DynamoDB \
    --workload "$SERVICE_NAME" \
    --lifecycle workload \
    --partition-key pk:S \
    --sort-key sk:S \
    --no-lsi
fi

if [ -f ".env" ]; then
  GOOGLE_KEY="$(
    python3 - <<'PY'
from pathlib import Path
p = Path(".env")
if not p.exists():
    raise SystemExit
for line in p.read_text().splitlines():
    s = line.strip()
    if s.startswith("export "):
        s = s[len("export "):].strip()
    if s.startswith("GOOGLE_API_KEY="):
        print(s.split("=", 1)[1].strip().strip('"').strip("'"))
        break
PY
  )"
  if [ -n "${GOOGLE_KEY:-}" ]; then
    set +x
    copilot secret init \
      --app "$APP_NAME" \
      --name GOOGLE_API_KEY \
      --values "$ENV_NAME=$GOOGLE_KEY" \
      --overwrite >/dev/null
  fi
fi

mvn -Dmaven.repo.local=.m2 compile

copilot svc deploy \
  --app "$APP_NAME" \
  --name "$SERVICE_NAME" \
  --env "$ENV_NAME"

"$(dirname "$0")/configure-dev-domain.sh" "$DOMAIN_NAME"

echo
echo "Deployment complete."
echo "Service URL: http://$DOMAIN_NAME"
echo "Health:      http://$DOMAIN_NAME/health"
echo "Snapshot:    http://$DOMAIN_NAME/api/sector-snapshot?sectors=semiconductors&limit=2"
