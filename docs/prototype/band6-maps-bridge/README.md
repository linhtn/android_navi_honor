# Prototype Tương tác v2.1 — Band6 Maps Sync (Đồng bộ Google Maps + Bản đồ mô phỏng)

Prototype mô phỏng ứng dụng Android **Band6 Maps Sync**: lắng nghe thông báo từ **Google Maps** trên điện thoại (0đ API/server, sẵn sàng phát hành công khai) và bắn chỉ dẫn gọn sang **HONOR Band 6 (`194 × 368 px`)**. Kèm **bản đồ tương tác kéo/rê** để giả lập trực quan Google Maps phát thông báo theo từng bước rẽ và lệch tuyến.

> Đặc tả BA v2.2: [`docs/ba/band6-maps-bridge-spec.md`](../../ba/band6-maps-bridge-spec.md)

## Điểm mới v2.2 (Trực quan nhất trên HONOR Band 6)
- **Sơ đồ rẽ Mini (ASCII Turn Diagram)** mặc định trong khung HONOR Band 6 (`+----->`, `<-----+`, `/---> L2`, `+---+`) — 0% lỗi font.
- **Thanh tiến trình khoảng cách 5 mức** (`[==......]` → `[========] RE!`) + **rút gọn tên đường thông minh**.
- 3 chế độ xem trước trực tiếp trong **Cài đặt**: `Sơ đồ rẽ Mini (ASCII)` | `Siêu gọn 2 dòng` | `Unicode cơ bản`.
- Đã sửa triệt để nhãn SVG chồng nhau và tách rõ thông số `Tuyến chính` vs `Tuyến thay thế`.

## Cách mở Prototype

```powershell
python -m http.server 8765 --directory "d:\Work\My\Android\docs\prototype\band6-maps-bridge"
```

Mở trình duyệt tại `http://127.0.0.1:8765/`.

## Kịch bản kiểm thử nhanh

1. **Chặn thiếu quyền & Bật đồng bộ (`AC-01`, `AC-02`):** Chọn **Người dùng mới** → bấm **Bật đồng bộ** (bị chặn) → bấm **Cấp đủ quyền ngay** → **Bật đồng bộ**.
2. **Bản đồ kéo/rê giả lập Google Maps (`AC-03`, `AC-04`, `AC-05`):**
   - Đổi điểm đến, phương tiện, chọn **Tuyến thay thế** trực tiếp trên bản đồ.
   - Kéo/rê xe xanh (hoặc kéo thanh tiến độ / `Auto-Drive`) → phát `RawMapNotification` thật qua Parser → bắn đúng mốc lên Band 6.
   - Bấm **Mô phỏng lệch đường** (hoặc kéo xe ra ngoài tuyến) → Band 6 hiện `(!) Tìm đường mới` → bấm **Tính lại tuyến**.
   - Bấm **Thử nhiễu +15m** → kiểm tra bộ lọc chống spam.
3. **Cảnh báo môi trường & Firmware nội địa (`AC-06`, `AC-07`):** Thử **Lỗi Live Updates**, tắt **BT Band 6**, bật **Firmware nội địa** rồi vào **Cài đặt** bật **Tự động bỏ dấu tiếng Việt** + gửi tin kiểm tra font.
4. **CRUD, RBAC & Tràn bộ đệm `10/10` (`AC-08`, `AC-09`, `AC-10`):** CRUD điểm mẫu ở **Nhật ký & Điểm mẫu**, chuyển **Kỹ thuật / Dev** mở **Debug & Parser**, test form trống, bơm 11 tin giữ `10/10`, và **Khôi phục dữ liệu mẫu**.
