#!/bin/sh
# Adds demo customers with some history. Does nothing if they exist already.
# Usage: URL=http://localhost:8088 ADMIN_EMAIL=... ADMIN_PASSWORD=... sh demo/seed.sh
set -eu

PASSWORD=demo-password-123
JAR=$(mktemp)
trap 'rm -f "$JAR"' EXIT

# call METHOD PATH [curl options]: prints the body, and fails on an error response
call() {
  method=$1 path=$2
  shift 2
  token=$(awk '$6 == "XSRF-TOKEN" { print $7 }' "$JAR")
  curl --silent --show-error --fail-with-body --cookie "$JAR" --cookie-jar "$JAR" \
    --request "$method" --header "X-XSRF-TOKEN: $token" "$@" "$URL/api/v1$path"
}

# json METHOD PATH BODY [curl options]
json() {
  method=$1 path=$2 body=$3
  shift 3
  call "$method" "$path" --header 'Content-Type: application/json' --data "$body" "$@"
}

# Reads the first text field with this name
field() {
  sed -n "s/^[^}]*\"$1\":\"\([^\"]*\)\".*/\1/p"
}

# Fetches a CSRF token. Without a login this answers 401, which is expected
token() {
  call GET /auth/me >/dev/null 2>&1 || true
}

log_in() {
  : >"$JAR"
  token
  call POST /auth/login --data-urlencode "email=$1" --data-urlencode "password=$2"
  token
}

# register NAME EMAIL: fails if the email is taken
register() {
  : >"$JAR"
  token
  json POST /auth/register \
    "{\"fullName\":\"$1\",\"email\":\"$2\",\"password\":\"$PASSWORD\"}" >/dev/null 2>&1
}

# The keys are fixed, so running this again after a failure does not move money twice
deposit() {
  json POST "/accounts/$1/deposits" "{\"amount\":\"$2\",\"description\":\"$3\"}" \
    --header "Idempotency-Key: $4" >/dev/null
}

transfer() {
  json POST /transfers "{\"fromAccountId\":\"$1\",\"toAccountNumber\":\"$2\",\"amount\":\"$3\",
    \"description\":\"$4\",\"password\":\"$PASSWORD\"}" --header "Idempotency-Key: $5" >/dev/null
}

if ! register 'Asha Rao' asha@example.com; then
  echo 'The demo data is already there, or the backend refused it. Nothing was added.'
  exit 0
fi
register 'Ravi Iyer' ravi@example.com

log_in asha@example.com "$PASSWORD"
asha=$(json POST /accounts '{"type":"SAVINGS"}')
asha_id=$(echo "$asha" | field id) asha_number=$(echo "$asha" | field accountNumber)
spending=$(json POST /accounts '{"type":"CHECKING"}' | field accountNumber)
log_in ravi@example.com "$PASSWORD"
ravi=$(json POST /accounts '{"type":"SAVINGS"}')
ravi_id=$(echo "$ravi" | field id) ravi_number=$(echo "$ravi" | field accountNumber)

log_in "$ADMIN_EMAIL" "$ADMIN_PASSWORD"
deposit "$asha_id" 125000.50 'Opening deposit' demo-asha-opening
deposit "$ravi_id" 40000 'Opening deposit' demo-ravi-opening

log_in asha@example.com "$PASSWORD"
transfer "$asha_id" "$ravi_number" 12500.50 'Rent for December' demo-rent
transfer "$asha_id" "$spending" 8000 'Monthly spending' demo-spending
log_in ravi@example.com "$PASSWORD"
transfer "$ravi_id" "$asha_number" 640 'Dinner' demo-dinner

echo "Demo data added. Log in as asha@example.com or ravi@example.com with $PASSWORD"
