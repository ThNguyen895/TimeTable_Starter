# MyTimetable – Starter Project

Ứng dụng Android Java + PHP REST API + MySQL. Bản khởi đầu có đăng ký, đăng nhập, xem lịch, thêm lịch và xóa lịch. Các tính năng import Excel/PDF/ảnh, Google Calendar, nhắc lịch và xuất báo cáo sẽ được phát triển ở các bước tiếp theo.

## 1. Công cụ cần cài

- Android Studio (bản ổn định hiện tại), Android SDK 35 và JDK 17.
- XAMPP có Apache + MySQL + PHP.
- Điện thoại Android hoặc Android Emulator.

## 2. Cài backend PHP + MySQL

1. Mở XAMPP Control Panel, Start `Apache` và `MySQL`.
2. Sao chép thư mục `backend` vào `C:\xampp\htdocs\mytimetable_api`.
3. Mở `http://localhost/phpmyadmin`.
4. Chọn tab Import, chọn file `database.sql` trong thư mục backend và chạy import.
5. Mở `../backend/config.php`. Mặc định XAMPP thường dùng user `root`, password rỗng. Nếu bạn đặt mật khẩu MySQL thì sửa `DB_PASS`.
6. Kiểm tra API bằng trình duyệt: `http://localhost/mytimetable_api/api.php?route=schedules`. Kết quả `Vui lòng đăng nhập` (HTTP 401) là bình thường, chứng tỏ PHP API đã chạy.

## 3. Mở Android project

1. Android Studio > Open.
2. Chọn thư mục `android` bên trong thư mục MyTimetable vừa giải nén.
3. Chờ Gradle Sync hoàn tất.
4. Tạo Android Emulator (ví dụ Pixel, API 35) hoặc kết nối điện thoại bật USB debugging.
5. Nhấn Run.

### Địa chỉ API

Trong `MainActivity.java` có dòng:

`private static final String API_URL = "http://10.0.2.2/mytimetable_api/api.php";`

- Android Emulator: giữ `10.0.2.2` (địa chỉ đặc biệt trỏ về máy tính host).
- Điện thoại thật: đổi `10.0.2.2` thành IPv4 LAN của máy tính, ví dụ `192.168.1.10`. Điện thoại và máy tính phải cùng Wi-Fi; cho phép Apache qua Windows Firewall.
- Không dùng `localhost` trong app Android vì localhost khi đó là chính điện thoại/emulator.

## 4. Chạy thử

1. Mở ứng dụng > Chưa có tài khoản? Đăng ký.
2. Nhập họ tên, email và mật khẩu từ 6 ký tự.
3. Sau khi đăng ký, ứng dụng tự đăng nhập và mở màn hình lịch.
4. Chọn `+ Thêm lịch học`.
5. Ví dụ: môn `Lập trình Java`, thứ `2`, bắt đầu `07:00`, kết thúc `09:30`, phòng `A101`.
6. Lịch được lưu trong MySQL. Thử đăng xuất rồi đăng nhập lại để kiểm tra dữ liệu.

Quy ước thứ: 1=Chủ Nhật, 2=Thứ Hai, 3=Thứ Ba, 4=Thứ Tư, 5=Thứ Năm, 6=Thứ Sáu, 7=Thứ Bảy.

## 5. Dữ liệu mẫu

`../backend/sample_schedule.csv` là file CSV mẫu để chuẩn bị cho chức năng nhập dữ liệu ở giai đoạn sau. Bản starter hiện tại chưa có màn hình import CSV/Excel/PDF/ảnh.

## 6. API hiện có

Tất cả endpoint nằm tại `api.php?route=...`:

- `POST ?route=register` JSON: `full_name`, `email`, `password`.
- `POST ?route=login` JSON: `email`, `password`.
- `GET ?route=schedules` Header: `Authorization: Bearer <token>`.
- `POST ?route=schedules` Header Bearer, JSON: `subject_name`, `day_of_week`, `start_time`, `end_time`, `room`, `class_name`.
- `DELETE ?route=schedules` Header Bearer, JSON: `id`.

Mật khẩu được băm bằng `password_hash`; token ngẫu nhiên được lưu dưới dạng SHA-256 hash. Bản demo dùng HTTP và CORS mở cho môi trường local; khi triển khai thật cần HTTPS, giới hạn CORS, rate limiting và quản lý secrets an toàn.

## 7. Lưu ý hiện trạng

Đây là phiên bản nền tảng để bạn setup và chạy thử luồng Android → PHP → MySQL. Chưa được xem là bản hoàn chỉnh của toàn bộ đề tài. Các phần tiếp theo gồm: sửa lịch, học kỳ/ngày bắt đầu-ngày kết thúc/lặp tuần, phát hiện trùng lịch, Room offline cache, nhập CSV/XLSX, OCR ảnh/PDF, tích hợp Google Calendar, nhắc trước 24 giờ lúc 06:00, thống kê, xuất Excel/PDF và đóng gói APK.
