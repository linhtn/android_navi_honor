# Watch Fit GNav — Interactive Prototype

Prototype tương tác cho ứng dụng **Huawei Watch Fit 3 / Watch Fit 4** (`408 × 480 px` HarmonyOS Lite Wearable + Android Companion qua **HUAWEI Wear Engine P2P**).

- **Đặc tả BA:** [watch-fit-gnav-spec.md](file:///d:/Work/My/Android/docs/ba/watch-fit-gnav-spec.md)
- **Mở trực tiếp:** mở [index.html](file:///d:/Work/My/Android/docs/prototype/watch-fit-gnav/index.html) hoặc chạy `python -m http.server 8770 --bind 127.0.0.1 --directory "d:\Work\My\Android\docs\prototype\watch-fit-gnav"`.

## Kịch bản kiểm thử nhanh
1. Chuyển vai trò **Chưa ghép nối / Người lái / Dev P2P** trên thanh trên cùng.
2. Trên mặt đồng hồ Watch Fit, bấm **Chỉ dẫn / Mini-Map / Ví QR** và bấm trực tiếp nút **Đổi tuyến / Dừng**.
3. Thử bấm **Giả lập lệch đường** hoặc **Tự chạy (2.5s)** để xem hiệu ứng rung & màu cảnh báo cam/đỏ.
4. Vào tab **Ví QR** → thử nhập `CVV` hoặc 16 số thẻ để kiểm tra validation chặn an toàn, sau đó thêm thẻ VietQR hợp lệ và bật **Khóa PIN (1234)**.
5. Bật/tắt **Bluetooth** để xem màn hình cảnh báo mất kết nối (riêng **Ví QR** vẫn dùng offline).
