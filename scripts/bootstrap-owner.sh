#!/usr/bin/env bash
# Tạo tài khoản Owner đầu tiên trên Supabase Auth (Auto Confirm) và bootstrap Workspace trên Worker live.
#
# Yêu cầu:
#   - backend/.dev.vars có SUPABASE_URL, SUPABASE_SERVICE_ROLE_KEY, BOOTSTRAP_TOKEN
#   - app/secrets.properties có API_BASE_URL (https://...)
#
# Dùng:
#   scripts/bootstrap-owner.sh --email "email@domain.vn" --password "***" \
#     [--name "Nguyễn Văn An"] [--phone "0900000000"] [--workspace "Chung cư A14B1-B2 Nam Trung Yên"]
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DEV_VARS="$ROOT/backend/.dev.vars"
SECRETS="$ROOT/app/secrets.properties"

EMAIL=""
PASSWORD=""
DISPLAY_NAME="Quản trị viên BQT"
PHONE=""
WORKSPACE_NAME="Chung cư A14B1-B2 Nam Trung Yên"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --email) EMAIL="${2:-}"; shift 2 ;;
    --password) PASSWORD="${2:-}"; shift 2 ;;
    --name) DISPLAY_NAME="${2:-}"; shift 2 ;;
    --phone) PHONE="${2:-}"; shift 2 ;;
    --workspace) WORKSPACE_NAME="${2:-}"; shift 2 ;;
    -h|--help)
      sed -n '2,11p' "$0" | sed 's/^# \{0,1\}//'
      exit 0 ;;
    *) echo "Tham số không hợp lệ: $1" >&2; exit 2 ;;
  esac
done

die() { printf '\033[31m✘ %s\033[0m\n' "$*" >&2; exit 1; }
ok()  { printf '\033[32m✔ %s\033[0m\n' "$*"; }

[[ -f "$DEV_VARS" ]] || die "Thiếu $DEV_VARS"
[[ -f "$SECRETS" ]]  || die "Thiếu $SECRETS"
[[ -n "$EMAIL" ]] || die "Thiếu --email"
[[ "${#PASSWORD}" -ge 6 ]] || die "--password phải từ 6 ký tự trở lên"

set -a
# shellcheck source=/dev/null
source "$DEV_VARS"
set +a
API_BASE_URL="$(grep -E '^API_BASE_URL=' "$SECRETS" | tail -n 1 | cut -d= -f2- | tr -d '[:space:]')"

[[ -n "${SUPABASE_URL:-}" && -n "${SUPABASE_SERVICE_ROLE_KEY:-}" && -n "${BOOTSTRAP_TOKEN:-}" ]] \
  || die "backend/.dev.vars phải đủ SUPABASE_URL, SUPABASE_SERVICE_ROLE_KEY, BOOTSTRAP_TOKEN"
[[ "$API_BASE_URL" == https://* ]] || die "API_BASE_URL phải là URL https:// live"

SUPA="${SUPABASE_URL%/}"
API="${API_BASE_URL%/}"

# 1. Tìm hoặc tạo user trong Supabase Auth (Auto Confirm)
USERS_JSON="$(curl -fsS --max-time 15 "$SUPA/auth/v1/admin/users?per_page=200" \
  -H "apikey: $SUPABASE_SERVICE_ROLE_KEY" \
  -H "Authorization: Bearer $SUPABASE_SERVICE_ROLE_KEY")"

USER_ID="$(python3 -c '
import json, sys
target = sys.argv[1].strip().lower()
for u in json.loads(sys.stdin.read()).get("users", []):
    if (u.get("email") or "").strip().lower() == target:
        print(u["id"])
        break
' "$EMAIL" <<<"$USERS_JSON")"

if [[ -n "$USER_ID" ]]; then
  ok "Đã có tài khoản Auth cho $EMAIL (id: $USER_ID)"
else
  PAYLOAD="$(python3 -c '
import json, sys
print(json.dumps({
    "email": sys.argv[1].strip(),
    "password": sys.argv[2],
    "email_confirm": True,
    "user_metadata": {"full_name": sys.argv[3].strip(), "phone": sys.argv[4].strip()},
}))
' "$EMAIL" "$PASSWORD" "$DISPLAY_NAME" "$PHONE")"
  CREATE_RES="$(curl -sS --max-time 15 -w "\n%{http_code}" -X POST "$SUPA/auth/v1/admin/users" \
    -H "apikey: $SUPABASE_SERVICE_ROLE_KEY" \
    -H "Authorization: Bearer $SUPABASE_SERVICE_ROLE_KEY" \
    -H "Content-Type: application/json" \
    -d "$PAYLOAD")"
  CREATE_CODE="$(tail -n 1 <<<"$CREATE_RES")"
  CREATE_BODY="$(sed '$d' <<<"$CREATE_RES")"
  [[ "$CREATE_CODE" == "200" || "$CREATE_CODE" == "201" ]] \
    || die "Tạo user Supabase Auth thất bại (HTTP $CREATE_CODE): $CREATE_BODY"
  USER_ID="$(python3 -c 'import json,sys; print(json.loads(sys.stdin.read())["id"])' <<<"$CREATE_BODY")"
  ok "Đã tạo user Supabase Auth (Auto Confirm): $EMAIL (id: $USER_ID)"
fi

# 2. Gọi Worker /internal/bootstrap/owner để tạo Workspace + Owner + 3 quỹ
BS_PAYLOAD="$(python3 -c '
import json, sys
print(json.dumps({"ownerUserId": sys.argv[1], "workspaceName": sys.argv[2].strip()}))
' "$USER_ID" "$WORKSPACE_NAME")"
BS_RES="$(curl -sS --max-time 15 -w "\n%{http_code}" -X POST "$API/internal/bootstrap/owner" \
  -H "Authorization: Bearer $BOOTSTRAP_TOKEN" \
  -H "Content-Type: application/json" \
  -d "$BS_PAYLOAD")"
BS_CODE="$(tail -n 1 <<<"$BS_RES")"
BS_BODY="$(sed '$d' <<<"$BS_RES")"
[[ "$BS_CODE" == "201" ]] || die "Bootstrap owner thất bại (HTTP $BS_CODE): $BS_BODY"

WORKSPACE_ID="$(python3 -c 'import json,sys; print(json.loads(sys.stdin.read())["workspaceId"])' <<<"$BS_BODY")"
ok "Đã bootstrap Workspace '$WORKSPACE_NAME' (id: $WORKSPACE_ID)"

# 3. Xác thực lại bằng đăng nhập mật khẩu + /v1/me
SUPABASE_ANON_KEY="$(grep -E '^SUPABASE_ANON_KEY=' "$SECRETS" | tail -n 1 | cut -d= -f2- | tr -d '[:space:]')"
LOGIN_PAYLOAD="$(python3 -c 'import json,sys; print(json.dumps({"email":sys.argv[1],"password":sys.argv[2]}))' "$EMAIL" "$PASSWORD")"
ACCESS_TOKEN="$(curl -fsS --max-time 15 -X POST "$SUPA/auth/v1/token?grant_type=password" \
  -H "apikey: $SUPABASE_ANON_KEY" \
  -H "Content-Type: application/json" \
  -d "$LOGIN_PAYLOAD" | python3 -c 'import json,sys; print(json.load(sys.stdin)["access_token"])')"
ME_SUMMARY="$(curl -fsS --max-time 15 "$API/v1/me" -H "Authorization: Bearer $ACCESS_TOKEN" \
  | python3 -c 'import json,sys; d=json.load(sys.stdin); ws=d.get("workspaces",[{}])[0]; print("email=" + d["user"]["email"] + " role=" + str(ws.get("role")) + " boardPosition=" + str(ws.get("boardPosition")) + " admin=" + str(ws.get("isSystemAdmin")))')"
ok "Xác thực live thành công: $ME_SUMMARY"
printf '\nLưu ý bảo mật: sau khi hoàn tất bootstrap, nên chạy trong backend/: ./node_modules/.bin/wrangler secret delete BOOTSTRAP_TOKEN\n'
