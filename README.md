# NOVAT-X — Ứng Dụng Quản Trị Chung Cư (BQT)

**NOVAT-X** là ứng dụng di động dành cho **Ban Quản Trị (BQT) chung cư** giúp theo dõi minh bạch **tài chính, thông tin căn hộ, sự cố vận hành và công việc nội bộ** ngay trên điện thoại.

> **Chung cư A14B1-B2 Nam Trung Yên** · Phố Nguyễn Xuân Nham, phường Yên Hòa, thành phố Hà Nội  
> Đơn vị vận hành: **Công ty HomeCare Hà Nội** · Hotline: **0589639277**

---

## Tải App Android (Phiên bản v1.0.0)

- 👉 **[Tải ngay file cài đặt Android (.apk) — v1.0.0](https://github.com/tovucrypto-lang/gorvernance/releases/latest)** *(Android 8.0 trở lên · bản Production chính thức đầu tiên)*
- 📦 **[Xem tất cả bản phát hành (Releases)](https://github.com/tovucrypto-lang/gorvernance/releases/latest)**

### Hướng dẫn cài đặt trên điện thoại Android

1. Mở link **Tải ngay file cài đặt Android (.apk)** ở trên bằng trình duyệt trên điện thoại (Chrome, Samsung Internet...).
2. Chạm vào file `NOVAT-X-v*-prod.apk` vừa tải về để cài đặt.
3. Nếu điện thoại hỏi *"Cho phép cài đặt ứng dụng từ nguồn không xác định"*, bật **Cho phép** rồi chọn **Cài đặt** *(nếu Google Play Protect hiện nhắc nhở app nội bộ chưa đưa lên CH Play, chọn **Vẫn cài đặt**)*.
4. Mở ứng dụng **NOVAT-X** và đăng nhập bằng **Email + Mật khẩu** do Admin Ban Quản Trị cấp.

---

## Các tính năng chính dành cho Ban Quản Trị

- **Trang chủ (Tổng quan):** Xem nhanh số dư hiện tại của 3 quỹ, tình hình bàn giao/cư trú căn hộ (`Chủ ở`, `Cho thuê`, `Chưa bàn giao`), công việc ưu tiên và lịch bảo trì sắp tới.
- **Tòa nhà & Căn hộ:** Tra cứu cơ cấu tòa nhà, phòng sinh hoạt cộng đồng, danh sách thành viên BQT và cập nhật thông tin chủ hộ / người thuê / diện tích từng căn hộ.
- **Tài chính minh bạch:** Theo dõi riêng **Quỹ Hoạt động**, **Quỹ bảo trì**, **Quỹ Ban quản trị**; lọc/tìm kiếm giao dịch thu chi, kiểm soát hạn mức bảo trì theo năm, xem lịch sử cập nhật số dư và xuất tệp **CSV** đối soát.
- **Quản trị & Công việc:** Giao việc BQT theo mức độ ưu tiên, ghi nhanh sự cố hiện trường (`Ghi nhanh`), lập biên bản kiểm tra theo mẫu checklist (**Tầng hầm**, **Thang máy**, **Phòng kỹ thuật**, **PCCC**, **Vệ sinh & Khu vực chung**), quản lý thiết bị và lịch bảo trì định kỳ.
- **Tài khoản & Phân quyền:** Đổi mật khẩu, ảnh đại diện, bật mở khóa sinh trắc học, **thay đổi hình nền trang chủ**; Admin có thể mời thành viên mới (lời mời hiệu lực **3 ngày**), chỉnh ma trận phân quyền và xem nhật ký hệ thống.

---

## Vai trò sử dụng trong app

| Vai trò | Dành cho | Quyền hạn chính |
|---|---|---|
| **Admin hệ thống** | Trưởng ban / Thành viên BQT quản trị hệ thống | Thiết lập chung cư & tòa nhà, mời thành viên, chỉnh ma trận quyền, xem nhật ký và sao lưu dữ liệu |
| **Thành viên biên tập** (`editor`) | Thành viên BQT phụ trách tài chính, kỹ thuật, cư dân | Ghi nhận thu chi, tạo công việc, báo cáo sự cố, cập nhật căn hộ theo phân quyền BQT |
| **Thành viên giám sát** (`viewer`) | Thành viên BQT theo dõi, kiểm tra chéo | Xem số liệu tài chính, tiến độ vận hành, thông tin căn hộ và xuất báo cáo CSV |

---

## Nhập dữ liệu chung cư thực tế ban đầu

Dành cho Admin khi cần chuẩn bị dữ liệu tòa nhà ban đầu (thông tin tòa nhà đầy đủ, **Quản trị** để trống, **Tài chính** khởi tạo sẵn 3 quỹ số dư `0`, 1 user **Admin kiêm thành viên BQT**): xem hướng dẫn tại [`templates/README.md`](templates/README.md) cùng bộ mẫu [`building-real-data.template.json`](templates/building-real-data.template.json) và [`apartments.template.csv`](templates/apartments.template.csv).

---

<details>
<summary><strong>Dành cho Kỹ thuật viên: Kiến trúc, Triển khai Cloud & Tự build APK</strong></summary>

### Cấu trúc mã nguồn

- [`app/`](app/) — Ứng dụng Android **NOVAT-X** (Kotlin, Jetpack Compose, `minSdk 26`, `targetSdk 37`, NOVAT-X Design System).
- [`Logo/`](Logo/) — Bộ nhận diện thương hiệu **NOVAT-X** 2.5D (`novatx-logo-25d.svg`, `android/novatx-playstore-512.png`, `ios/AppIcon.appiconset/`).
- [`backend/`](backend/) — Cloudflare Worker API ([`src/`](backend/src/)), 10 migration SQL Postgres ([`supabase/migrations/`](backend/supabase/migrations/)), cấu hình Supabase CLI ([`supabase/`](backend/supabase/)), server test cục bộ ([`local/local-test-server.ts`](backend/local/local-test-server.ts)) và bộ test ([`tests/`](backend/tests/)).
- [`docs/`](docs/) — Đặc tả MVP, tài liệu Design System ([`docs/design-system/README.md`](docs/design-system/README.md)) và phân tích giới hạn Free-tier ([`docs/free-tier-limits.md`](docs/free-tier-limits.md)).
- [`index.html`](index.html) — Trang showcase tương tác cho NOVAT-X Design System.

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
   - Tạo `backend/.dev.vars` từ [`backend/.dev.vars.example`](backend/.dev.vars.example) với `SUPABASE_URL`, `SUPABASE_ANON_KEY`, `SUPABASE_SERVICE_ROLE_KEY`, `BOOTSTRAP_TOKEN`. *(R2 trong [`backend/wrangler.jsonc`](backend/wrangler.jsonc) hiện tạm tắt đến khi tạo 2 bucket R2; app Android không dùng `CORS_ALLOWED_ORIGINS`.)*
   ```bash
   npm run typecheck --prefix backend
   npm test --prefix backend
   cd backend
   ./node_modules/.bin/wrangler login
   ./node_modules/.bin/wrangler deploy
   ./node_modules/.bin/wrangler secret bulk .dev.vars
   ```
3. **Bootstrap Admin đầu tiên** (xem [`backend/docs/bootstrap.md`](backend/docs/bootstrap.md)): tạo user trong Supabase Auth (bật **Auto Confirm User**), gọi `POST https://<worker-url>/internal/bootstrap/owner` với `BOOTSTRAP_TOKEN`, sau đó chạy `wrangler secret delete BOOTSTRAP_TOKEN`.

### Tự build Android APK Production

1. Tạo `app/secrets.properties` từ [`app/secrets.properties.example`](app/secrets.properties.example) với `SUPABASE_URL`, `SUPABASE_ANON_KEY`, `API_BASE_URL` trỏ tới môi trường live (`https://`).
2. Chạy script build production sạch yếu tố test cục bộ và tự ký APK:
   ```bash
   scripts/build-production.sh
   ```
   *(File APK xuất ra tại `dist/NOVAT-X-v1.0.0-prod.apk` kèm checksum `.sha256`.)*
3. Kiểm thử đăng nhập / đăng xuất live trên thiết bị hoặc emulator:
   ```bash
   PROD_TEST_EMAIL="email-live" PROD_TEST_PASSWORD="mat-khau-live" scripts/test-production-login.sh
   ```

</details>
