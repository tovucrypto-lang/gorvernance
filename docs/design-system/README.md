# NOVAT-X Design System

Tài liệu đặc tả và triển khai Design System cho sản phẩm **NOVAT-X** (ứng dụng Quản trị Chung cư dành cho Ban quản trị), xây dựng dựa trên spec gốc `design_system_style_base_app_qu_n_tr_chung_c_bqt.md` theo 4 tầng: **Brand & Design Tokens → Style → Component Library → Pattern Library**.

---

## 1. Phân tích & Đánh giá Spec Gốc

### Điểm mạnh đã giữ nguyên 100%
- **Đúng chân dung người dùng (BQT 35–65 tuổi, kiêm nhiệm):** Base body `15sp`, số liệu `tabular-nums lining-nums`, cỡ chữ nhỏ nhất `captionNav` & `labelBadge = 12sp Regular` (`font-weight: 400`), `displayKpi` / `headingPage` / `headingSection` dùng `Medium` (`font-weight: 500`), chạm tối thiểu `44dp` (`48dp` cho CTA & `56dp` cho input).
- **Bộ Icon đồng nhất phong cách Basil / Iconicool (`BqtIcons`):** 42 icon chuẩn lưới `24×24dp`, bo tròn hữu cơ với 2 variant **Line** (`stroke 1.5dp`, `Round` cap/join) và **Solid** (tự động chuyển Solid cho tab đang chọn trên `BqtFloatingBottomNavBar`), bao gồm cả nhóm thao tác (`Delete`, ...) và nhóm kỹ thuật toà nhà / tiện ích (PCCC, cấp/thoát nước, điện, chiếu sáng, chống sét, chống ngập, xe thu gom rác, thang máy, thông gió, camera, Car Parking, cáp viễn thông, internet, âm thanh, cây xanh, phòng cộng đồng, khu dịch vụ).
- **Màu chủ đạo mới (`#076AF5` Electric Blue):** Dùng thống nhất cho Brand navigation, focus ring (`1.5dp`), biểu đồ và **nút chính** (`BqtPrimaryButton` nền gradient nhẹ từ phải sang trái `#2882FE → #076AF5`, chữ trắng `#FFFFFF`).
- **Nút thứ cấp dạng Stroke & Bo góc Full (`radius.fullShape`):** Toàn bộ nút trong thư viện (`BqtButton`, `BqtSmallActionButton`) dùng bo tròn viên thuốc `full`; nút thứ cấp (`BqtSecondaryButton`) dùng nền trong suốt, viền `1.5dp` và chữ màu `#076AF5`.
- **Trạng thái, Input, Navigation & Biểu đồ chuẩn hóa:** `Warning` dùng `#F2C354`, `Danger` dùng `#F22A22`, `Chart Expense` dùng `#F37021`, biểu đồ cột hiển thị fill sạch không dùng stroke, `BqtStatusPill` không dùng dot indicator, `BqtFloatingBottomNavBar` dùng icon `24dp` + `12sp` caption, và `BqtTextField` (`56dp` height, label `bodyMd`, placeholder `bodyLg`) có icon xóa nhanh (`clean`) khi focus hoặc đã nhập nội dung.
- **Bộ 5 trạng thái nghiệp vụ đầy đủ:** `Success`, `Warning`, `Danger`, `Info`, `Governance` (kèm 3 sắc độ `solid / subtle / border`).
- **Công thức 70% Jomo + 30% Atoms:** Danh sách nhóm đóng/mở rõ ràng, Hero KPI + lưới 3 cột, kết hợp Floating Bottom Nav viên thuốc tinh gọn.

### Các điểm đã chuẩn hóa & bổ sung khi đưa vào code
1. **Chuẩn hóa Corner Radius & Elevation:** Bỏ `4dp`/`6dp` (`xs`/`xsChip`), thang bo góc bắt đầu từ `sm = 8dp` (`sm / md / lg / xl / full`); bổ sung thêm mức `elevation.raised = 4dp` (`2dp / 4dp / 8dp / 12dp`).
2. **Sẵn sàng Dark Mode:** Bổ sung sẵn `DarkBqtColors` song song `LightBqtColors` thông qua `BqtDesignSystemTheme(darkTheme = ...)`.
3. **Font chữ trên Android:** Thư mục `res/font` chưa nhúng font Inter `.ttf`, do đó `BqtFontFamily` dùng `FontFamily.SansSerif` kèm `fontFeatureSettings = "tnum, lnum"` để bảo đảm số tiền VNĐ và mã căn hộ thẳng hàng tuyệt đối; khi nhúng file font Inter chỉ cần thay duy nhất 1 giá trị tại `TypographyTokens.kt`.
4. **Hài hòa với UI hiện tại (`Theme.kt`):** App hiện tại đang dùng bảng màu Forest Teal (`#1B4D44`) với ~54 điểm hardcode `Color(0x...)` trong `HomeScreen`, `FinanceScreen`, `AdminAndMoreScreens`, `CommonComponents`. Vì vậy Design System mới được đặt độc lập trong `ui/designsystem/` để không gây lệch pha nửa xanh lá – nửa xanh dương trước khi migrate từng màn hình.

---

## 2. Cấu trúc Thư mục Codebase

```text
app/app/src/main/java/com/buildinggovernance/app/ui/designsystem/
├── tokens/
│   ├── BrandTokens.kt        # Tên sản phẩm NOVAT-X, tagline, tỷ lệ safe-zone App Icon
│   ├── ColorTokens.kt        # Brand, Action, Surface, Border, Text, 5 Statuses, Chart, DarkBqtColors
│   ├── TypographyTokens.kt   # 11 role chữ (displayKpi -> captionNav) + .tabular()
│   └── DimensionTokens.kt    # Spacing (4..32dp), Sizes (44/48/64dp), Radius, Strokes, Elevation
├── style/
│   ├── BqtTheme.kt           # CompositionLocal BqtTheme (bao gồm BqtTheme.brand) + BqtDesignSystemTheme
│   └── BqtModifiers.kt       # bqtDashedBorder(), bqtMinTouchTarget()
├── icons/
│   └── BqtIcons.kt           # 42 icon phong cách Basil/Iconicool 24dp (Line 1.5dp & Solid) + BqtIcon()
├── components/
│   ├── BqtBrandLogo.kt       # NovatXLogo25D (Splash 2.5D) & NovatXAppIconBadge + path tokens
│   ├── BqtButtons.kt         # BqtButton (Primary #076AF5 full-pill, Secondary stroke #076AF5, Tonal, Destructive), BqtSmallActionButton
│   ├── BqtBadges.kt          # BqtTone, BqtStatusPill, BqtFilterChip, BqtSegmentedControl
│   ├── BqtCards.kt           # BqtCard (12dp), BqtSubtleBox (12dp), BqtKeyValueRow, BqtDivider, BqtDashedZone + BqtUploadZoneIllustration (Architectural Soft 3D-Lite 88dp)
│   ├── BqtInputs.kt          # BqtTextField (56dp, bodyMd label, bodyLg placeholder, focus #076AF5, clean icon), BqtProgressBar
│   └── BqtNavigation.kt      # BqtFloatingBottomNavBar (64dp pill, 24dp icon, 12sp label), BqtTopOverlayBar
└── patterns/
    └── BqtPatterns.kt        # Hero KPI + 3-col grid, Collapsible Section, Approval Decision, Bottom Sheet Form, Filter Strip
```

---

## 3. Lộ trình Migrate đề xuất

1. **Giai đoạn 1 (Đã hoàn tất):** Xây dựng trọn bộ `tokens`, `style`, `components`, `patterns` và xác nhận biên dịch sạch cùng ứng dụng hiện tại.
2. **Giai đoạn 2:** Chuyển dần `Theme.kt` sang `BqtDesignSystemTheme` (thay thế các `Color(0x...)` hardcode ở `HomeScreen` / `FinanceScreen` / `CommonComponents`), bật `BqtFloatingBottomNavBar` trong `WorkspaceMainShell`.
   (Xem thử trước trực quan toàn bộ Tokens, Components và Patterns tại `index.html` ở thư mục gốc).
3. **Giai đoạn 3 (Tùy chọn):** Nhúng `Inter` font family vào `res/font/`, mở rộng màn hình Biểu quyết/Phê duyệt theo `BqtApprovalDecisionPattern`, và bật Dark Mode switch trong Cài đặt tài khoản.
