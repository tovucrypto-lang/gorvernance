# Building Governance (BQT) Design System

Tài liệu đặc tả và triển khai Design System cho ứng dụng Quản trị Chung cư (Ban quản trị), xây dựng dựa trên spec gốc `design_system_style_base_app_qu_n_tr_chung_c_bqt.md` theo 4 tầng: **Design Tokens → Style → Component Library → Pattern Library**.

---

## 1. Phân tích & Đánh giá Spec Gốc

### Điểm mạnh đã giữ nguyên 100%
- **Đúng chân dung người dùng (BQT 35–65 tuổi, kiêm nhiệm):** Base body `15sp`, số liệu `tabular-nums lining-nums`, chạm tối thiểu `44dp` (`48dp` cho CTA & input), tương phản AAA (`#111827` trên `#FFFFFF` đạt `17.4:1`).
- **Tách biệt Semantic Brand (`#0F4C81`) và Primary Decision CTA (`#111827`):** Nút phê duyệt/biểu quyết giữ tối đa tương phản, màu xanh Trust Blue chỉ định hướng điều hướng, liên kết, tiến độ biểu quyết.
- **Bộ 5 trạng thái nghiệp vụ đầy đủ:** `Success`, `Warning`, `Danger`, `Info`, `Governance` (kèm 3 sắc độ `solid / subtle / border`).
- **Công thức 70% Jomo + 30% Atoms:** Danh sách nhóm đóng/mở rõ ràng, Hero KPI + lưới 3 cột, kết hợp Floating Bottom Nav viên thuốc tinh gọn.

### Các điểm đã chuẩn hóa & bổ sung khi đưa vào code
1. **Thống nhất `radius-xs`:** Spec bảng §4.A ghi `4px` còn CSS §5 ghi `6px`. Codebase tách rõ `radius.xs = 4.dp` (checkbox/bar/progress) và `radius.xsChip = 6.dp` (tag nhỏ).
2. **Sẵn sàng Dark Mode:** Bổ sung sẵn `DarkBqtColors` song song `LightBqtColors` thông qua `BqtDesignSystemTheme(darkTheme = ...)`.
3. **Font chữ trên Android:** Thư mục `res/font` chưa nhúng font Inter `.ttf`, do đó `BqtFontFamily` dùng `FontFamily.SansSerif` kèm `fontFeatureSettings = "tnum, lnum"` để bảo đảm số tiền VNĐ và mã căn hộ thẳng hàng tuyệt đối; khi nhúng file font Inter chỉ cần thay duy nhất 1 giá trị tại `TypographyTokens.kt`.
4. **Hài hòa với UI hiện tại (`Theme.kt`):** App hiện tại đang dùng bảng màu Forest Teal (`#1B4D44`) với ~54 điểm hardcode `Color(0x...)` trong `HomeScreen`, `FinanceScreen`, `AdminAndMoreScreens`, `CommonComponents`. Vì vậy Design System mới được đặt độc lập trong `ui/designsystem/` để không gây lệch pha nửa xanh lá – nửa xanh dương trước khi migrate từng màn hình.

---

## 2. Cấu trúc Thư mục Codebase

```text
app/app/src/main/java/com/buildinggovernance/app/ui/designsystem/
├── tokens/
│   ├── ColorTokens.kt        # Brand, Action, Surface, Border, Text, 5 Statuses, Chart, DarkBqtColors
│   ├── TypographyTokens.kt   # 11 role chữ (displayKpi -> captionNav) + .tabular()
│   └── DimensionTokens.kt    # Spacing (4..32dp), Sizes (44/48/64dp), Radius, Strokes, Elevation
├── style/
│   ├── BqtTheme.kt           # CompositionLocal BqtTheme + BqtDesignSystemTheme (Material 3 bridge)
│   └── BqtModifiers.kt       # bqtDashedBorder(), bqtMinTouchTarget()
├── components/
│   ├── BqtButtons.kt         # BqtButton (5 variants), BqtPrimaryButton, BqtSecondaryButton, BqtSmallActionButton
│   ├── BqtBadges.kt          # BqtTone, BqtStatusPill, BqtFilterChip, BqtSegmentedControl
│   ├── BqtCards.kt           # BqtCard, BqtSubtleBox, BqtKeyValueRow, BqtDivider, BqtDashedZone
│   ├── BqtInputs.kt          # BqtTextField (48dp, focus #0F4C81), BqtProgressBar
│   └── BqtNavigation.kt      # BqtFloatingBottomNavBar (64dp pill), BqtTopOverlayBar
└── patterns/
    └── BqtPatterns.kt        # Hero KPI + 3-col grid, Collapsible Section, Approval Decision, Bottom Sheet Form, Filter Strip
```

---

## 3. Lộ trình Migrate đề xuất

1. **Giai đoạn 1 (Đã hoàn tất):** Xây dựng trọn bộ `tokens`, `style`, `components`, `patterns` và xác nhận biên dịch sạch cùng ứng dụng hiện tại.
2. **Giai đoạn 2:** Chuyển dần `Theme.kt` sang `BqtDesignSystemTheme` (thay thế các `Color(0x...)` hardcode ở `HomeScreen` / `FinanceScreen` / `CommonComponents`), bật `BqtFloatingBottomNavBar` trong `WorkspaceMainShell`.
3. **Giai đoạn 3 (Tùy chọn):** Nhúng `Inter` font family vào `res/font/`, mở rộng màn hình Biểu quyết/Phê duyệt theo `BqtApprovalDecisionPattern`, và bật Dark Mode switch trong Cài đặt tài khoản.
