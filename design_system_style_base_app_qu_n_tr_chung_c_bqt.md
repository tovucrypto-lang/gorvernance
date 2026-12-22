# NOVAT-X Design System Style Base — Ứng dụng Quản trị Chung cư (Ban quản trị)

## Tổng quan định hướng
* **Tên sản phẩm:** **NOVAT-X** (`BqtTheme.brand.appName`) — Nền tảng Quản trị Chung cư minh bạch dành cho Ban quản trị (BQT).
* **Nhận diện & App Icon (`BrandTokens.kt` & `BqtBrandLogo.kt`):**
  * **Master Logo 2.5D:** `Logo/novatx-logo-25d.svg` (cấu trúc 3 khối khiên–tháp chuyển sắc Trust Blue `#032D75` → `#076AF5` → `#63AAFF`, độ dày nổi 2.5D + bóng đổ mềm + viền vát sáng, đồng nhất 100% với màn hình Splash).
  * **Android Adaptive Icon:** `res/mipmap-anydpi-v26/ic_launcher.xml` & `ic_launcher_round.xml` (nền gradient `#F8FAFF → #FFFFFF → #E8F1FF`, foreground 2.5D `mipmap-*/ic_launcher_foreground.png` nằm gọn trong vùng an toàn `66/108dp`, kèm Play Store `Logo/android/novatx-playstore-512.png`).
  * **iOS AppIcon:** `Logo/ios/AppIcon.appiconset/` (đầy đủ kích thước `40px` → `1024px` RGB không kênh alpha + `Contents.json` sẵn sàng kéo vào Xcode).
* **Đối tượng sử dụng:** Thành viên Ban quản trị (BQT) chung cư (đại diện cư dân, độ tuổi 35–65, làm việc kiêm nhiệm).
* **Tác vụ cốt lõi:** Giám sát quỹ bảo trì & thu chi, phê duyệt tờ trình/hợp đồng, biểu quyết nghị quyết BQT, theo dõi tiến độ xử lý sự cố từ Ban quản lý (BQL).
* **Công thức thiết kế:** **70% theo hướng app Jomo** (cấu trúc vận hành rõ ràng, KPI 3 cột, phân loại trạng thái bằng màu sắc, danh sách đóng/mở) + **30% theo hướng app Atoms** (khoảng thở rộng rãi, dễ đọc, điều hướng nổi tinh gọn).
* **Tiêu chuẩn tiếp cận:** WCAG AA/AAA (tương phản cao, cỡ chữ thân thiện với người trung niên, số liệu thẳng hàng tuyệt đối).

---

## 1. Color Tokens (Hệ thống màu sắc)

Hệ màu được tổ chức theo **Semantic Tokens** để dễ quản lý trong Figma Variables và mở rộng Dark Mode.

### A. Brand & Interactive (Thương hiệu & Hành động)
| Token | Hex | Vai trò & Ứng dụng trong App BQT |
| :--- | :--- | :--- |
| `brand-primary` | `#0F4C81` | Màu thương hiệu chính (Deep Trust Blue): Active tab, biểu đồ chính, link, thanh tiến độ biểu quyết. |
| `brand-primary-hover` | `#0B3961` | Trạng thái nhấn (Pressed) của nút/link thương hiệu. |
| `brand-primary-subtle` | `#EBF3FA` | Nền nhấn nhẹ cho thẻ đang chọn, nền icon thương hiệu, vùng highlight thông báo. |
| `action-primary-bg` | `#111827` | Nền nút CTA chính (`Phê duyệt`, `Tạo biểu quyết`, `Xác nhận`) — tương phản tối đa chuẩn AAA. |
| `action-primary-pressed` | `#1F2937` | Trạng thái nhấn của nút CTA chính. |
| `action-secondary-bg` | `#F3F4F6` | Nền nút phụ (`Hủy`, `Xem chi tiết`, `Tải PDF`, nút đóng `×`). |
| `action-disabled-bg` | `#E5E7EB` | Nền nút hoặc ô nhập liệu ở trạng thái vô hiệu hóa. |

### B. Surfaces & Borders (Nền & Đường viền)
| Token | Hex | Vai trò & Ứng dụng |
| :--- | :--- | :--- |
| `bg-canvas` | `#F6F7F9` | Nền tổng thể ứng dụng (Cool Off-White), dịu mắt khi đọc báo cáo thu chi dài. |
| `bg-surface` | `#FFFFFF` | Nền thẻ KPI, thẻ tờ trình, thẻ phản ánh, Bottom Sheet, Floating Bottom Nav. |
| `bg-surface-subtle` | `#F9FAFB` | Nền các khối con lồng bên trong thẻ (bảng tóm tắt hạng mục duyệt chi, ô input mặc định). |
| `bg-segmented` | `#EBEEF2` | Nền thanh Segmented Control (`Chờ duyệt / Đã duyệt`, `Thu / Chi`). |
| `border-default` | `#E5E7EB` | Viền 1px tách lớp cho mọi thẻ trắng trên nền `#F6F7F9`. |
| `border-strong` | `#D1D5DB` | Đường kẻ chia danh sách (Divider) rõ hơn, viền ô nhập liệu mặc định. |
| `border-focus` | `#0F4C81` | Viền ô nhập liệu khi đang gõ (Active/Focus state). |
| `border-dashed` | `#CBD5E1` | Viền nét đứt cho vùng tải lên tài liệu (Biên bản họp, Hóa đơn) hoặc thẻ trống (Empty state). |
| `overlay-scrim` | `rgba(17, 24, 39, 0.55)` | Lớp phủ làm mờ nền khi mở Action Sheet `+ Tạo mới` hoặc hộp thoại xác nhận duyệt chi. |

### C. Text & Icons (Chữ & Biểu tượng)
| Token | Hex | Độ tương phản (trên `#FFF`) | Vai trò & Ứng dụng |
| :--- | :--- | :--- | :--- |
| `text-primary` | `#111827` | `17.4 : 1` (AAA) | Tiêu đề, số tiền VNĐ, nội dung chính của tờ trình/nghị quyết. |
| `text-secondary` | `#4B5563` | `7.5 : 1` (AAA) | Nhãn phụ, mô tả chi tiết, thời gian, tên người gửi/đơn vị thi công. |
| `text-tertiary` | `#6B7280` | `5.0 : 1` (AA) | Placeholder ô nhập liệu, chú thích trục biểu đồ, icon không hoạt động. |
| `text-disabled` | `#9CA3AF` | — | Chữ trên nút bị khóa, mục đã đóng. |
| `text-inverse` | `#FFFFFF` | — | Chữ trên nút đen CTA, nút màu thương hiệu, huy hiệu trạng thái đậm. |

### D. Semantic & Status (Trạng thái & Phân loại nghiệp vụ)
| Nhóm trạng thái | Solid (Text/Icon) | Subtle (Background) | Border | Ứng dụng nghiệp vụ BQT |
| :--- | :--- | :--- | :--- | :--- |
| **Success (Tích cực)** | `#15803D` | `#DCFCE7` | `#BBF7D0` | Đã duyệt, Đã nghiệm thu, Khoản thu, Tỷ lệ đồng thuận đạt. |
| **Warning (Chờ xử lý)** | `#B45309` | `#FEF3C7` | `#FDE68A` | Chờ BQT duyệt, Sắp đến hạn hợp đồng, Cần bổ sung hồ sơ. |
| **Danger (Khẩn cấp)** | `#B91C1C` | `#FEE2E2` | `#FECACA` | Sự cố khẩn (PCCC, thang máy, mất điện), Từ chối, Quá hạn, Khoản chi vượt dự toán. |
| **Info (Đang vận hành)** | `#1D4ED8` | `#DBEAFE` | `#BFDBFE` | BQL đang xử lý, Đang thi công, Thông báo cư dân. |
| **Governance (Biểu quyết)** | `#6D28D9` | `#EDE9FE` | `#DDD6FE` | Phiên biểu quyết BQT, Nghị quyết mới, Cuộc họp định kỳ. |

### E. Data Visualization (Biểu đồ Tài chính & Quỹ bảo trì)
* `chart-fund-primary`: `#0F4C81` (Tổng quỹ bảo trì / Ngân sách)
* `chart-income`: `#16A34A` (Dòng tiền thu phí quản lý / gửi xe)
* `chart-expense`: `#EA580C` (Dòng tiền chi vận hành / sửa chữa)
* `chart-track`: `#E5E7EB` (Nền thanh tiến độ / cột mốc so sánh)

---

## 2. Typography Scale (Inter Font Family)

* **Font Family:** `'Inter', -apple-system, BlinkMacSystemFont, sans-serif`
* **Quy tắc số liệu bắt buộc:** Bật `font-variant-numeric: tabular-nums lining-nums` (Figma: *Type details → Numbers → Tabular lining*) cho toàn bộ số tiền (`1.250.000.000 ₫`), mã căn hộ (`A-1204`), tỷ lệ phần trăm (`85%`) và ngày giờ.
* **Quy tắc dễ đọc:** Cỡ chữ nội dung tiêu chuẩn là **`15px`**, hạn chế sử dụng chữ nhỏ hơn `12px`.

| Token | Size | Line Height | Weight | Letter Spacing | Ứng dụng trong App BQT |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `display-kpi` | `32px` | `40px` (1.25) | `700` (Bold) | `-0.03em` | Số dư Quỹ bảo trì (Hero Metric), tổng ngân sách trên Dashboard. |
| `heading-page` | `24px` | `32px` (1.33) | `700` (Bold) | `-0.025em` | Tiêu đề trang chính (`Tổng quan`, `Phê duyệt`, `Tài chính`). |
| `heading-section` | `20px` | `28px` (1.40) | `600` (SemiBold) | `-0.02em` | Tiêu đề Bottom Sheet, Modal xác nhận, tiêu đề tờ trình chi tiết. |
| `title-card` | `17px` | `24px` (1.41) | `600` (SemiBold) | `-0.015em` | Tiêu đề thẻ công việc, tên hạng mục duyệt chi, số KPI trong thẻ 3 cột. |
| `title-group` | `15px` | `20px` (1.33) | `600` (SemiBold) | `-0.01em` | Tiêu đề nhóm đóng/mở (`Chờ duyệt (4)`, `Đang thi công`), nhãn ô Input. |
| `body-lg` | `16px` | `24px` (1.50) | `400` (Regular) | `-0.01em` | Văn bản đọc dài (Nội dung nghị quyết, chi tiết phản ánh cư dân), chữ trong ô Input. |
| `body-md` | `15px` | `22px` (1.47) | `400` (Regular) | `-0.005em` | **Body mặc định:** Mô tả ngắn trên thẻ, dòng danh sách, nội dung thông báo. |
| `body-sm` | `13px` | `18px` (1.38) | `400` (Regular) | `0em` | Siêu dữ liệu phụ (Ngày tạo, mã hồ sơ `#TT-2026-08`, tên BQL phụ trách). |
| `label-btn` | `15px` | `20px` (1.33) | `600` (SemiBold) | `-0.005em` | Chữ trên nút bấm (`Phê duyệt`, `Từ chối`, `+ Tạo mới`), tab Segmented Control. |
| `label-badge` | `12px` | `16px` (1.33) | `600` (SemiBold) | `0.01em` | Status Pill (`Khẩn cấp`, `Chờ duyệt`, `Đã ký`), nhãn phân loại. |
| `caption-nav` | `11px` | `14px` (1.27) | `500` (Medium) | `0.01em` | Nhãn dưới Floating Bottom Navigation (`Tổng quan`, `Phê duyệt`, `Tài chính`, `Vận hành`). |

---

## 3. Spacing & Layout System (Base 4px Grid)

### A. Spacing Tokens
| Token | Value | Ứng dụng tiêu chuẩn |
| :--- | :--- | :--- |
| `space-1` | `4px` | Khoảng cách giữa icon và nhãn trong Bottom Nav; khoảng cách dòng tiêu đề chính và mã hồ sơ ngay dưới. |
| `space-2` | `8px` | Khoảng cách giữa các Status Pill; khoảng cách giữa icon và chữ trong nút bấm; padding dọc của Badge. |
| `space-3` | `12px` | Khoảng cách giữa các thẻ danh sách trong chế độ `Compact View`; khoảng cách giữa nhãn Input và ô Input. |
| `space-4` | `16px` | **Screen Horizontal Margin** (lề trái/phải màn hình); padding trong của thẻ tiêu chuẩn; khoảng cách giữa các cột trong lưới KPI. |
| `space-5` | `20px` | Padding trong của thẻ Hero KPI, thẻ biểu quyết lớn và lề ngang của Bottom Sheet. |
| `space-6` | `24px` | **Section Gap** (khoảng cách giữa các phân khu chính trên màn hình, giữa các nhóm Collapsible). |
| `space-8` | `32px` | Khoảng cách trên cùng của Bottom Sheet trước nút CTA chốt dưới đáy; khoảng trống phân tách vùng nguy hiểm (Danger Zone). |

### B. Quy chuẩn kích thước & Vùng chạm (Mobile Ergonomics)
* **Touch Target tối thiểu:** `44px × 44px` (khuyến nghị `48px` cho nút CTA chính và hàng danh sách có thể bấm).
* **Chiều cao nút CTA chính:** `48px` (Full-width hoặc cặp nút 50/50 như `Từ chối` / `Phê duyệt`).
* **Chiều cao ô Input:** `48px`, padding ngang `16px`.
* **Floating Bottom Navigation:**
  * Cách lề trái/phải: `16px`; cách đáy (trên Safe Area): `12px`.
  * Chiều cao: `64px`; padding nội bộ: `6px`.
  * Vùng mục đang chọn (Active pill): Bo tròn `9999px`, nền `brand-primary-subtle` (`#EBF3FA`) hoặc `action-secondary-bg` (`#F3F4F6`).

---

## 4. Border Radius, Strokes & Elevation

### A. Border Radius Tokens
| Token | Value | Ứng dụng thực tế |
| :--- | :--- | :--- |
| `radius-xs` | `4px` | Cột biểu đồ (Bar chart), hộp kiểm (Checkbox), thanh tiến độ nhỏ. |
| `radius-sm` | `8px` | Nút bấm kích thước nhỏ (Small button trong thẻ), thẻ đính kèm file PDF/Ảnh. |
| `radius-md` | `12px` | Ô nhập liệu (Input), nút CTA dạng chữ nhật bo góc, thẻ con bên trong Bottom Sheet, ô trong Action Sheet. |
| `radius-lg` | `16px` | **Thẻ tiêu chuẩn:** Thẻ tờ trình, thẻ sự cố (Compact View), thẻ thông báo, thẻ Dashed Placeholder. |
| `radius-xl` | `20px` | Thẻ Hero KPI (Quỹ bảo trì), thẻ biểu quyết (Default View), góc trên của Bottom Sheet (`20px 20px 0 0`). |
| `radius-full` | `9999px` | Status Pills (`Chờ duyệt`), Filter Chips, Segmented Control, Toggle Switch, Floating Bottom Nav, Avatar. |

### B. Stroke & Border Rules
* **Card Stroke:** `1px solid #E5E7EB` (luôn đi kèm với nền `#FFFFFF` trên canvas `#F6F7F9`).
* **Input Focus Stroke:** `1.5px solid #0F4C81` + vòng sáng nhẹ `0 0 0 3px rgba(15, 76, 129, 0.12)`.
* **Empty / Upload Zone Stroke:** `1.5px dashed #CBD5E1`.

### C. Elevation (Đổ bóng nhẹ, sạch)
* **`shadow-card` (Thẻ nội dung & KPI):** `0px 2px 8px rgba(17, 24, 39, 0.04)`
* **`shadow-floating` (Floating Bottom Nav, Dropdown):** `0px 8px 24px rgba(17, 24, 39, 0.08)`
* **`shadow-sheet` (Bottom Sheet / Modal):** `0px -4px 24px rgba(17, 24, 39, 0.10)`

---

## 5. CSS Variables (Bàn giao Dev / Import Tokens)

```css
:root {
  /* Brand & Actions */
  --brand-primary: #0F4C81;
  --brand-primary-hover: #0B3961;
  --brand-primary-subtle: #EBF3FA;
  --action-primary-bg: #111827;
  --action-primary-pressed: #1F2937;
  --action-secondary-bg: #F3F4F6;
  --action-disabled-bg: #E5E7EB;

  /* Surfaces & Borders */
  --bg-canvas: #F6F7F9;
  --bg-surface: #FFFFFF;
  --bg-surface-subtle: #F9FAFB;
  --bg-segmented: #EBEEF2;
  --border-default: #E5E7EB;
  --border-strong: #D1D5DB;
  --border-focus: #0F4C81;
  --border-dashed: #CBD5E1;
  --overlay-scrim: rgba(17, 24, 39, 0.55);

  /* Text */
  --text-primary: #111827;
  --text-secondary: #4B5563;
  --text-tertiary: #6B7280;
  --text-disabled: #9CA3AF;
  --text-inverse: #FFFFFF;

  /* Semantic */
  --status-success: #15803D;
  --status-success-bg: #DCFCE7;
  --status-success-border: #BBF7D0;

  --status-warning: #B45309;
  --status-warning-bg: #FEF3C7;
  --status-warning-border: #FDE68A;

  --status-danger: #B91C1C;
  --status-danger-bg: #FEE2E2;
  --status-danger-border: #FECACA;

  --status-info: #1D4ED8;
  --status-info-bg: #DBEAFE;
  --status-info-border: #BFDBFE;

  --status-governance: #6D28D9;
  --status-governance-bg: #EDE9FE;
  --status-governance-border: #DDD6FE;

  /* Data Visualization */
  --chart-fund-primary: #0F4C81;
  --chart-income: #16A34A;
  --chart-expense: #EA580C;
  --chart-track: #E5E7EB;

  /* Typography */
  --font-sans: 'Inter', -apple-system, BlinkMacSystemFont, sans-serif;

  /* Spacing */
  --space-1: 4px;
  --space-2: 8px;
  --space-3: 12px;
  --space-4: 16px;
  --space-5: 20px;
  --space-6: 24px;
  --space-8: 32px;

  /* Radius */
  --radius-xs: 6px;
  --radius-sm: 8px;
  --radius-md: 12px;
  --radius-lg: 16px;
  --radius-xl: 20px;
  --radius-full: 9999px;

  /* Elevation */
  --shadow-card: 0px 2px 8px rgba(17, 24, 39, 0.04);
  --shadow-floating: 0px 8px 24px rgba(17, 24, 39, 0.08);
  --shadow-sheet: 0px -4px 24px rgba(17, 24, 39, 0.10);
}
```