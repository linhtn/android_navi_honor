# Đặc tả Nghiệp vụ (BA) — Watch Fit GNav (HarmonyOS Lite Wearable + Android Companion)

> **Phiên bản:** v1.0 · **Ngày:** 2026-12-23  
> **Thiết bị mục tiêu:** **Huawei Watch Fit 3** (`408 × 480 px` AMOLED chữ nhật bo góc, nút xoay + nút cạnh) & **Huawei Watch Fit 4** (`408 × 480 px`, có NFC phần cứng)  
> **Hệ sinh thái kết nối:** Điện thoại Android (`Band6 GNav` / `WatchFit GNav`) ↔ **HUAWEI Wear Engine SDK (P2P)** ↔ **App đồng hồ `WatchFit GNav` (Lite Wearable JS/ArkTS)** cài qua AppGallery trong **Huawei Health**  
> **Căn cứ dự án:** Kế thừa trực tiếp domain dẫn đường & `Valhalla` xe máy đi tắt từ module [gnav](file:///d:/Work/My/Android/gnav/src/main/java/com/band6/gnav/domain/) và bản đặc tả [band6-maps-bridge-spec.md](file:///d:/Work/My/Android/docs/ba/band6-maps-bridge-spec.md).

---

## 1. Phạm vi & Giải đáp tính năng Thanh toán (NFC / Google Pay)

### 1.1 Có làm được app thanh toán như Google Pay trên Watch Fit không?
| Hạng mục | Khả năng thực tế | Lý do |
|---|---|---|
| **Google Pay / Apple Pay gốc** | ❌ **Không thể** | Watch Fit chạy HarmonyOS (không có GMS/Wear OS). |
| **App tự làm quẹt thẻ NFC (Visa/Mastercard/NAPAS) như Google Pay** | ❌ **Không thể cho cá nhân/bên thứ 3** | Đòi hỏi chứng chỉ **PCI-DSS**, tokenization ngân hàng (Visa VTS / Mastercard MDES) và quyền hệ thống `NFC_CARD_EMULATION` bị khóa chặt; **Watch Fit 3** bản quốc tế thậm chí **không có phần cứng NFC** (Watch Fit 4 mới có NFC nhưng thanh toán không chạm chỉ mở qua đối tác được cấp phép như Curve Pay / Huawei Wallet theo vùng). |
| **Giải pháp thay thế thực tế 100% làm được trên Watch Fit** | ✅ **Ví QR / Thẻ thành viên trên cổ tay (VietQR / QR Ngân hàng)** | App đồng hồ lưu và hiển thị **mã QR chuyển khoản cá nhân (VietQR / MoMo / ZaloPay)** hoặc **mã vạch/QR thẻ thành viên** (siêu thị, gym, gửi xe) offline ngay trên màn hình AMOLED `408 × 480` sáng rõ để quét nhanh khi đi xe máy. *(Không động chạm tới thẻ/CVV/bảo mật ngân hàng.)* |

### 1.2 Phạm vi tính năng cốt lõi (MVP)
1. **Dẫn đường Turn-by-Turn đồ họa trực tiếp trên Watch Fit** (giống **G Navigation / Gnavi**):
   - Mũi tên SVG đồ họa lớn (rẽ trái, rẽ phải, chếch trái/phải, đi thẳng, quay đầu, vòng xuyến kèm số lối ra, lệch đường, đến đích).
   - Khoảng cách lớn (`150 m`), tên đường đầy đủ, thanh tiến độ tới ngã rẽ, ETA + tổng km còn lại.
   - Chế độ **Mini-Map đơn giản** (chỉ vẽ vệt lộ trình tối giản vector từ polyline điện thoại truyền qua P2P — không tải ảnh tile nặng qua Bluetooth).
   - Điều khiển ngược từ cổ tay: **Dừng dẫn đường**, **Đổi tuyến xanh/nhanh** (khi có Tuyến 2), **Chuyển màn hình** (Chỉ dẫn / Mini-Map / Ví QR).
   - **Rung tùy biến theo mức độ** trực tiếp bằng API `vibrator.vibrate` trên đồng hồ (`Nhẹ` ở 200m, `Vừa` ở 100m, `Dồn` ở ≤50m).
2. **Ví QR cá nhân (tiện ích đi xe máy, thay thế nhu cầu thanh toán nhanh):**
   - Lưu tối đa **6 thẻ QR / mã vạch** trên điện thoại (vd: *VietQR cá nhân*, *MoMo*, *Thẻ gửi xe*, *Thành viên siêu thị*).
   - Đồng bộ sang Watch Fit qua Wear Engine P2P, hiển thị **nền trắng độ sáng tối đa** để máy quét đọc nhanh.
   - Khóa xem nhanh bằng **mã PIN 4 số** (tùy chọn, không lưu số thẻ/CVV/tài khoản nhạy cảm).
3. **Trang cài đặt & chẩn đoán Wear Engine** trên điện thoại.

---

## 2. Tác nhân, Vai trò & Ma trận Phân quyền (RBAC)

| Tác nhân / Vai trò | Xem dẫn đường | Điều khiển (Dừng / Đổi tuyến) | Cấu hình rung & giao diện | Quản lý thẻ QR | Xem Log P2P / Giả lập |
|---|:---:|:---:|:---:|:---:|:---:|
| **Khách / Chưa ghép nối (`UNPAIRED`)** | Xem mẫu | ❌ (bị khóa) | Xem trước | ❌ (cần ghép nối) | Xem hướng dẫn |
| **Người lái (`RIDER`)** | ✅ (Cổ tay + ĐT) | ✅ | ✅ | ✅ (Thêm/Xóa/Đẩy) | ❌ |
| **Lập trình viên (`DEV_TEST`)** | ✅ | ✅ | ✅ | ✅ | ✅ (Bắn gói JSON P2P, đo độ trễ) |

---

## 3. Thực thể, Trạng thái & Giao thức P2P (Wear Engine)

### 3.1 Trạng thái phiên dẫn đường
`IDLE` → `PREVIEW` (chọn Tuyến 1 / 2) → `NAVIGATING` → `OFF_ROUTE` (tự dò lại thuận chiều `heading`) → `NAVIGATING` → `ARRIVED` → `IDLE`  
*Chế độ phụ song song trên cổ tay:* `QR_WALLET` (vuốt ngang hoặc bấm nút mở nhanh Ví QR).

### 3.2 Cấu trúc gói JSON P2P (`Phone → Watch Fit`, ~180–350 bytes)
```json
{
  "v": 1,
  "t": "NAV",
  "m": "TURN_RIGHT",
  "ex": 0,
  "d": 120,
  "st": "Đ. Mễ Trì",
  "next": "← Nguyễn Trãi",
  "eta": "18:45",
  "remM": 3200,
  "remS": 540,
  "u": "PREP",
  "alt": 2,
  "pts": [[0,0],[2,-18],[22,-32]]
}
```
- `pts`: tối đa `12` điểm cục bộ quanh vị trí xe (tọa độ tương đối mét đã xoay theo hướng xe) để đồng hồ vẽ **Mini-Map vector siêu nhẹ**, không tốn băng thông Bluetooth.
- Gói chiều ngược (`Watch → Phone`): `{"cmd": "STOP"}`, `{"cmd": "NEXT_ROUTE"}`, `{"cmd": "REQUEST_SYNC"}`.

### 3.3 Trường dữ liệu & Ràng buộc (Validation)
- **Thẻ QR (`QrCard`):**
  - `label`: bắt buộc, `1–20` ký tự (tránh tràn màn hình Watch Fit).
  - `type`: `VIETQR` | `EWALLET` | `LOYALTY` | `PARKING`.
  - `payload`: bắt buộc, `6–256` ký tự (chuỗi QR text/EMVCo; **chặn** nhập chuỗi giống số thẻ tín dụng 16 số thuần hoặc nhãn `CVV` để bảo vệ người dùng).
  - Giới hạn `≤ 6` thẻ đồng bộ xuống Watch Fit (bộ nhớ Lite Wearable nhỏ).
- **Nhịp rung & Pacing:** mặc định `BALANCED` (`200m → 90m → 35m`, không spam đoạn đi thẳng).

---

## 4. Acceptance Criteria (Given / When / Then)

- **AC-01 (Kết nối Wear Engine):** `Given` người dùng ở trạng thái `UNPAIRED`, `When` bấm nút `Bắt đầu đi` hoặc `Đồng bộ QR`, `Then` hệ thống chặn thao tác và hiển thị hướng dẫn ghép nối Huawei Health.
- **AC-02 (Dẫn đường đồ họa trên Watch Fit):** `Given` phiên đang ở `NAVIGATING`, `When` xe tiến vào mốc `100m → 40m` rẽ phải, `Then` màn hình Watch Fit đổi sang mũi tên phải SVG lớn, đổi màu nhấn từ **xanh ngọc** → **cam** (`RẼ NGAY!`), cập nhật thanh tiến độ và rung đúng nhịp `Vừa` / `Dồn`.
- **AC-03 (Chuyển đổi màn hình Mini-Map ↔ Chỉ dẫn ↔ Ví QR):** `Given` đang xem trên Watch Fit, `When` người dùng bấm tab / vuốt màn hình đồng hồ, `Then` chuyển mượt giữa **Chỉ dẫn**, **Mini-Map vector xoay theo xe** và **Ví QR nền trắng** mà không mất phiên dẫn đường.
- **AC-04 (Ví QR & Validation an toàn):** `Given` người dùng thêm thẻ QR mới, `When` để trống tên hoặc nhập chuỗi CVV/16 số thẻ, `Then` chặn lưu và báo lỗi rõ ràng; `When` lưu hợp lệ, `Then` thẻ xuất hiện ngay trong danh sách và đẩy được lên màn hình Watch Fit.
- **AC-05 (Điều khiển ngược từ cổ tay):** `Given` đang dẫn đường `NAVIGATING`, `When` người dùng bấm `Đổi tuyến` hoặc `Dừng` ngay trên màn hình Watch Fit, `Then` điện thoại nhận lệnh P2P (`NEXT_ROUTE` / `STOP`) và cập nhật trạng thái đồng bộ cả 2 bên.
- **AC-06 (Mất kết nối Bluetooth):** `Given` Watch Fit đang dẫn đường, `When` bật mô phỏng mất Bluetooth, `Then` đồng hồ hiện cảnh báo `MẤT KẾT NỐI ĐT` màu đỏ và vô hiệu nút đổi tuyến cho tới khi kết nối lại.
