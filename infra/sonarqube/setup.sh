#!/usr/bin/env bash
# Configures SonarQube for the pipeline. Safe to run again.
# The admin password and the analysis token go straight to infra/jenkins/.env and are never printed.
set -euo pipefail

SONAR_URL=${SONAR_URL:-http://localhost:9999}
JENKINS_WEBHOOK=${JENKINS_WEBHOOK:-http://jenkins:8080/sonarqube-webhook/}
ENV_FILE="$(cd "$(dirname "$0")/../jenkins" && pwd)/.env"
TOKEN_NAME=jenkins
UNITS="config-server observation-service prediction-service environment-alert-service api-gateway
       ai-inference frontend simulator"

[ -f "$ENV_FILE" ] || { echo "Missing $ENV_FILE: copy .env.example first" >&2; exit 1; }

read_env() { sed -n "s/^$1=//p" "$ENV_FILE" | tr -d '\r' | tail -n 1; }

write_env() {
    local tmp
    tmp=$(mktemp)
    grep -v "^$1=" "$ENV_FILE" > "$tmp" || true
    [ -z "$(tail -c 1 "$tmp")" ] || echo >> "$tmp"
    printf '%s=%s\n' "$1" "$2" >> "$tmp"
    cat "$tmp" > "$ENV_FILE"
    rm -f "$tmp"
}

# api <password> <GET|POST> <path> [key=value ...]
# Credentials and parameters are read from stdin, so they never show up in the process list.
api() {
    local password=$1 method=$2 path=$3 param body
    shift 3
    body=$({
        printf 'user = "admin:%s"\n' "$password"
        for param in "$@"; do printf 'data-urlencode = "%s"\n' "$param"; done
        if [ "$method" = GET ]; then echo get; fi
    } | curl -sS --fail-with-body -K - -X "$method" "$SONAR_URL/api/$path") || { echo "$path: $body" >&2; return 1; }
    printf '%s' "$body"
}

valid() { api "$1" GET authentication/validate | grep -q '"valid":true'; }

echo "Waiting for SonarQube at $SONAR_URL"
for _ in $(seq 60); do
    if curl -fsS "$SONAR_URL/api/system/status" 2> /dev/null | grep -q '"status":"UP"'; then up=1; break; fi
    sleep 5
done
[ -n "${up:-}" ] || { echo "SonarQube is not up" >&2; exit 1; }

password=$(read_env SONAR_ADMIN_PASSWORD)
if [ -z "$password" ]; then
    password="Sq1-$(openssl rand -hex 16)"
    write_env SONAR_ADMIN_PASSWORD "$password"
fi
if ! valid "$password"; then
    valid admin || { echo "SONAR_ADMIN_PASSWORD does not match the SonarQube admin account" >&2; exit 1; }
    api admin POST users/change_password login=admin previousPassword=admin "password=$password"
    echo "Admin password changed"
fi

# bugs, vulnerabilities and code smells instead of the "software qualities" view
printf 'user = "admin:%s"\n' "$password" | curl -fsS -K - -X PATCH -H 'Content-Type: application/json' \
    -d '{"mode":"STANDARD_EXPERIENCE"}' "$SONAR_URL/api/v2/clean-code-policy/mode" > /dev/null

for unit in $UNITS; do
    key="ecosense-$unit"
    if ! api "$password" GET projects/search "projects=$key" | grep -q "\"key\":\"$key\""; then
        api "$password" POST projects/create "project=$key" "name=$key" mainBranch=main > /dev/null
        echo "$key: created"
    fi
    api "$password" POST qualitygates/select "projectKey=$key" "gateName=Sonar way"
    # new code = everything since the first analysis of the current version
    api "$password" POST new_code_periods/set "project=$key" type=PREVIOUS_VERSION
done

if [ -z "$(read_env SONAR_TOKEN)" ] \
    || ! api "$password" GET user_tokens/search | grep -q "\"name\":\"$TOKEN_NAME\""; then
    api "$password" POST user_tokens/revoke "name=$TOKEN_NAME"
    token=$(api "$password" POST user_tokens/generate "name=$TOKEN_NAME" type=GLOBAL_ANALYSIS_TOKEN \
        | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')
    [ -n "$token" ] || { echo "No token returned by SonarQube" >&2; exit 1; }
    write_env SONAR_TOKEN "$token"
    echo "Analysis token written to infra/jenkins/.env: recreate Jenkins to load it"
fi

# SonarQube refuses webhooks to private addresses unless their network is listed
subnet=$(docker network inspect ecosense-net --format '{{(index .IPAM.Config 0).Subnet}}')
api "$password" POST settings/set key=sonar.validateWebhooks.allowedAddresses "values=$subnet"
if ! api "$password" GET webhooks/list | grep -qF "\"url\":\"$JENKINS_WEBHOOK\""; then
    api "$password" POST webhooks/create name=jenkins "url=$JENKINS_WEBHOOK" > /dev/null
    echo "Webhook to Jenkins created"
fi
echo "SonarQube is ready"
