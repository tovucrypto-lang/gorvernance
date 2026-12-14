# Ứng Dụng Quản Trị Chung Cư · Ban Quản Trị (BQT)

Ứng dụng di động hỗ trợ **Ban Quản Trị (BQT) chung cư** theo dõi **tài chính, hồ sơ căn hộ, vận hành kỹ thuật và công việc nội bộ** tập trung, minh bạch và dễ đối soát trên điện thoại Android.

> **Hồ sơ cấu hình hiện tại:** Chung cư **A14B1-B2 Nam Trung Yên** · Phố Nguyễn Xuân Nham, phường Yên Hòa, thành phố Hà Nội · Đơn vị vận hành: **Công ty HomeCare Hà Nội** · Hotline: **0589639277**.

---

## Ứng dụng giúp Ban Quản Trị giải quyết gì?

- **Minh bạch thu chi 3 quỹ độc lập:** Tách bạch **Quỹ Hoạt động**, **Quỹ bảo trì** và **Quỹ Ban quản trị**; theo dõi số dư hiện tại, tổng thu/chi, hạn mức kế hoạch bảo trì theo năm và lưu lịch sử mỗi lần điều chỉnh số dư hoặc hạn mức.
- **Quản lý thông tin tòa nhà & cư dân:** Nắm chính xác số tòa, tầng dịch vụ, tầng căn hộ, tầng hầm, thông số từng trục căn hộ, tình trạng từng căn hộ (`Chủ hộ đang ở`, `Cho thuê`, `Đã nhận nhà / trống`, `Chưa bàn giao`) và đầu mối liên hệ chủ hộ / người thuê.
- **Giám sát vận hành & xử lý sự cố hiện trường:** Chụp/ghi nhanh sự cố phát sinh khi đi kiểm tra thực tế (`Ghi nhanh`), lập phiếu kiểm tra theo danh mục mẫu (**Tầng hầm**, **Thang máy**, **Phòng kỹ thuật**, **PCCC**, **Vệ sinh & Khu vực chung**), theo dõi hệ thống kỹ thuật, thiết bị và lịch bảo trì định kỳ.
- **Phân công & phân quyền rõ ràng trong BQT:** Quản lý danh sách thành viên BQT theo chức danh (**Trưởng ban**, **Phó ban**, **Thành viên** hoặc nhóm quyền tự tạo), phân quyền chi tiết từng phân hệ, chỉ định 1 tài khoản **Admin** quản trị hệ thống và ghi nhận nhật ký thao tác.

---

## Các vai trò sử dụng trong app

| Vai trò | Phù hợp với | Quyền hạn chính |
|---|---|---|
| **Admin hệ thống** (`owner` / `is_system_admin`) | Trưởng ban hoặc thành viên BQT phụ trách hệ thống | Toàn quyền thiết lập thông tin chung cư, mời thành viên mới, tùy chỉnh ma trận phân quyền, xem nhật ký hệ thống và sao lưu/khôi phục dữ liệu |
| **Thành viên BQT biên tập** (`editor`) | Thành viên phụ trách tài chính, kỹ thuật, cư dân | Xem, thêm và cập nhật giao dịch quỹ, công việc, sự cố, bảo trì, căn hộ theo ma trận phân quyền BQT cấu hình |
| **Thành viên BQT giám sát** (`viewer`) | Thành viên BQT cần theo dõi, kiểm tra độc lập | Xem số liệu tài chính, tiến độ công việc, thông tin tòa nhà và xuất báo cáo CSV theo quyền được cấp |

---

## Hướng dẫn sử dụng nhanh cho thành viên BQT

1. **Đăng nhập & bảo mật tài khoản**
   - Đăng nhập bằng email và mật khẩu được Admin cấp (lời mời thành viên có hiệu lực **3 ngày**).
   - Trong mục **Tài khoản**, bạn có thể cập nhật ảnh đại diện, đổi mật khẩu, bật đăng nhập sinh trắc học (vân tay/khuôn mặt) và **Thay đổi hình nền** cho trang Tổng quan.
2. **Tổng quan (`Trang chủ`)**
   - Xem nhanh tình trạng bàn giao/cư trú căn hộ, số dư hiện tại của 3 quỹ, các đầu việc ưu tiên và lịch bảo trì sắp diễn ra.
3. **Tòa nhà**
   - Theo dõi cơ cấu từng tòa nhà, phòng sinh hoạt cộng đồng, danh sách Ban Quản Trị và tra cứu/cập nhật từng căn hộ theo tầng hoặc trục.
4. **Tài chính**
   - Chọn từng quỹ để xem chi tiết biến động thu/chi, tìm kiếm hoặc lọc theo khoảng thời gian/trạng thái và xuất tệp **CSV** phục vụ đối soát, báo cáo hội nghị nhà chung cư.
   - Riêng **Quỹ bảo trì** hỗ trợ theo dõi hạn mức chi năm, danh sách khoản chi và lịch sử cập nhật hạn mức / số dư hiện tại.
5. **Quản trị & Công việc**
   - Tạo và giao việc cho thành viên BQT theo mức độ ưu tiên, theo dõi công việc quá hạn.
   - Quản lý danh sách hệ thống kỹ thuật, tài sản, ghi nhận sự cố từ phản ánh cư dân hoặc kiểm tra thực tế và lên lịch bảo trì.
6. **Admin (dành cho tài khoản Admin)**
   - Cập nhật **Thông tin chung cư & Vận hành** (thêm/bớt tòa nhà, thay đổi số tầng dịch vụ/tầng căn hộ/số căn mỗi tầng — hệ thống tự đồng bộ danh sách tầng ở và mã căn hộ).
   - Mời thành viên mới qua email, chỉnh sửa **Ma trận phân quyền**, quản lý danh mục dùng chung và xem **Nhật ký hệ thống**.

---

## Nhập dữ liệu chung cư thực tế ban đầu

Nếu bạn đang khởi tạo dữ liệu thực tế cho chung cư mới (đầy đủ thông tin tòa nhà, **Quản trị** để trống, **Tài chính** khởi tạo sẵn 3 quỹ số dư `0`, 1 tài khoản **Admin kiêm thành viên BQT**), sử dụng bộ mẫu sẵn trong [`templates/`](templates/):

- [`templates/building-real-data.template.json`](templates/building-real-data.template.json) — File JSON mẫu nhập thông tin chung cư, các tòa, trục và danh sách căn hộ.
- [`templates/apartments.template.csv`](templates/apartments.template.csv) — Bảng CSV mở bằng Excel / Google Sheets để điền nhanh danh sách hàng trăm căn hộ.
- [`templates/README.md`](templates/README.md) — Hướng dẫn từng cột dữ liệu và lệnh kiểm tra hợp lệ.

---

<details>
<summary><strong>Dành cho Kỹ thuật viên: Kiến trúc mã nguồn, Triển khai Cloud & Build APK</strong></summary>

### Cấu trúc mã nguồn

- [`app/`](app/) — Ứng dụng Android (Kotlin, Jetpack Compose, `minSdk 26`, `targetSdk 37`, BQT Design System).
- [`backend/`](backend/) — Cloudflare Worker API ([`src/`](backend/src/)), 10 migration SQL Postgres ([`supabase/migrations/`](backend/supabase/migrations/)), cấu hình Supabase CLI ([`supabase/`](backend/supabase/)), server kiểm thử cục bộ ([`local/local-test-server.ts`](backend/local/local-test-server.ts)) và bộ test tự động ([`tests/`](backend/tests/)).
- [`docs/`](docs/) — Đặc tả MVP, tài liệu Design System ([`docs/design-system/README.md`](docs/design-system/README.md)) và phân tích giới hạn Free-tier ([`docs/free-tier-limits.md`](docs/free-tier-limits.md)).
- [`index.html`](index.html) — Trang showcase tương tác cho toàn bộ Design Tokens, Components và Patterns.

### Triển khai môi trường Live (Supabase + Cloudflare Workers)

1. **Đẩy migration lên Supabase** (từ thư mục `backend/`):
   ```bash
   export PATH="$PWD/.tooling/bin:$PATH"
   cd backend
   npx supabase@latest login
   npx supabase@latest link --project-ref <SUPABASE_PROJECT_REF>
   npx supabase@latest db push --remote
   ```
2. **Cấu hình & Deploy Cloudflare Worker:**
   - Tạo `backend/.dev.vars` từ [`backend/.dev.vars.example`](backend/.dev.vars.example) với `SUPABASE_URL`, `SUPABASE_ANON_KEY`, `SUPABASE_SERVICE_ROLE_KEY` (legacy JWT), `BOOTSTRAP_TOKEN`. *(Biến `CORS_ALLOWED_ORIGINS` chỉ cần khi có web frontend; app Android không dùng CORS. R2 trong [`backend/wrangler.jsonc`](backend/wrangler.jsonc) hiện tạm tắt cho đến khi tạo 2 bucket R2.)*
   ```bash
   npm run typecheck --prefix backend
   npm test --prefix backend
   cd backend
   ./node_modules/.bin/wrangler login
   ./node_modules/.bin/wrangler deploy
   ./node_modules/.bin/wrangler secret bulk .dev.vars
   ```
3. **Bootstrap tài khoản Owner/Admin đầu tiên** (xem [`backend/docs/bootstrap.md`](backend/docs/bootstrap.md)):
   - Tạo user trong **Supabase Dashboard → Authentication → Users** (bật **Auto Confirm User**), copy `User UID`, rồi gọi `POST https://<worker-url>/internal/bootstrap/owner` với `BOOTSTRAP_TOKEN`, sau đó chạy `wrangler secret delete BOOTSTRAP_TOKEN`.

### Cấu hình & Build Android APK

1. Tạo `app/secrets.properties` từ [`app/secrets.properties.example`](app/secrets.properties.example):
   ```properties
   SUPABASE_URL=https://<project-ref>.supabase.co
   SUPABASE_ANON_KEY=<anon-public-jwt-key>
   API_BASE_URL=https://<worker-url>
   ```
   *(Tuyệt đối không đưa `SUPABASE_SERVICE_ROLE_KEY` hay `BOOTSTRAP_TOKEN` vào `app/secrets.properties`.)*
2. Build APK từ thư mục `app/`:
   ```bash
   cd app
   JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
     GRADLE_USER_HOME="../.tooling/gradle-home" \
     ./gradlew :app:assembleDebug :app:assembleRelease --no-daemon
   ```
   - File xuất ra tại `app/app/build/outputs/apk/debug/app-debug.apk` (ký sẵn debug key) và `app/app/build/outputs/apk/release/app-release-unsigned.apk` (`ALLOW_LOCAL_TEST = false`, cần cấu hình `signingConfig` nếu cài trực tiếp bản release).

### Chạy kiểm thử cục bộ

```bash
export PATH="$PWD/.tooling/bin:$PATH"
npm run local-server --prefix backend   # Chạy local server tại http://0.0.0.0:8787
npm run typecheck --prefix backend      # Kiểm tra TypeScript
npm test --prefix backend               # Chạy automated backend tests
npm run benchmark --prefix backend      # Đo benchmark Free-tier
```

</details>
