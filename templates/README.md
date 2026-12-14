# Template Nhập Dữ Liệu Thực Chung Cư

Thư mục `templates/` cung cấp mẫu nhập dữ liệu thực tế cho ứng dụng **Building Governance App**, đúng theo cấu trúc database Postgres, Cloudflare Worker API và ứng dụng Android.

## Các file trong thư mục

1. [`building-real-data.template.json`](building-real-data.template.json): File mẫu chính (JSON) gồm 4 phần:
   - **`initial_user`**: Khởi tạo **1 tài khoản Admin duy nhất** kiêm thành viên Ban quản trị.
   - **`building`**: Nhập dữ liệu thực về thông tin chung cư, các tòa nhà, cấu hình trục căn hộ, danh sách căn hộ và thành viên BQT (nếu có thêm).
   - **`finance`**: Khởi tạo sẵn tên **3 quỹ** (`Quỹ Hoạt động`, `Quỹ bảo trì`, `Quỹ Ban quản trị`) với số dư ban đầu `0`, các giao dịch/hạn mức để rỗng.
   - **`operations`**: Phần **Quản trị** (Hệ thống kỹ thuật, Tài sản, Sự cố, Bảo trì, Kiểm tra, Công việc, Ghi nhanh, Tệp đính kèm) để rỗng `[]`.
2. [`apartments.template.csv`](apartments.template.csv): File bảng mẫu (CSV UTF-8) để nhập hàng loạt căn hộ bằng Excel / Google Sheets (tùy chọn gắn đường dẫn vào `building.apartments_csv_file` hoặc truyền qua tham số `--apartments-csv`).
3. [`../backend/scripts/apply-real-template.ts`](../backend/scripts/apply-real-template.ts): Công cụ kiểm tra ràng buộc dữ liệu (validate) và chuyển file template thành `state.json` (cho Local Test Backend) và `workspace_snapshot` (`schemaVersion: 2`).

---

## Hướng dẫn điền từng phần

### 1. `workspace` & `initial_user` (User Admin kiêm thành viên BQT)

- `workspace.name`: Tên chung cư hiển thị toàn workspace (`1..120` ký tự).
- `initial_user`:
  - `email`, `password` (`6..128` ký tự), `display_name` (`1..120` ký tự), `phone`, `apartment_code` (để `""` nếu không gắn căn hộ).
  - `role`: `"owner"` (tài khoản khởi tạo duy nhất trong RBAC để có đủ quyền quản trị cao nhất: mời/gán vai trò `admin`, sửa hồ sơ chung cư, backup/restore).
  - `is_system_admin`: `true` (bật badge **Admin** và quyền Quản trị hệ thống trên app).
  - `board_position`: Chọn một trong `"Thành viên"` | `"Phó ban"` | `"Trưởng ban"` (mặc định `"Thành viên"` để đúng vai trò **Admin kiêm thành viên Ban quản trị**).
  - `sync_to_management_board`: `true` sẽ tự động tạo bản ghi tương ứng trong danh sách Ban quản trị (`management_board_members`) ở màn hình Tòa nhà.

### 2. `building` (Thông tin tòa nhà)

- **`building.profile`**:
  - `name`, `address`, `operator_company` (đơn vị vận hành/BQL), `hotline`, `notes`.
  - *(App đã bỏ trường website trên giao diện, cột `website` trong DB được giữ `null`.)*
- **`building.towers`**: Danh sách từng tòa (ví dụ `"A"`, `"B"`, hoặc `"B1"`, `"B2"`):
  - `code`: Mã tòa `1..10` ký tự, chỉ gồm chữ/số/gạch ngang (`^[A-Za-z0-9-]{1,10}$`).
  - `service_floors`: Số tầng dịch vụ. **Quy tắc đánh số tầng ở**: bắt đầu từ `service_floors + 1` (ví dụ `service_floors = 1`, `apartment_floors = 15` -> tạo các tầng từ **Tầng 2** đến **Tầng 16**).
  - `apartment_floors`: Số tầng căn hộ (`0..99`).
  - `total_floors`: Tổng số tầng nổi (nếu để `null`, công cụ tự tính `service_floors + apartment_floors`).
  - `basement_floors`: Số tầng hầm (`0..20`).
  - `apartments_per_floor`: Số căn hộ mỗi tầng = số trục căn hộ (`0..99`).
  - `residential_area_sqm`, `service_area_sqm`, `rented_service_area_sqm` (phải `<= service_area_sqm`), `community_area_sqm`.
  - `community_room_status`: `"free"` | `"rented"` | `"scheduled"` (nếu cho thuê hoặc đặt lịch thì điền thêm các trường `community_*` tương ứng).
- **`building.apartment_stacks`**: Thông số mẫu từng trục (`1..apartments_per_floor`) của mỗi tòa:
  - `tower_code`, `stack_number`, `apartment_type` (vd `1BR`, `2BR`, `3BR`, `Studio`), `bathroom_count` (`0..20`), `area_sqm`, `notes`.
- **`building.apartments`** hoặc **`apartments.template.csv`**:
  - Những căn hộ trong lưới `apartment_floors × apartments_per_floor` nếu không khai báo chi tiết sẽ được tự tạo mặc định `status = "not_handed_over"` và kế thừa thông số từ `apartment_stacks`.
  - Định dạng `apartment_code`: `<floor_number><2-chữ-số-căn>-<MÃ_TÒA>` (ví dụ tầng 2 trục 1 tòa A -> `201-A`, tầng 10 trục 12 tòa B1 -> `1012-B1`).
  - Giá trị `status` hợp lệ:
    - `not_handed_over`: Chưa bàn giao
    - `owner_occupied`: Chủ hộ đang ở (**bắt buộc** có `contact_name` và `contact_phone`)
    - `rented`: Đang cho thuê (**bắt buộc** có `contact_name` và `contact_phone`, thêm `tenant_name`, `tenant_phone`, `tenant_email` nếu có)
    - `vacant`: Đã bàn giao, đang trống
    - `unknown`: Chưa rõ trạng thái
  - `handover_date` dùng định dạng `YYYY-MM-DD`.
  - Nếu nhập bằng CSV/Excel: điền đường dẫn vào `building.apartments_csv_file` (ví dụ `"apartments.template.csv"`) hoặc truyền `--apartments-csv`.

### 3. `finance` (Tài chính — chỉ khởi tạo tên 3 quỹ)

Khởi tạo sẵn đúng 3 quỹ chuẩn của hệ thống (`opening_balance = 0`, lịch sử/hạn mức/khoản chi/giao dịch = `[]`):
1. `operation` — **Quỹ Hoạt động**
2. `maintenance` — **Quỹ bảo trì**
3. `board` — **Quỹ Ban quản trị**

*(Lưu ý schema: bảng `funds` dùng `kind` để phân biệt 3 quỹ và app tự hiển thị 3 tên chuẩn trên; `notes` lưu mô tả tương ứng.)*

### 4. `operations` (Quản trị — để data rỗng)

Toàn bộ danh sách trong `operations` (`technical_systems`, `assets`, `issues`, `maintenance_records`, `inspections`, `inspection_items`, `tasks`, `quick_capture_drafts`, `attachments`) đều giữ rỗng `[]`.

---

## Kiểm tra & Sinh dữ liệu nạp từ Template

Sau khi copy và điền dữ liệu thực (ví dụ `templates/building-real-data.json`), chạy từ thư mục gốc repo:

```bash
# 1. Đóng gói & chạy kiểm tra template (validate-only)
PATH="$PWD/.tooling/bin:$PATH" ./.tooling/bin/node backend/node_modules/esbuild/bin/esbuild backend/scripts/apply-real-template.ts --bundle --platform=node --format=esm --outfile=backend/.test-dist/apply-real-template.mjs
./.tooling/bin/node backend/.test-dist/apply-real-template.mjs --input templates/building-real-data.json

# 2. (Tuỳ chọn) Xuất ra snapshot v2 và local state.json để chạy với local-server
./.tooling/bin/node backend/.test-dist/apply-real-template.mjs \
  --input templates/building-real-data.json \
  --apartments-csv templates/apartments.template.csv \
  --out-snapshot backend/.tmp/workspace-snapshot.json \
  --out-state backend/.local-test-data/state.json
```
