#!/usr/bin/env bash
# Build APK production (live) cho Building Governance.
#
#  - Chỉ build biến thể release: ALLOW_LOCAL_TEST=false, R8 loại bỏ LocalTestBackend & mọi nhánh test local.
#  - Gradle tự chặn build nếu app/secrets.properties không trỏ tới endpoint HTTPS live hoặc thiếu keystore.
#  - Tự tạo keystore ký production lần đầu (app/keystore/, gitignored) – HÃY SAO LƯU keystore này.
#  - Quét APK để đảm bảo không còn dấu vết local test, rồi xuất ra dist/.
#
# Dùng:  scripts/build-production.sh [--offline]
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP_DIR="$ROOT/app"
DIST_DIR="$ROOT/dist"
OFFLINE_FLAG=""
[[ "${1:-}" == "--offline" ]] && OFFLINE_FLAG="--offline"

export JAVA_HOME="${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"
[[ -d "$ROOT/.tooling/gradle-home" ]] && export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$ROOT/.tooling/gradle-home}"
ANDROID_SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
BUILD_TOOLS="$(ls -d "$ANDROID_SDK"/build-tools/* 2>/dev/null | sort -V | tail -n 1)"

step() { printf '\n\033[1;34m==> %s\033[0m\n' "$*"; }
ok()   { printf '   \033[32m✔ %s\033[0m\n' "$*"; }
die()  { printf '   \033[31m✘ %s\033[0m\n' "$*" >&2; exit 1; }

[[ -x "$JAVA_HOME/bin/java" ]] || die "Không tìm thấy JDK tại JAVA_HOME=$JAVA_HOME"
[[ -n "$BUILD_TOOLS" ]] || die "Không tìm thấy Android build-tools trong $ANDROID_SDK"

# 1. Cấu hình live ---------------------------------------------------------------
step "1/5 Kiểm tra cấu hình live (app/secrets.properties)"
SECRETS="$APP_DIR/secrets.properties"
[[ -f "$SECRETS" ]] || die "Thiếu $SECRETS (copy từ secrets.properties.example và điền giá trị live)"
for key in SUPABASE_URL API_BASE_URL; do
  value="$(grep -E "^$key=" "$SECRETS" | tail -n 1 | cut -d= -f2- | tr -d '[:space:]')"
  [[ "$value" == https://* ]] || die "$key phải là URL https:// live (hiện: '${value:-<trống>}')"
  ok "$key = $value"
done
grep -qE '^SUPABASE_ANON_KEY=.{20,}' "$SECRETS" || die "SUPABASE_ANON_KEY chưa có giá trị live"
ok "SUPABASE_ANON_KEY đã cấu hình (ẩn giá trị)"

# 2. Keystore ký production ------------------------------------------------------
step "2/5 Keystore ký production"
KEY_PROPS="$APP_DIR/keystore.properties"
if [[ ! -f "$KEY_PROPS" ]]; then
  mkdir -p "$APP_DIR/keystore"
  STORE_PASS="$(openssl rand -hex 24)"
  "$JAVA_HOME/bin/keytool" -genkeypair -v -noprompt \
    -keystore "$APP_DIR/keystore/bqt-release.jks" -storetype PKCS12 \
    -alias bqt-release -keyalg RSA -keysize 4096 -validity 10000 \
    -storepass "$STORE_PASS" -keypass "$STORE_PASS" \
    -dname "CN=Building Governance, OU=BQT, O=Chung cu A14B1-B2 Nam Trung Yen, L=Ha Noi, C=VN" >/dev/null 2>&1
  umask 077
  cat >"$KEY_PROPS" <<EOF
storeFile=keystore/bqt-release.jks
storePassword=$STORE_PASS
keyAlias=bqt-release
keyPassword=$STORE_PASS
EOF
  chmod 600 "$KEY_PROPS" "$APP_DIR/keystore/bqt-release.jks"
  ok "Đã tạo keystore mới: app/keystore/bqt-release.jks"
  printf '   \033[33m! SAO LƯU app/keystore/ + app/keystore.properties ở nơi an toàn. Mất keystore = không thể cập nhật app cho người dùng.\033[0m\n'
else
  ok "Dùng keystore hiện có (app/keystore.properties)"
fi

# 3. Build release ---------------------------------------------------------------
step "3/5 Build release (clean + R8 + ký production)"
"$APP_DIR/gradlew" -p "$APP_DIR" clean :app:assembleRelease --no-daemon -q $OFFLINE_FLAG
APK="$APP_DIR/app/build/outputs/apk/release/app-release.apk"
[[ -f "$APK" ]] || die "Không thấy $APK (build chưa được ký?)"
"$BUILD_TOOLS/apksigner" verify "$APK" || die "Chữ ký APK không hợp lệ"
ok "Build & ký thành công: $(du -h "$APK" | cut -f1)"

# 4. Quét dấu vết local test -----------------------------------------------------
step "4/5 Quét APK: không còn yếu tố local test"
SCAN_DIR="$(mktemp -d)"
trap 'rm -rf "$SCAN_DIR"' EXIT
unzip -q -o "$APK" 'classes*.dex' 'resources.arsc' -d "$SCAN_DIR"
FORBIDDEN=(
  "LocalTestBackend" "LocalTestModeBanner" "owner@bqt.local" "Test@123456"
  "local-test-anon-key" "10.0.2.2" "sandbox_at" "MÔI TRƯỜNG TEST LOCAL"
  "Reset dữ liệu test cục bộ" "Local Test Server"
)
found=0
for needle in "${FORBIDDEN[@]}"; do
  if LC_ALL=C grep -a -q -F "$needle" "$SCAN_DIR"/*; then
    printf '   \033[31m✘ Còn chuỗi local test: %s\033[0m\n' "$needle"; found=1
  fi
done
[[ $found -eq 0 ]] || die "APK vẫn chứa yếu tố local test – dừng phát hành"
ok "Không còn chuỗi/class local test trong dex & resources"

PERMS="$("$BUILD_TOOLS/aapt2" dump permissions "$APK")"
grep -q "ACCESS_LOCAL_NETWORK" <<<"$PERMS" && die "Manifest còn quyền ACCESS_LOCAL_NETWORK"
ok "Manifest không có quyền ACCESS_LOCAL_NETWORK"
"$BUILD_TOOLS/aapt2" dump xmltree "$APK" --file AndroidManifest.xml | grep -q 'usesCleartextTraffic.*=(type 0x12)0xffffffff' \
  && die "Manifest đang cho phép cleartext HTTP"
ok "Không cho phép cleartext HTTP"

# 5. Xuất bản ------------------------------------------------------------------
step "5/5 Xuất APK production ra dist/"
BADGING="$("$BUILD_TOOLS/aapt2" dump badging "$APK")"
VERSION_NAME="$(sed -n "s/.*versionName='\([^']*\)'.*/\1/p" <<<"$BADGING" | head -n 1)"
VERSION_CODE="$(sed -n "s/.*versionCode='\([^']*\)'.*/\1/p" <<<"$BADGING" | head -n 1)"
mkdir -p "$DIST_DIR"
OUT="$DIST_DIR/BuildingGovernance-v${VERSION_NAME}-prod.apk"
cp "$APK" "$OUT"
shasum -a 256 "$OUT" | tee "$OUT.sha256" >/dev/null
ok "Phiên bản: $VERSION_NAME (build $VERSION_CODE)"
ok "APK: $OUT"
ok "SHA-256: $(cut -d' ' -f1 "$OUT.sha256")"
printf '\nTiếp theo: scripts/test-production-login.sh "%s"\n' "$OUT"
