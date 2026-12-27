# BTD700: hướng dẫn sử dụng

App Android không chính thức để điều khiển dongle Sennheiser BTD 700. Đã thử trên Samsung Galaxy Z Flip 5, dùng màn hình ngoài (cover).

## 1. Cần có

- Điện thoại Android 8.0 trở lên, hỗ trợ USB OTG (mới thử trên Z Flip 5)
- Dongle Sennheiser BTD 700
- Loa hoặc tai nghe Bluetooth đã ghép đôi với dongle

## 2. Cài đặt

File cài: [BTD700.apk](BTD700.apk)

- **Cài trên điện thoại:** chép file vào máy, mở file và cho phép "Cài ứng dụng không rõ nguồn gốc".
- **Cài từ máy tính** (đã bật wireless debugging): `adb install -r BTD700.apk`

## 3. Cấp quyền USB

Cắm dongle, mở app **BTD700**. Nếu hiện "USB permission needed", bấm **Allow USB**, rồi bấm **OK** trên popup.

![Màn hình xin quyền USB](images/xin-quyen-usb.png)

Popup sẽ nói dongle có thể thu âm qua USB. App không xin quyền ghi âm và không thu âm.

**Lưu ý với Flip 5:** popup mở ở **màn trong**, không hiện ở màn ngoài. Nếu màn trong hỏng, cần bấm OK hộ từ máy tính qua adb. Rút dongle ra cắm lại có thể bị hỏi lại.

## 4. Sử dụng

Khi dòng đầu hiện **BTD 700 ready** là dùng được. Ô nền tím đặc là lựa chọn đang dùng.

![Màn hình chính](images/man-hinh-chinh.png)

| Nút | Tác dụng |
|---|---|
| **HQ** | Ưu tiên chất lượng âm thanh |
| **Gaming** | Ưu tiên độ trễ thấp |
| **Broadcast** | Phát LE Audio broadcast, thiết bị nghe phải hỗ trợ |
| **aptX / Adaptive / Lossless / LC3** | Chọn codec (xem mục 5) |
| **Connect / Disconnect** | Kết nối hoặc ngắt thiết bị Bluetooth |
| **Refresh** | Đọc lại trạng thái từ dongle |

Dòng **Bluetooth** cho biết trạng thái, ví dụ *Connected* hoặc *Streaming audio*. Đổi chế độ có thể làm tiếng ngắt một chút.

### Connect, Disconnect, Refresh

- **Connect:** bảo dongle kết nối lại với loa/tai nghe đã ghép đôi. Dùng khi loa đã bật mà dòng Bluetooth vẫn là *Disconnected*.
- **Disconnect:** ngắt kết nối Bluetooth giữa dongle và loa, ví dụ khi muốn nhường loa cho thiết bị khác. Dongle vẫn cắm trong điện thoại, không cần rút.
- **Refresh:** hỏi lại dongle trạng thái, chế độ và codec hiện tại. App không tự cập nhật liên tục, nên sau khi bật/tắt loa hãy bấm nút này để thấy thông tin mới.

Connect và Disconnect chưa được thử trên máy thật; mô tả trên dựa theo tài liệu giao thức của cộng đồng. Một số tài liệu ghi Connect còn có thể đưa dongle vào chế độ ghép đôi.

## 5. Codec và hạn chế

Đã thử với dongle BTD 700 và loa Bose SoundLink Max:

| Codec | Kết quả |
|---|---|
| **Adaptive** | Chọn được |
| **Lossless** | Chọn được (là chế độ của aptX Adaptive) |
| **aptX** | Chưa chọn được, dongle giữ codec cũ |
| **LC3** | Loa không hỗ trợ, app tự quay về codec đang dùng |

- Tên codec do dongle tự báo. Chưa đo được tiếng phát ra có thật sự lossless hay không; sóng yếu thì bitrate tự giảm.
- **Chưa thử:** Broadcast, Connect, Disconnect.

## 6. Gặp lỗi

| Thông báo | Cách xử lý |
|---|---|
| Plug in the BTD 700 | Cắm lại dongle |
| USB permission needed | Bấm **Allow USB** (mục 3) |
| Could not open the dongle / Dongle not responding | Rút dongle, cắm lại, bấm **Refresh** |
| Command failed | Bấm **Refresh** rồi thử lại |

## Ghi chú

- Đây là bản **debug**, dùng cho cá nhân, chưa phải bản phát hành.
- Giao thức điều khiển được tham khảo từ dự án cộng đồng [btd700ctl](https://github.com/sobalap/btd700ctl) (LGPL-2.1). Code Kotlin được viết mới. App không liên quan đến Sennheiser.
