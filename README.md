# Ngủ Đi (BedtimeDim)

Kéo 🌙 (giờ ngủ) và ☀️ (giờ dậy) trên vòng tròn 24h rồi bấm **Lưu**.
Đến giờ ngủ: màn hình tối dần (tối đa 40%), chuyển đen trắng, bật Không làm phiền (vẫn giữ báo thức).
Đến giờ dậy: tự khôi phục.

## Build APK
Đẩy lên GitHub, vào tab **Actions** > **Build APK** > tải artifact `BedtimeDim-apk`.

## Cấp quyền
- Hiển thị trên ứng dụng khác và Không làm phiền: app tự mở màn hình cấp quyền khi mở lần đầu.
- Đen trắng (chạy 1 lần trên máy tính, bật gỡ lỗi USB):
  `adb shell pm grant com.example.bedtimedim android.permission.WRITE_SECURE_SETTINGS`
