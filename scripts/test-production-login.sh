#!/usr/bin/env bash
# Kiểm thử đăng nhập / đăng xuất trên môi trường LIVE với APK production.
#
# Dùng:
#   PROD_TEST_EMAIL=admin@domain.vn PROD_TEST_PASSWORD='***' scripts/test-production-login.sh [path/to/app.apk]
#   scripts/test-production-login.sh --smoke [path/to/app.apk]   (bỏ qua nhắc nhập tài khoản, chỉ chạy smoke)
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PKG="vn.buildinggovernance.app"
ACTIVITY="$PKG/com.buildinggovernance.app.MainActivity"
ANDROID_SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
ADB="$ANDROID_SDK/platform-tools/adb"
UI_FIND="$ROOT/scripts/lib/ui_find.py"
TIMEOUT="${PROD_TEST_TIMEOUT:-40}"

SMOKE_ONLY=0
APK_ARG=""
for arg in "$@"; do
  case "$arg" in
    --smoke) SMOKE_ONLY=1 ;;
    *) APK_ARG="$arg" ;;
  esac
done

APK="${APK_ARG:-$(ls -t "$ROOT"/dist/NOVAT-X-v*-prod.apk "$ROOT"/dist/BuildingGovernance-v*-prod.apk 2>/dev/null | head -n 1)}"
[[ -f "${APK:-}" ]] || { echo "Không tìm thấy APK production. Chạy scripts/build-production.sh trước."; exit 2; }

SERIAL="${ANDROID_SERIAL:-$("$ADB" devices | awk 'NR>1 && $2=="device" {print $1; exit}')}"
[[ -n "$SERIAL" ]] || { echo "Không có thiết bị/emulator nào đang kết nối (adb devices)."; exit 2; }
A=("$ADB" -s "$SERIAL")

RUN_DIR="$ROOT/dist/prod-test-$(date +%Y%m%d-%H%M%S)"
mkdir -p "$RUN_DIR"
DUMP="$RUN_DIR/.ui.xml"
PASSED=0; FAILED=0; SKIPPED=0; STEP_NO=0

EMAIL="${PROD_TEST_EMAIL:-}"
PASSWORD="${PROD_TEST_PASSWORD:-}"
if [[ $SMOKE_ONLY -eq 0 && -t 0 ]]; then
  [[ -n "$EMAIL" ]] || read -r -p "Email tài khoản live (Enter để bỏ qua đăng nhập đúng): " EMAIL
  if [[ -n "$EMAIL" && -z "$PASSWORD" ]]; then
    read -r -s -p "Mật khẩu live (ẩn): " PASSWORD; echo
  fi
fi
NEG_EMAIL="${EMAIL:-prod-smoke-invalid@example.com}"

# ---------------------------------------------------------------- helpers
log()  { printf '%s\n' "$*" | tee -a "$RUN_DIR/report.txt"; }
step() { STEP_NO=$((STEP_NO + 1)); CUR="$STEP_NO. $*"; log ""; log "▶ $CUR"; }
pass() { PASSED=$((PASSED + 1)); log "  ✔ PASS — ${1:-$CUR}"; shot "step${STEP_NO}-pass"; }
fail() { FAILED=$((FAILED + 1)); log "  ✘ FAIL — $1"; shot "step${STEP_NO}-fail"; }
skip() { SKIPPED=$((SKIPPED + 1)); log "  ⏭ SKIP — $1"; }
shot() { "${A[@]}" exec-out screencap -p >"$RUN_DIR/$1.png" 2>/dev/null || true; }

dump() { "${A[@]}" exec-out uiautomator dump /dev/tty 2>/dev/null | sed 's/UI hierchary dumped to.*//' >"$DUMP"; }
find_xy() { python3 "$UI_FIND" "$DUMP" "$@"; }
has() { dump; find_xy "$@" >/dev/null; }
tap_xy() { "${A[@]}" shell input tap "$1" "$2"; }
tap() { local xy; dump; xy="$(find_xy "$@")" || return 1; tap_xy $xy; }

wait_for() { # wait_for <timeout_s> <ui_find args...>
  local t="$1"; shift; local end=$((SECONDS + t))
  while (( SECONDS < end )); do has "$@" && return 0; sleep 0.3; done
  return 1
}

keyboard_shown() { "${A[@]}" shell dumpsys input_method | grep -q "mInputShown=true"; }
hide_keyboard() { keyboard_shown && "${A[@]}" shell input keyevent 4; sleep 0.4; }

adb_text() { # gõ chuỗi an toàn với ký tự đặc biệt
  local escaped
  escaped="$(python3 -c 'import sys
s = sys.argv[1]
out = []
for ch in s:
    if ch == " ": out.append("%s")
    elif ch.isalnum() or ch in "@._-+=,:/": out.append(ch)
    else: out.append("\\" + ch)
print("".join(out))' "$1")"
  "${A[@]}" shell "input text $escaped"
}

fill_field() { # fill_field <EditText index> <value>
  local xy; dump; xy="$(find_xy --class EditText --index "$1")" || return 1
  tap_xy $xy; sleep 0.3
  "${A[@]}" shell input keyevent KEYCODE_MOVE_END
  "${A[@]}" shell input keyevent $(printf '67 %.0s' $(seq 1 80))
  [[ -n "$2" ]] && adb_text "$2"
  return 0
}

no_local_test_ui() {
  dump
  ! find_xy --text "Môi trường Test Local" --contains >/dev/null &&
  ! find_xy --text "MÔI TRƯỜNG TEST LOCAL" --contains >/dev/null &&
  ! find_xy --text "Dùng dữ liệu test trên máy" >/dev/null &&
  ! find_xy --text "Reset dữ liệu test cục bộ" --contains >/dev/null
}

submit_login() { hide_keyboard; tap --text "Đăng nhập"; }

log "Kiểm thử LIVE login/logout — $(date '+%d/%m/%Y %H:%M:%S')"
log "APK: $APK"
log "Thiết bị: $SERIAL"
log "Tài khoản: ${EMAIL:-<chưa cung cấp>}"

# ---------------------------------------------------------------- steps
step "Kiểm tra backend live (/health)"
API_BASE="$(grep -E '^API_BASE_URL=' "$ROOT/app/secrets.properties" 2>/dev/null | cut -d= -f2- | tr -d '[:space:]')"
if [[ -z "$API_BASE" ]]; then
  skip "Không đọc được API_BASE_URL"
elif body="$(curl -fsS --max-time 10 "${API_BASE%/}/health" 2>&1)" && grep -q '"ok"' <<<"$body"; then
  pass "Worker live phản hồi: $body"
else
  fail "Worker live không phản hồi ${API_BASE%/}/health ($body)"
fi

step "Cài APK production & khởi động sạch"
if ! out="$("${A[@]}" install -r "$APK" 2>&1)"; then
  if grep -qE "UPDATE_INCOMPATIBLE|INSTALL_FAILED_VERSION_DOWNGRADE|signatures do not match" <<<"$out"; then
    log "  Chữ ký khác bản đang cài → gỡ bản cũ rồi cài lại"
    "${A[@]}" uninstall "$PKG" >/dev/null 2>&1
    out="$("${A[@]}" install "$APK" 2>&1)"
  fi
fi
"${A[@]}" shell pm clear "$PKG" >/dev/null 2>&1
"${A[@]}" logcat -c 2>/dev/null
"${A[@]}" shell am start -W -n "$ACTIVITY" >/dev/null 2>&1
if grep -q "Success" <<<"$out" && wait_for 20 --text "Bạn quên mật khẩu?"; then
  pass "Đã cài & mở màn hình đăng nhập"
else
  fail "Không mở được màn hình đăng nhập ($out)"
fi

step "Màn hình đăng nhập không còn yếu tố local test"
if no_local_test_ui && has --desc "Đăng nhập bằng vân tay / khuôn mặt"; then
  pass "Không có box Môi trường Test / banner test, có nút sinh trắc học"
else
  fail "Còn yếu tố local test hoặc thiếu thành phần đăng nhập"
fi

step "Đăng nhập sai mật khẩu → toast lỗi có nút đóng"
fill_field 0 "$NEG_EMAIL" && fill_field 1 "SaiMatKhau#$(date +%s)" && submit_login
sleep 0.9
if wait_for 20 --text "không đúng" --contains; then
  shot "step${STEP_NO}-toast"
  if close_xy="$(find_xy --desc "Đóng thông báo")" && tap_xy $close_xy && sleep 0.5 && ! has --text "không đúng" --contains; then
    pass "Toast \"Tên đăng nhập hoặc mật khẩu không đúng.\" hiển thị và đóng được bằng icon X"
  else
    fail "Toast lỗi hiển thị nhưng không đóng được bằng icon X"
  fi
else
  dump; msg="$(python3 -c 'import sys,xml.etree.ElementTree as E;print(" | ".join(n.get("text") for n in E.parse(sys.argv[1]).getroot().iter("node") if n.get("text")))' "$DUMP" 2>/dev/null)"
  fail "Không thấy toast lỗi đăng nhập (UI: $msg)"
fi

if [[ -z "$EMAIL" || -z "$PASSWORD" ]]; then
  for s in "Đăng nhập đúng tài khoản live" "Đăng xuất" "Mở lại app sau đăng xuất"; do
    step "$s"; skip "Chưa cung cấp PROD_TEST_EMAIL / PROD_TEST_PASSWORD"
  done
else
  step "Đăng nhập đúng tài khoản live"
  fill_field 0 "$EMAIL" && fill_field 1 "$PASSWORD" && submit_login
  end=$((SECONDS + TIMEOUT)); result=""
  while (( SECONDS < end )); do
    dump
    if find_xy --desc "Trang chính" >/dev/null || find_xy --text "Trang chính" >/dev/null; then result="home"; break; fi
    if find_xy --text "Chờ tham gia Workspace" >/dev/null; then result="noworkspace"; break; fi
    if find_xy --text "Không thể kết nối Workspace" >/dev/null; then result="wserror"; break; fi
    if find_xy --text "không đúng" --contains >/dev/null; then result="badcred"; break; fi
    sleep 0.5
  done
  case "$result" in
    home)
      if no_local_test_ui; then pass "Vào Trang chính, không có banner MÔI TRƯỜNG TEST LOCAL"
      else fail "Đăng nhập được nhưng vẫn hiện banner/test UI"; fi ;;
    noworkspace) fail "Đăng nhập được nhưng tài khoản chưa thuộc workspace nào (cần bootstrap/mời)" ;;
    wserror)     fail "Đăng nhập được nhưng không tải được workspace từ Worker live" ;;
    badcred)     fail "Live trả về sai tên đăng nhập hoặc mật khẩu" ;;
    *)           fail "Hết ${TIMEOUT}s chưa vào được Trang chính" ;;
  esac

  step "Đăng xuất"
  if [[ "$result" == "home" ]] && tap --desc "Mở cài đặt cá nhân" && wait_for 10 --text "Cài đặt cá nhân"; then
    for _ in 1 2 3 4 5 6; do has --text "Đăng xuất" && break; "${A[@]}" shell input swipe 540 1700 540 700 300; sleep 0.5; done
    if tap --text "Đăng xuất" && wait_for 8 --text "Đăng xuất khỏi tài khoản?" && tap --text "Đăng xuất" --same-row-as "Hủy" \
       && wait_for 15 --text "Bạn quên mật khẩu?"; then
      pass "Xác nhận đăng xuất và quay về màn hình đăng nhập"
    else
      fail "Không hoàn tất được luồng đăng xuất"
    fi
  else
    fail "Không mở được Cài đặt cá nhân để đăng xuất"
  fi

  step "Mở lại app sau đăng xuất (phiên đã bị xoá)"
  "${A[@]}" shell am force-stop "$PKG"; "${A[@]}" shell am start -W -n "$ACTIVITY" >/dev/null 2>&1
  if wait_for 20 --text "Bạn quên mật khẩu?" && ! has --desc "Trang chính"; then
    pass "App mở lại ở màn hình đăng nhập, không tự đăng nhập"
  else
    fail "App vẫn giữ phiên sau khi đăng xuất"
  fi
fi

step "Không có crash trong suốt phiên kiểm thử"
crash="$("${A[@]}" logcat -d -b crash 2>/dev/null)"
if [[ -z "$crash" ]]; then pass "logcat crash buffer trống"
else printf '%s\n' "$crash" >"$RUN_DIR/crash.log"; fail "Có crash, xem $RUN_DIR/crash.log"; fi

rm -f "$DUMP"
log ""
log "KẾT QUẢ: $PASSED PASS · $FAILED FAIL · $SKIPPED SKIP"
log "Báo cáo & ảnh chụp: $RUN_DIR"
[[ $FAILED -eq 0 ]]
