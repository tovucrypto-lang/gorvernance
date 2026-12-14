# Building Governance App · Quản Trị Chung Cư (BQT)

Ứng dụng quản trị chung cư dành cho **Ban Quản Trị (BQT)** — đang cấu hình dữ liệu khởi tạo cho **Chung cư A14B1-B2 Nam Trung Yên** — gồm ứng dụng Android (Kotlin / Jetpack Compose + BQT Design System) và backend API không máy chủ chạy trên Cloudflare Workers kết nối Supabase Auth & Postgres.

## Kiến trúc & Cấu trúc thư mục

- [`app/`](app/) — Ứng dụng Android (Kotlin, Jetpack Compose, `minSdk 26`, `targetSdk 37`, BQT Design System, iconset 2 biến thể `line`/`solid`, tùy biến hình nền trang chủ).
- [`backend/`](backend/) — Cloudflare Worker API ([`src/`](backend/src/)), 10 file SQL migration Postgres ([`supabase/migrations/`](backend/supabase/migrations/)), cấu hình Supabase CLI ([`supabase/`](backend/supabase/)), máy chủ kiểm thử cục bộ ([`local/local-test-server.ts`](backend/local/local-test-server.ts)), công cụ khởi tạo từ template ([`local/real-template.ts`](backend/local/real-template.ts), [`scripts/apply-real-template.ts`](backend/scripts/apply-real-template.ts)) và bộ test ([`tests/`](backend/tests/)).
- [`templates/`](templates/) — Bộ template JSON & CSV nhập dữ liệu thực tế tòa nhà ([`templates/README.md`](templates/README.md)).
- [`docs/`](docs/) — Tài liệu đặc tả MVP, hướng dẫn Design System ([`docs/design-system/README.md`](docs/design-system/README.md)) và phân tích giới hạn Free-tier ([`docs/free-tier-limits.md`](docs/free-tier-limits.md)).
- [`index.html`](index.html) — Trang showcase tương tác cho toàn bộ Design Tokens, Components và Patterns của BQT Design System.

## Chức năng chính

- **Tổng quan:** Theo dõi nhanh số dư 3 quỹ, tình trạng bàn giao/cư trú căn hộ, công việc ưu tiên và lịch bảo trì sắp tới; hỗ trợ thay đổi hình nền trang chính.
- **Tòa nhà:** Quản lý thông tin chung cư, đơn vị vận hành, nhiều tòa nhà (số tầng dịch vụ, số tầng căn hộ đánh số từ `service_floors + 1`, số tầng hầm, số trục mỗi tầng, diện tích ở/dịch vụ/SHCĐ), thông số từng trục, từng căn hộ và danh sách Ban Quản Trị.
- **Tài chính:** Tách biệt 3 quỹ (**Quỹ Hoạt động**, **Quỹ bảo trì**, **Quỹ Ban quản trị**), quản lý giao dịch thu/chi, hạn mức & khoản chi bảo trì theo năm, lịch sử cập nhật số dư/hạn mức và xuất CSV.
- **Quản trị & Công việc:** Theo dõi hệ thống kỹ thuật, tài sản, sự cố, lịch bảo trì, kiểm tra định kỳ, ghi nhanh (Quick Capture) và đầu việc BQT.
- **Thành viên & Phân quyền:** Mô hình `owner` / `admin` / `editor` / `viewer` kết hợp chức danh BQT (`Trưởng ban`, `Phó ban`, `Thành viên` và role tùy chỉnh), duy nhất 1 `is_system_admin`, mời thành viên, nhật ký thao tác (`audit`) và sao lưu/khôi phục workspace.

---

## Triển khai môi trường Live (Supabase + Cloudflare Workers)

### 1. Đẩy Schema lên Supabase

Toàn bộ schema, trigger đồng bộ cấu trúc tòa nhà, RLS và RPC nằm trong [`backend/supabase/migrations/`](backend/supabase/migrations/). Chạy từ thư mục `backend/` (dùng Node/npm đóng gói sẵn trong `.tooling/bin` nếu máy chưa cài global):

```bash
export PATH="$PWD/.tooling/bin:$PATH"
cd backend
npx supabase@latest login
npx supabase@latest link --project-ref <SUPABASE_PROJECT_REF>
npx supabase@latest db push --remote
```

### 2. Cấu hình & Deploy Cloudflare Worker

1. Tạo `backend/.dev.vars` từ [`backend/.dev.vars.example`](backend/.dev.vars.example) *(file `.dev.vars` nằm trong `.gitignore`)*:
   - `SUPABASE_URL`: URL project Supabase (`https://<project-ref>.supabase.co`)
   - `SUPABASE_ANON_KEY`: `anon` legacy JWT key từ Supabase Dashboard → Project Settings → API Keys
   - `SUPABASE_SERVICE_ROLE_KEY`: `service_role` legacy JWT key (**chỉ đặt ở backend/Worker, không đưa vào Android**)
   - `BOOTSTRAP_TOKEN`: chuỗi ngẫu nhiên dài tự sinh (ví dụ `openssl rand -hex 32`) dùng một lần để khởi tạo Owner
   - `CORS_ALLOWED_ORIGINS`: chỉ cần đặt khi có web client gọi từ trình duyệt; app Android không sử dụng biến này
2. Kiểm tra & deploy Worker:
   ```bash
   npm run typecheck --prefix backend
   npm test --prefix backend
   cd backend
   ./node_modules/.bin/wrangler login
   ./node_modules/.bin/wrangler deploy
   ./node_modules/.bin/wrangler secret bulk .dev.vars
   ```
   - Ghi chú R2: Binding `r2_buckets` trong [`backend/wrangler.jsonc`](backend/wrangler.jsonc) hiện đang tạm comment để deploy không phụ thuộc R2. Các API nghiệp vụ hoạt động bình thường; riêng tính năng đính kèm tệp và sao lưu R2 sẽ trả `503` cho đến khi tạo 2 bucket (`building-governance-attachments`, `building-governance-backups`) và bật lại `r2_buckets`.

### 3. Bootstrap tài khoản Admin đầu tiên

Xem chi tiết tại [`backend/docs/bootstrap.md`](backend/docs/bootstrap.md):

1. Tạo user đầu tiên trong **Supabase Dashboard → Authentication → Users** (bật **Auto Confirm User**), lấy `User UID`.
2. Gọi API bootstrap đúng một lần tới Worker URL vừa deploy:
   ```bash
   curl -X POST https://<worker-url>/internal/bootstrap/owner \
     -H "Authorization: Bearer <BOOTSTRAP_TOKEN>" \
     -H "Content-Type: application/json" \
     -d '{"ownerUserId":"<USER_UUID>","workspaceName":"Chung cư A14B1-B2 Nam Trung Yên"}'
   ```
3. Xóa `BOOTSTRAP_TOKEN` khỏi Worker secrets ngay sau khi thành công:
   ```bash
   cd backend && ./node_modules/.bin/wrangler secret delete BOOTSTRAP_TOKEN
   ```

---

## Cấu hình & Build App Android

1. Tạo `app/secrets.properties` từ [`app/secrets.properties.example`](app/secrets.properties.example) *(đã được `.gitignore` bỏ qua)*:
   ```properties
   SUPABASE_URL=https://<project-ref>.supabase.co
   SUPABASE_ANON_KEY=<anon-public-jwt-key>
   API_BASE_URL=https://<worker-url>
   ```
   *(Tuyệt đối không đặt `SUPABASE_SERVICE_ROLE_KEY` hay `BOOTSTRAP_TOKEN` trong `app/secrets.properties`.)*

2. Build APK từ thư mục `app/`:
   ```bash
   cd app
   # Bản Debug (đã ký sẵn debug keystore để cài test trên máy/emulator)
   JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
     GRADLE_USER_HOME="../.tooling/gradle-home" \
     ./gradlew :app:assembleDebug --no-daemon

   # Bản Release (ALLOW_LOCAL_TEST = false; cần cấu hình signingConfig nếu cài trực tiếp APK release)
   JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
     GRADLE_USER_HOME="../.tooling/gradle-home" \
     ./gradlew :app:assembleRelease --no-daemon
   ```
   - File APK xuất ra nằm tại `app/app/build/outputs/apk/debug/app-debug.apk` và `app/app/build/outputs/apk/release/app-release-unsigned.apk`.
   - Khi `app/secrets.properties` tồn tại, màn hình đăng nhập tự mặc định kết nối backend cloud (`HAS_CLOUD_SECRETS = true`).

---

## Môi trường phát triển & Kiểm thử cục bộ

- **Khởi chạy local backend server** (không cần cloud, dữ liệu lưu tại `backend/.local-test-data/state.json`):
  ```bash
  export PATH="$PWD/.tooling/bin:$PATH"
  npm run local-server --prefix backend
  ```
- **Chạy kiểm tra TypeScript, test suite & benchmark Free-tier**:
  ```bash
  npm run typecheck --prefix backend
  npm test --prefix backend
  npm run benchmark --prefix backend
  ```
- **Kiểm tra & sinh dữ liệu tòa nhà thực từ template**: xem hướng dẫn chi tiết tại [`templates/README.md`](templates/README.md).
