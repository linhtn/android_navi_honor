# Đặc tả Nghiệp vụ (BA Specification) — Band6 Maps Sync (v2.1)

> **Phiên bản:** 2.1 (Đồng bộ thông báo Google Maps gọn nhẹ — **0đ chi phí API/server**, sẵn sàng phát hành công khai)  
> **Ngày lập:** 2026-12-19  
> **Phạm vi:** Ứng dụng Android (Kotlin Native + Jetpack Compose) — lắng nghe thông báo dẫn đường từ **Google Maps** trên điện thoại, lọc chống spam và bắn thông báo gọn sang **HONOR Band 6** qua Huawei/Honor Health.  
> **Vai trò của bản đồ kéo/rê:** Thành phần **Mô phỏng Google Maps** trên Prototype để trực quan hóa quá trình xe di chuyển / rẽ / lệch tuyến phát sinh `RawMapNotification` đẩy sang Band 6.  
> **Tham chiếu hiện trạng workspace:** `d:\Work\My\Android` chưa có mã nguồn sản phẩm Android.

---

## 1. Phạm vi & Kiến trúc (v2.1 — Đồng bộ Thông báo, 0đ, Công khai)

```text
[Google Maps trên điện thoại]  (người dùng mở app Google Maps bình thường)
        │  FLAG_ONGOING_EVENT (EXTRA_TITLE, EXTRA_TEXT, EXTRA_SUB_TEXT, largeIcon)
        ▼
[NotificationListenerService]  ◄── Quyền: Notification Access (xử lý 100% cục bộ trên máy)
        │
        ▼
[GoogleMapsParser]
  • Tầng 1: Bóc tách chuỗi TV/EN (rẽ trái/phải, vòng xuyến, quay đầu, sai đường, đích đến)
  • Tầng 2: Fallback largeIcon hash khi text không ghi hướng rẽ
        │
        ▼
[NavigationThrottleEngine]     ◄── Lọc chống spam theo mốc 500/200/100/50/20m & cooldown
        │
        ▼
[Band6Formatter]               ◄── Chuẩn hóa độ dài, kiểu mũi tên, bỏ dấu TV (tùy chọn)
        │
        ▼
[NotificationEmitter]          ◄── cancel(oldId) → delay 150ms → notify(newId), non-ongoing
        │
        ▼
[Huawei Health / Honor Health] ◄── Bật Band6 Maps Sync, TẮT Google Maps gốc
        │  Bluetooth LE (kênh thông báo chuẩn)
        ▼
[HONOR Band 6 (194 × 368 px)]  ◄── Sáng màn hình, rung mặc định, lưu tối đa 10 tin FIFO
```

### 1.1 Phát hành công khai (0đ API / server) & Tuân thủ Google Play
- **Không cần SDK bản đồ, không cần thuê VPS OSRM, 0đ chi phí API** dù có nhiều người dùng.
- **Chính sách Google Play (`NotificationListenerService`):**
  - Mọi xử lý thông báo diễn ra **100% cục bộ trên điện thoại** (không thu thập, không gửi/lưu thông báo lên máy chủ).
  - Chỉ đọc duy nhất gói `com.google.android.apps.maps`.
  - Hiển thị màn hình giải thích rõ ràng (Prominent Disclosure) và kèm Chính sách quyền riêng tư (Privacy Policy) trước khi xin quyền.

### 1.2 Ràng buộc phần cứng thực tế của HONOR Band 6
| Ràng buộc | Mô tả | Phương án xử lý |
|---|---|---|
| LiteOS RTOS đóng | Không cài app native hay vẽ bản đồ trên vòng. | Đồng bộ chỉ dẫn dạng chữ gọn qua thông báo. |
| Màn hình dọc `194 × 368 px` | Chỉ gọn ~12–15 ký tự/dòng. | Đưa mũi tên + khoảng cách lên `Title`; tên đường + ETA xuống `Body`. |
| Bộ đệm tối đa **10 thông báo** | Tin thứ 11 tự đẩy tin cũ nhất (FIFO). | Chống spam theo mốc khoảng cách & cooldown. |
| Hạn chế Emoji / Unicode / FW nội địa | Ký tự nâng cao & dấu tiếng Việt FW nội địa có thể lỗi `□`. | 3 chế độ hiển thị (`Sơ đồ rẽ Mini ASCII`, `Siêu gọn 2 dòng`, `Unicode cơ bản`) + `Tự động bỏ dấu TV` + nút test font. |
| Health bỏ qua `ongoing` | Thông báo Google Maps gốc là `ongoing`, update đè không rung lại. | Phát thông báo thường (`setOngoing(false)`), `cancel(oldId)` → 150ms → `notify(newId)`. |
| 1 kiểu rung mặc định | Không chỉnh được nhịp rung riêng qua kênh Health. | Ghi rõ giới hạn trong đặc tả & giao diện. |
| Android 15/16 Live Updates | Có thể ẩn text thông báo dẫn đường Google Maps. | Phát hiện payload rỗng → cảnh báo `WARNING_LIVE_UPDATES` & hướng dẫn tắt Live Updates cho Maps. |

### 1.3 Chế độ hiển thị trực quan nhất trên HONOR Band 6 (v2.2)

Do màn hình dọc `194 × 368 px` không nhận hình ảnh bản đồ nhưng hiển thị tốt ~6–8 dòng chữ, hệ thống mặc định tối ưu theo **4 kỹ thuật liếc 0.5 giây**:

1. **Sơ đồ rẽ Mini (ASCII Turn Diagram — mặc định `MINI_DIAGRAM`):** Dùng ký tự ASCII chuẩn (`+ - | > < ^ v / \ O`) 100% không lỗi font trên mọi firmware:
   - Rẽ phải: `+----->` / `|` / `|`
   - Rẽ trái: `<-----+` / `|` / `|`
   - Vòng xuyến: `/---> L2` / `( O )` / `|`
   - Quay đầu: `+---+` / `|   |` / `v   |`
2. **Thanh tiến trình khoảng cách (Proximity Bar — 5 mức):**
   - `> 300m`: `[==......]`
   - `151–300m`: `[====....]`
   - `76–150m`: `[======..]`
   - `31–75m`: `[=======.]`
   - `≤ 30m`: `[========] RE!`
   - Đích đến: `[========] DICH!` | Lệch tuyến: `[!][!][!] LECH!`
3. **Rút gọn tên đường thông minh:** Tự cắt phần Phường/Quận/chữ thừa (`"Rẽ phải vào Đ. Nguyễn Trãi, Q.1"` → `"Nguyen Trai"` khi bỏ dấu).
4. **3 chế độ cấu hình trong Cài đặt:** `Sơ đồ rẽ Mini (ASCII)` *(mặc định)* | `Siêu gọn 2 dòng (>>> / <<<)` | `Unicode cơ bản (→ / ← / ↑ / ↩)`.

---

## 2. Tác nhân, Vai trò & Ma trận Phân quyền (RBAC)

| Vai trò | Mã vai trò | Quyền chính |
|---|---|---|
| **Người dùng mới** | `NEW_USER` | Thiếu quyền `Notification Access` / `POST_NOTIFICATIONS` → **bị chặn Bật đồng bộ**, vẫn xem/rê được bản đồ mô phỏng để hiểu cách hoạt động. |
| **Người lái xe** | `DRIVER` | Sử dụng đầy đủ 3 tab (`Đồng bộ & Bản đồ mô phỏng`, `Nhật ký & Điểm mẫu`, `Cài đặt Band 6`). **Ẩn hoàn toàn** tab `Debug & Parser`. |
| **Kỹ thuật / Dev** | `DEVELOPER` | Toàn quyền + mở khóa tab **`Debug & Parser`** (xem gói `RawMapNotification` gần nhất từ bản đồ mô phỏng, sửa tay & bắn thử, test chuỗi spam, test tràn `10/10`, xem JSON Parser). |

### 2.1 Quyền Android bắt buộc & khuyến nghị
| Quyền Android | Mức độ | Mục đích | Khi thiếu |
|---|---|---|---|
| `BIND_NOTIFICATION_LISTENER_SERVICE` (`Notification Access`) | **Bắt buộc** | Đọc thông báo dẫn đường từ Google Maps. | **Chặn Bật đồng bộ**; hiện alert nêu rõ quyền thiếu. |
| `POST_NOTIFICATIONS` (Android 13+) | **Bắt buộc** | Bắn thông báo cầu nối sang Huawei/Honor Health. | **Chặn Bật đồng bộ** & **chặn gửi tin test font**. |
| `BLUETOOTH_CONNECT` | Khuyến nghị | Theo dõi kết nối tới HONOR Band 6. | Cho phép chạy nhưng cảnh báo không kiểm tra được BT. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Khuyến nghị | Chống hệ điều hành kill tiến trình nền. | Cho phép chạy nhưng cảnh báo rủi ro bị tắt nền. |

---

## 3. Thực thể, Trạng thái & Quy tắc Dữ liệu

### 3.1 Trạng thái hệ thống
```text
UNCONFIGURED ──(Cấp đủ Notification Access + POST_NOTIFICATIONS)──► READY
READY ──(Bấm Bật đồng bộ)──► LISTENING
LISTENING ──(Nhận thông báo dẫn đường Google Maps)──► NAVIGATING
NAVIGATING ──(Bấm Tạm dừng)──► PAUSED ──(Tiếp tục)──► NAVIGATING
NAVIGATING ──(offRouteMeters > 45m)──► REROUTING ──(Tính lại tuyến / về đường)──► NAVIGATING
NAVIGATING ──(Đến đích)──► ARRIVED
LISTENING / NAVIGATING ──(Mất BT)──► WARNING_BT_LOST (chặn bắn sang vòng)
LISTENING / NAVIGATING ──(Lỗi Live Updates)──► WARNING_LIVE_UPDATES (chặn & hiện hướng dẫn)
Bất kỳ ──(Thu hồi quyền bắt buộc)──► UNCONFIGURED (dừng đồng bộ ngay)
```

### 3.2 Quy tắc Validation
| Ngữ cảnh | Ràng buộc | Thông báo lỗi |
|---|---|---|
| Bật đồng bộ | `notificationAccess && postNotifications` | Liệt kê chính xác quyền còn thiếu, chặn chuyển trạng thái. |
| Thêm mốc khoảng cách | Số nguyên `10..2000`, không trùng | "Nhập mốc hợp lệ từ 10m đến 2000m." / "Mốc Xm đã tồn tại." |
| Lưu Cooldown | Số nguyên `1..30` giây | "Thời gian chống spam phải từ 1 đến 30 giây." |
| CRUD Điểm mẫu mô phỏng | `name` và `address` bắt buộc khác rỗng | Hiện lỗi inline dưới trường thiếu. |
| Debug & Parser (`Phân tích & Bắn thử`) | Ít nhất `EXTRA_TITLE`, `EXTRA_TEXT` khác rỗng hoặc `largeIcon != NONE` | "Cần nhập ít nhất EXTRA_TITLE, EXTRA_TEXT hoặc chọn largeIcon mẫu." |

---

## 4. Acceptance Criteria (Given / When / Then)

| Mã AC | Kịch bản | Given | When | Then |
|---|---|---|---|---|
| **AC-01** | Chặn bật đồng bộ khi thiếu quyền *(Negative)* | Vai trò `NEW_USER` (thiếu `Notification Access` & `POST_NOTIFICATIONS`). | Bấm **Bật đồng bộ**. | Bị chặn, giữ `UNCONFIGURED`, hiện lỗi rõ quyền còn thiếu. |
| **AC-02** | Cấp quyền & bật đồng bộ *(Positive)* | Đang `UNCONFIGURED`. | Bấm **Cấp đủ quyền ngay** rồi **Bật đồng bộ**. | Alert lỗi tự ẩn ngay, nhãn vai trò đổi `(Đã đủ quyền)`, trạng thái chuyển `LISTENING`. |
| **AC-03** | Kéo/rê xe trên bản đồ mô phỏng Google Maps → Bắn Band 6 | Đồng bộ đang bật (`LISTENING` / `NAVIGATING`). | Chọn điểm đến / đổi tuyến thay thế / kéo thanh tiến độ hoặc rê xe dọc tuyến. | Bản đồ sinh `RawMapNotification`, Parser bóc tách đúng, Band 6 nhận tin theo mốc (`500/200/100/50/20m`), KPI & Nhật ký đồng bộ 100%. |
| **AC-04** | Lệch tuyến (`OFF_ROUTE`) & Tính lại tuyến | Đang `NAVIGATING`. | Kéo xe ra ngoài tuyến > 45m (hoặc bấm **Mô phỏng lệch đường**). | Vẽ nhánh cam reroute, Band 6 rung nhận `Tìm đường mới`; bấm **Tính lại tuyến** quay lại `NAVIGATING`. |
| **AC-05** | Chống spam (`200m → 185m`) | Đồng bộ đang bật. | Bấm **Thử nhiễu +15m** (hoặc nút test spam ở Dev). | Tin `185m` bị `FILTERED`, KPI `Đã lọc spam` tăng, Band 6 không rung thêm. |
| **AC-06** | Cảnh báo Lỗi Live Updates & Mất BT | Đồng bộ đang bật. | Bật **Lỗi Live Updates** hoặc tắt **BT Band 6**. | Hiện cảnh báo/hướng dẫn khắc phục rõ ràng, chặn bắn tin sang Band 6 (`BLOCKED`). |
| **AC-07** | Firmware nội địa & Bỏ dấu tiếng Việt | Bật **Firmware nội địa**. | Thấy lỗi `□`, vào **Cài đặt** bật **Tự động bỏ dấu tiếng Việt** (click trực tiếp label) + `ASCII An toàn` → gửi tin test font. | Tin trên Band 6 sạch dấu, không còn `□`. |
| **AC-08** | CRUD Điểm mẫu & Lọc/Tìm kiếm Nhật ký | Tab **Nhật ký & Điểm mẫu**. | Lưu trống (bị chặn), thêm điểm mới, bấm **Chạy trên Map**, xóa; lọc `Đã lọc spam`, tìm từ khóa không có (empty state). | Validation chuẩn, đồng bộ sang bản đồ, empty state rõ ràng. |
| **AC-09** | RBAC & Test tràn bộ đệm `10/10` | Chuyển `DRIVER` ↔ `DEVELOPER`. | Ở `DRIVER` kiểm tra thanh tab; ở `DEVELOPER` test form trống bị chặn + bấm **Bơm 11 tin**. | `DRIVER` ẩn `Debug & Parser`; `DEVELOPER` thấy đủ, Band 6 giữ tối đa `10/10`. |
| **AC-10** | Khôi phục dữ liệu mẫu | Đang có dữ liệu chạy thử & JSON Dev. | Bấm **Khôi phục dữ liệu mẫu**. | KPI, hộp thư Band 6, Nhật ký, JSON viewer trong `Debug & Parser` và vai trò đều reset sạch về mặc định. |
