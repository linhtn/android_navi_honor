# Band6 Maps Sync (Android — Kotlin + Jetpack Compose)

Ứng dụng Android lắng nghe thông báo dẫn đường từ **Google Maps**, lọc chống spam theo mốc khoảng cách (`500m → 200m → 100m → 50m → 20m`), và bắn thông báo gọn sang **HONOR Band 6** qua **Huawei Health / Honor Health**.

- **0đ chi phí API / không cần server**: chỉ đọc thông báo Google Maps có sẵn trên điện thoại.
- **Xử lý 100% cục bộ**: chỉ lắng nghe gói `com.google.android.apps.maps`, không gửi dữ liệu ra ngoài.
- **Tối ưu cho HONOR Band 6**: phát thông báo non-ongoing với cơ chế `cancel(oldId) → delay 150ms → notify(newId)` để Huawei/Honor Health kích hoạt sáng màn hình & rung ở mỗi mốc rẽ; tự xóa thông báo trên điện thoại sau `2.5s` (tùy chọn); có tùy chọn **bỏ dấu tiếng Việt** cho Band 6 bản nội địa.

---

## Cấu trúc dự án

```text
app/src/main/java/com/band6/mapssync/
├── MainActivity.kt                        # Navigation 4 tab: Tổng quan / Nhật ký / Cài đặt / Debug
├── domain/                                # Pure Kotlin (không phụ thuộc Android)
│   ├── NavigationModels.kt                # Models, DisplayStyle, BridgeSettings, ThrottleAction
│   ├── GoogleMapsParser.kt                # Parse TV/EN, khoảng cách m/km/ft, rút gọn tên đường
│   ├── NavigationThrottleEngine.kt        # Lọc chống spam theo mốc & cooldown
│   └── Band6Formatter.kt                  # 3 chế độ hiển thị + bỏ dấu tiếng Việt
├── data/
│   ├── SettingsRepository.kt              # Lưu cấu hình qua SharedPreferences + StateFlow
│   └── BridgeStateHolder.kt               # State dùng chung giữa ListenerService & UI/Debug
├── service/
│   ├── MapsNotificationListenerService.kt # Lắng nghe Google Maps (bắt cả lỗi Live Updates)
│   └── Band6NotificationEmitter.kt        # Đẩy non-ongoing notification sang Health app
├── util/
│   └── PermissionHelper.kt                # Kiểm tra & mở nhanh Cài đặt quyền / Maps Live Updates
└── ui/
    ├── theme/Theme.kt                     # Dark AMOLED Palette
    └── screens/                           # Dashboard, Logs, Settings, Debug
```

---

## Cách Build & Cài lên điện thoại Android

### Cách 1: Android Studio (Khuyên dùng)
1. Mở thư mục `d:\Work\My\Android` bằng **Android Studio (Ladybug trở lên)**.
2. Đợi Gradle sync tải SDK/dependencies (JDK 17, `compileSdk = 35`).
3. Cắm điện thoại Android (bật USB Debugging) → bấm **Run ▶**.

### Cách 2: Tự động build `.apk` bằng GitHub Actions (không cần cài Android Studio)
Đã kèm sẵn [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml):
1. Đẩy thư mục dự án lên một repository GitHub.
2. Vào tab **Actions** → chạy workflow **Build Android APK**.
3. Tải file **`Band6MapsSync-debug.apk`** ở mục **Artifacts** và cài trực tiếp lên điện thoại.

---

## Thiết lập trên điện thoại để HONOR Band 6 nhận chỉ đường

1. Mở **Band6 Maps Sync** → cấp đủ 2 quyền bắt buộc:
   - **Notification Access** (`Band6 Maps Sync Listener`).
   - **POST_NOTIFICATIONS**.
   - *(Khuyến nghị)* Bấm **Bỏ tối ưu pin** để Android không tắt dịch vụ nền.
2. Mở **Huawei Health / Honor Health** → **Thiết bị → HONOR Band 6 → Thông báo**:
   - **BẬT** thông báo cho **Band6 Maps Sync**.
   - **TẮT** thông báo cho **Google Maps** gốc (tránh rung trùng).
3. *(Nếu dùng Android 15/16)*: Vào **Cài đặt → Ứng dụng → Maps → Thông báo** → tắt **Live Updates** nếu thấy cảnh báo không đọc được chữ.
4. Vào tab **Debug** trong app → bấm **`Rẽ phải 150m`** để test rung & hiển thị ngay trên HONOR Band 6 trước khi chạy xe ngoài đường!

> **Lưu ý:** Tài liệu phân tích BA và Prototype tương tác web vẫn được giữ nguyên trong thư mục `docs/`.
