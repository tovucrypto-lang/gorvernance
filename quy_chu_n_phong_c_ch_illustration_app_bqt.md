# Quy chuẩn Phong cách Illustration — Ứng dụng Quản trị Chung cư (Ban quản trị)

## 1. Triết lý & Định hướng phong cách

Hệ thống Illustration của ứng dụng Ban quản trị (BQT) chung cư được xây dựng theo phong cách **Architectural Soft 3D-Lite & Layered Paper** (Khối kiến trúc mềm tối giản kết hợp lớp giấy và kính mờ), lấy cảm hứng từ cấu trúc tinh gọn nhưng được tinh chỉnh để đạt sự **minh bạch – tin cậy – nghiêm túc**.

* **Tư duy Object-centric (Lấy vật thể làm trung tâm):** Chỉ minh họa vật thể, tài liệu, biểu tượng nghiệp vụ thực tế, sự kiện và có thể là cảm xúc. **Không vẽ nhân vật hoạt hình.**
* **Kỹ thuật Mini UI-Snippet:** sử dụng các thẻ giao diện thu nhỏ đặt nghiêng nhẹ kết hợp 1–2 vật thể 3D-Lite để truyền tải giá trị sản phẩm trực quan trong 2 giây.

---

## 2. Quy chuẩn thị giác (Visual Specifications)

### A. Góc nhìn & Bố cục (Perspective & Composition)
* **Góc nhìn:** Chính diện (*Frontal*) hoặc nghiêng nhẹ `10°–15°` (*Slight 3/4 Tilt*). Không dùng phối cảnh méo hoặc Isometric quá phức tạp.
* **Số lượng vật thể:** Tối đa **2–3 lớp vật thể** trong một khung hình để đảm bảo độ rõ nét khi thu nhỏ trên màn hình di động.
* **Khoảng thở (Safe Area):** Luôn giữ lề trống tối thiểu `15%` xung quanh vật thể chính trong khung vuông (`1:1`).

### B. Chất liệu & Ánh sáng (Material & Lighting)
* **Chất liệu chính:** Phối hợp 3 chất liệu đồng nhất:
  * **Crisp Paper:** Bề mặt giấy mỹ thuật trắng mịn cho các lớp hồ sơ, tờ trình, biên bản.
  * **Matte Clay:** Bề mặt nhám mịn cao cấp cho khay thư mục, khối vật thể và các biểu tượng hành động.
  * **Frosted Glass:** Kính mờ trong suốt nhẹ (có viền sáng mảnh) dùng cho huy hiệu trạng thái, kính lúp, khung bảo vệ.
* **Ánh sáng:** Nguồn sáng studio mềm đồng nhất từ góc **trên – bên trái (Top-Left)**, tạo bóng đổ khuếch tán dịu xuống nền (`rgba(15, 76, 129, 0.12)`).

### C. Bảng màu & Tỷ lệ phối màu
* **70% Trung tính sáng (Hình khối chính):**
  * Nền chuẩn: `#FFFFFF` (`bg-canvas`) hoặc nền trong suốt.
  * Giấy & Vật thể sáng: `##F6F7F9` (`bg-surface`), Xám xanh rất nhạt `#EBF3FA`, Xám bạc `#CBD5E1`.
* **20% Màu chủ đạo (Điểm neo hành động):**
  * Xanh dương chủ đạo: **`#076AF5`** (nổi bật, hiện đại, rõ ràng trên nền kính mờ) hoặc các mầu được định nghĩa riêng
* **10% Màu ngữ nghĩa (Trạng thái nghiệp vụ):**
  * Thành công: `#15803D` (Xanh lá)
  * Cảnh báo / Chờ xử lý: `#D97706` (Cam hổ phách)
  * Khẩn cấp: `#DC2626` (Đỏ san hô)
  * Biểu quyết / Quản trị: `#6D28D9` (Tím)

### D. Hệ kích thước chuẩn (Asset Scales)
| Nhóm sử dụng | Kích thước hiển thị | Định dạng xuất file |
| :--- | :--- | :--- |
| **Feature Spot Icon** (Đầu Bottom Sheet / Modal) | `48×48px` – `64×64px` | `PNG/WebP @3x` (nền trong suốt) |
| **Upload Zone / Action Card** | `88×88px` – `104×104px` | `PNG/WebP @3x` |
| **Empty State & Feedback** | `120×120px` – `160×160px` | `PNG/WebP @3x` |
| **Hero / Onboarding (Mini UI-Snippet)** | `260×200px` – `300×240px` | `Figma Auto Layout` + `PNG @3x` |

---

## 3. Quy tắc Nên & Không nên (Do's & Don'ts)

* **Nên:**
  * Giữ đồng nhất góc nghiêng (`~12°`) và hướng sáng Top-Left trên toàn bộ thư viện.
  * Dùng chế độ hòa trộn `Multiply` (hoặc tách nền sạch) khi đặt lên nền `#FFFFFF` để giữ độ trong của bóng đổ.
  * Sử dụng màu `#076AF5` cho các biểu tượng mang tính hành động (Upload, Tìm kiếm, Xác thực) và màu Semantic cho các trạng thái phản hồi.
* **Không nên:**
  * Không dùng nét viền đen dày (*thick black stroke*).
  * Không vẽ nhân vật, khuôn mặt, hoặc biểu cảm nhí nhảnh (tránh làm giảm tính tin cậy pháp lý).
  * Không sử dụng phông nền bầu trời, màu kẹo ngọt bão hòa cao hoặc chèn chữ quá nhỏ bên trong hình minh họa.

---

## 4. Bộ Prompt chuẩn hóa (AI Generation Template)

Sử dụng công thức prompt cố định dưới đây để tạo thêm các hình minh họa mới mà vẫn giữ đồng nhất 100% phong cách:

```text
Minimalist 3D-lite UI illustration of [MÔ TẢ VẬT THỂ CHÍNH], architectural soft 3D style, slight 12-degree tilt.
Materials: matte clay, crisp white paper (#FFFFFF) with subtle light blue lines (#EBF3FA), cool silver-gray base (#CBD5E1), and translucent frosted glass badge accent.
Primary accent color: vibrant trust blue (#076AF5) [HOẶC THAY BẰNG MÀU SEMANTIC: #15803D / #D97706 / #DC2626].
Lighting: soft studio lighting from top-left, gentle diffused shadow, clean solid off-white background (#F6F7F9).
Composition: centered, generous whitespace, object-centric, no human characters, no faces, no thick black outlines, no text, high-end fintech & property management app aesthetic.
```