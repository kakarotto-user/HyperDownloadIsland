# Hyper Download Island (v2.0)

Ứng dụng Android hiển thị tiến độ tải/cập nhật từ **CH Play** và **Chrome** lên **Hyper Island gốc của HyperOS 3** (không cần Root, **không hiện sóng nhạc**).

## Điểm mới ở v2.0
- **Hyper Island gốc (`miui.focus.param` qua `hyperisland_kit`)**: Hiển thị vòng tròn tiến độ + thanh tiến độ gốc của HyperOS 3, **không dùng MediaSession nên không còn sóng nhạc** và không đụng nhạc đang phát.
- **Đồng bộ 100% + Icon app thật**: Cập nhật `%`, dung lượng (vd `118.30mb/130mb` hoặc `320.68mb/2.5gb`), thanh tiến độ và **icon thật của ứng dụng đang tải** trong cùng một lần cập nhật.
- **Kết nối trực tiếp `PackageInstaller`**: Lắng nghe thẳng phiên cài đặt/tải từ CH Play / GetApps / APK thông qua API `PackageInstaller.SessionCallback` của Android mà không phụ thuộc hoàn toàn vào việc đọc thông báo.
- **Sửa triệt để lỗi chạy nền trên Android 15/16**: Bỏ `startForegroundService(mediaPlayback)` gây crash `ForegroundServiceStartNotAllowedException` khi chạy nền.
- **Hỗ trợ tính tự động dung lượng từ chuỗi `91% of 130 MB`** của CH Play thành `118.30mb/130mb`.
