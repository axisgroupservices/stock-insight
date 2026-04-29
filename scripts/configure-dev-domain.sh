#!/usr/bin/env bash
set -euo pipefail

DOMAIN_NAME="${1:-${SERVICE_DOMAIN_NAME:-dev.okapi.market}}"
APP_NAME="${COPILOT_APPLICATION_NAME:-trade-bot}"
ENV_NAME="${COPILOT_ENVIRONMENT_NAME:-dev}"
SERVICE_NAME="${COPILOT_SERVICE_NAME:-sector-api}"
REGION="${AWS_REGION:-us-east-1}"
ROOT_DOMAIN="${DOMAIN_NAME#*.}"

cd "$(dirname "$0")/.."

set +x
eval "$(aws configure export-credentials --format env)"
export AWS_REGION="$REGION"
export AWS_DEFAULT_REGION="$REGION"

SERVICE_JSON="$(copilot svc show --app "$APP_NAME" --name "$SERVICE_NAME" --json)"
SERVICE_URL="$(
  python3 - <<'PY' "$SERVICE_JSON" "$ENV_NAME"
import json
import sys
payload = json.loads(sys.argv[1])
env = sys.argv[2]
for route in payload.get("routes", []):
    if route.get("environment") == env:
        print(route.get("url", ""))
        break
PY
)"

if [ -z "$SERVICE_URL" ]; then
  echo "Could not find Copilot service URL for $SERVICE_NAME/$ENV_NAME." >&2
  exit 1
fi

ALB_DNS="${SERVICE_URL#http://}"
ALB_DNS="${ALB_DNS#https://}"
ALB_DNS="${ALB_DNS%%/*}"

HOSTED_ZONE_ID="$(
  aws route53 list-hosted-zones-by-name \
    --dns-name "$ROOT_DOMAIN" \
    --query "HostedZones[?Name=='$ROOT_DOMAIN.' && Config.PrivateZone==\`false\`].Id | [0]" \
    --output text
)"

if [ -z "$HOSTED_ZONE_ID" ] || [ "$HOSTED_ZONE_ID" = "None" ]; then
  echo "No public Route 53 hosted zone found for $ROOT_DOMAIN." >&2
  exit 1
fi

ALB_ZONE_ID="$(
  aws elbv2 describe-load-balancers \
    --region "$REGION" \
    --query "LoadBalancers[?DNSName=='$ALB_DNS'].CanonicalHostedZoneId | [0]" \
    --output text
)"

if [ -z "$ALB_ZONE_ID" ] || [ "$ALB_ZONE_ID" = "None" ]; then
  echo "Could not find ALB canonical hosted zone ID for $ALB_DNS." >&2
  exit 1
fi

CHANGE_FILE="$(mktemp)"
cat > "$CHANGE_FILE" <<JSON
{
  "Comment": "Point $DOMAIN_NAME to Copilot service $APP_NAME/$ENV_NAME/$SERVICE_NAME",
  "Changes": [
    {
      "Action": "UPSERT",
      "ResourceRecordSet": {
        "Name": "$DOMAIN_NAME",
        "Type": "A",
        "AliasTarget": {
          "HostedZoneId": "$ALB_ZONE_ID",
          "DNSName": "dualstack.$ALB_DNS",
          "EvaluateTargetHealth": true
        }
      }
    },
    {
      "Action": "UPSERT",
      "ResourceRecordSet": {
        "Name": "$DOMAIN_NAME",
        "Type": "AAAA",
        "AliasTarget": {
          "HostedZoneId": "$ALB_ZONE_ID",
          "DNSName": "dualstack.$ALB_DNS",
          "EvaluateTargetHealth": true
        }
      }
    }
  ]
}
JSON

aws route53 change-resource-record-sets \
  --hosted-zone-id "$HOSTED_ZONE_ID" \
  --change-batch "file://$CHANGE_FILE" >/dev/null

rm -f "$CHANGE_FILE"

echo "Configured http://$DOMAIN_NAME -> http://dualstack.$ALB_DNS"
