# AGENTS.md — Quy ước dự án LensHub Rental

Tệp này quy định các tiêu chuẩn kỹ thuật, kiến trúc, nghiệp vụ và xác minh bắt buộc cho mọi thay đổi trong repository `starter-kit/` (ứng dụng `lenshub-rental/`). Mọi quy ước dưới đây đều phải kiểm chứng được bằng mã nguồn, API hoặc lệnh chạy thực tế.

## 1. Tổng quan kiến trúc và công nghệ

- **Cấu trúc monorepo trong `lenshub-rental/`:**
  - `backend/`: REST API Java **17** + Spring Boot **3.3.5** + Spring Data JPA + MySQL Connector/J, build bằng Gradle Wrapper **8.10.2**, chạy ở cổng `8080`.
  - `frontend/`: React **18.3.1** + Vite **5.4.10**, chạy ở cổng `5173`, proxy `/api` → `http://localhost:8080`.
  - `database/init.sql`: kịch bản SQL tạo lại schema `lenshub_db` (xoá DB cũ) và nạp dữ liệu mẫu.
- **Cơ sở dữ liệu:** MySQL **8.0** (`lenshub_db`, charset `utf8mb4`, collation `utf8mb4_unicode_ci`).
- **Cấu hình môi trường:** `backend/src/main/resources/application.properties` đọc `lenshub-rental/.env` thông qua `spring.config.import=optional:file:../.env[.properties]`. Luôn chạy Backend từ thư mục `lenshub-rental/backend/`.
- **Không nâng cấp dependency hoặc đổi công nghệ nền** (Spring Boot, Java, React, Vite, MySQL) khi không có yêu cầu.

## 2. Cấu trúc thư mục bắt buộc

### Backend (`lenshub-rental/backend/src/main/java/com/lenshub/`)
- `config/`: cấu hình Spring (`CorsConfig`). Không mở rộng CORS sang `PATCH` nếu API chỉ dùng `GET`/`POST`/`PUT`/`DELETE`/`OPTIONS`.
- `controller/`: chỉ định tuyến HTTP, trích xuất tham số/body, gọi `RentalService` và đóng gói response JSON. Không chứa câu lệnh truy vấn DB hoặc công thức tính tiền.
- `service/`: chứa toàn bộ logic nghiệp vụ, validate, tính toán VND, xử lý ngày tháng và quản lý `@Transactional`/khóa bản ghi.
- `repository/`: chỉ kế thừa `JpaRepository`, định nghĩa query method hoặc `@Lock` JPQL.
- `model/`: Entity JPA (`Device`, `Rental`, `RentalExtension`) và enum (`DeviceCategory`, `RentalStatus`).
- `dto/`: Request/Response DTO (`CreateRentalRequest`, `ExtendRentalRequest`, `ApiErrorResponse`, `ReturnReportResponse`). Endpoint `POST /api/rentals/{id}/return` nhận trực tiếp `JsonNode` (không có DTO `ReturnRentalRequest`) để kiểm tra nghiêm ngặt kiểu số nguyên của `damageFee`.
- `exception/`: `ApiException` và `GlobalExceptionHandler`.
- Test tự động đặt tại `lenshub-rental/backend/src/test/java/com/lenshub/`.

### Frontend (`lenshub-rental/frontend/src/`)
- `api/rentalsApi.js`: nơi duy nhất gọi `fetch("/api/...")` và chuyển lỗi HTTP thành `Error(data.error || ...)`.
- `App.jsx` (và component con tách gọn nếu cần trong `src/components/`): quản lý state giao diện, form, bộ lọc, modal/panel thao tác và hiển thị lỗi/thành công từ Backend.
- `styles.css`: CSS thuần nhất quán với bảng màu hiện tại (`#0f766e`, `#f8fafc`, `#1e293b`, `#cbd5e1`, `#e2e8f0`).

## 3. Quy ước đặt tên

- **Tất cả tên file, class, method, biến, bảng, cột mới** phải dùng tiếng Anh có nghĩa:
  - Class/Entity/DTO: `PascalCase` (ví dụ `RentalExtension`, `ExtendRentalRequest`, `ReturnReportResponse`).
  - Method/biến/field JSON: `camelCase` (ví dụ `extensionFee`, `lateFee`, `damageFee`, `refundAmount`, `extraCharge`, `returnedDate`, `addedDays`, `oldEndDate`, `newEndDate`, `extendedDate`).
  - Bảng/cột MySQL: `snake_case` (ví dụ `rental_extensions`, `rental_id`, `old_end_date`, `new_end_date`, `added_days`, `fee`, `extended_date`).
  - Hằng số nghiệp vụ: `UPPER_SNAKE_CASE` (`MAX_RENTAL_DAYS`, `MAX_EXTENSION_COUNT`, `MAX_ADDED_DAYS`, `FULL_PRICE_ADDED_DAYS`, `HALF_RATE_LATE_DAYS`).
- **Nhãn giao diện UI và thông báo người dùng** viết bằng tiếng Việt, nhất quán với `App.jsx` hiện có.

## 4. Quy tắc phân tầng và thiết kế API

- **Giữ nguyên tương thích ngược cho các endpoint cũ:**
  - `GET /api/health` → `{ "ok": true, "today": "YYYY-MM-DD" }`
  - `GET /api/devices` → `{ "devices": [...] }` (sắp xếp tăng dần theo `id`)
  - `GET /api/rentals` → `{ "rentals": [...] }` (sắp xếp tăng dần theo `id`, hỗ trợ kết hợp `status`, `category`, `date`)
  - `POST /api/rentals` → HTTP `201`, `{ "rental": { ... } }`
- **Endpoint mới:**
  - `GET /api/rentals/{id}` → HTTP `200`, `{ "rental": { ... }, "history": [ ... ] }`
  - `POST /api/rentals/{id}/pickup` → HTTP `200`, `{ "rental": { ... } }`
  - `POST /api/rentals/{id}/extend` → HTTP `200`, `{ "rental": { ... }, "fee": <int>, "history": [ ... ] }`
  - `POST /api/rentals/{id}/return` → HTTP `200`, `{ "rental": { ... } }`
  - `GET /api/rentals/report?from=YYYY-MM-DD&to=YYYY-MM-DD` → HTTP `200`, `{ "from": ..., "to": ..., "returnedCount": ..., "lateCount": ..., "lateRate": ..., "revenue": ... }`
- **Không dùng `PATCH`** để giữ tương thích với `CorsConfig` hiện có.
- **Không hardcode** ID thiết bị, ID đơn thuê, tên khách, ngày cụ thể hoặc số tiền từ `init.sql` ở cả Backend và Frontend.

## 5. Quy tắc xử lý lỗi

- Mọi lỗi API trả về đúng định dạng JSON `{ "error": "<thông báo tiếng Anh rõ nghĩa>" }`.
- Mã trạng thái HTTP bắt buộc:
  - `400 Bad Request`: dữ liệu đầu vào sai định dạng, thiếu tham số bắt buộc, ngày không tồn tại, `from > to`, `newEndDate <= endDate`, thêm > 7 ngày, `category`/`status` không hợp lệ, `damageFee` âm/không phải số nguyên/vượt giới hạn, JSON lỗi cú pháp, hoặc tham số path/query sai kiểu dữ liệu (`MethodArgumentTypeMismatchException`).
  - `404 Not Found`: không tìm thấy thiết bị hoặc đơn thuê.
  - `409 Conflict`: vi phạm trạng thái hoặc quy tắc nghiệp vụ (nhận máy không phải `RESERVED` hoặc ngoài kỳ thuê; gia hạn đơn `RETURNED`/`CANCELLED`, quá hạn, quá 2 lần hoặc trùng lịch; trả máy không phải `PICKED_UP`; thao tác lại trên đơn đã `RETURNED`).
- Tuyệt đối không để `DateTimeParseException`, `IllegalArgumentException`, `ArithmeticException` hoặc `MethodArgumentTypeMismatchException` rơi thành HTTP `500`.

## 6. Quy tắc nghiệp vụ, ngày tháng và tiền VND

- **Ngày hệ thống (`TODAY`):** luôn lấy qua `rentalService.getToday()` đọc từ cấu hình `lenshub.today` (`LENSHUB_TODAY` trong `.env`). Không gọi `LocalDate.now()` và không hardcode `"2026-12-21"`.
- **Kiểm tra ngày nghiêm ngặt:** mọi chuỗi ngày vào API phải qua `parseStrictDate(rawDate, fieldName)` kiểm tra regex `^\d{4}-\d{2}-\d{2}$` và `LocalDate.parse(...)` (từ chối ngày không có thật như `2026-13-01`, `2026-02-29`, `2026-04-31`, `2026-1-5`).
- **Quy ước khoảng ngày:** kỳ thuê `[startDate, endDate]` bao gồm cả hai đầu. Hàm `RentalService.periodsOverlap(startA, endA, startB, endB)` là nguồn chân lý duy nhất cho kiểm tra trùng lịch.
- **Trạng thái giữ thiết bị:** chỉ `RESERVED` và `PICKED_UP` giữ thiết bị; `CANCELLED` và `RETURNED` không chặn tạo đơn hoặc gia hạn.
- **Tính tiền VND:**
  - Tiền là số nguyên VND (`int` cho các cột hiện có trong bảng, `long` trong phép tính trung gian để tránh overflow, chuyển lại bằng `Math.toIntExact` khi lưu `int`; `revenue` trong báo cáo dùng `long`).
  - Mọi phép nhân phần trăm (`80%`, `50%`) phải làm tròn `HALF_UP` bằng số học nguyên (`(amount * percent + 50L) / 100L`) để tránh sai số dấu phẩy động `double`.
  - Quyết định trả sớm: **không hoàn tiền thuê cho những ngày chưa sử dụng** (xem `docs/specs/lenshub-rental.md`, mục 7).

## 7. Quy tắc database và transaction

- **Không sửa `lenshub-rental/database/init.sql`** vì giảng viên sẽ chạy ứng dụng trên bộ dữ liệu khác có cùng cấu trúc bảng gốc.
- Bảng lịch sử gia hạn mới (`rental_extensions`) được khai báo qua `@Entity RentalExtension` và tự tạo nhờ `spring.jpa.hibernate.ddl-auto=update` khi Backend khởi động.
- **Transaction & chống race condition:**
  - `createRental`, `extendRental`, `pickUpRental`, `returnRental` đều phải có `@Transactional`.
  - Thứ tự khóa cố định để tránh deadlock:
    - `createRental`: khóa `Device` (`PESSIMISTIC_WRITE`) trước khi kiểm tra trùng lịch và lưu `Rental`.
    - `extendRental`: đọc `deviceId` của đơn → khóa `Device` (`PESSIMISTIC_WRITE`) → khóa `Rental` (`PESSIMISTIC_WRITE`), kiểm tra lại trạng thái, `endDate`, `extensionCount` và trùng lịch trước khi cập nhật `Rental` + thêm `RentalExtension`.
    - `pickUpRental` / `returnRental`: khóa `Rental` (`PESSIMISTIC_WRITE`).
- Mọi thao tác cập nhật `rentals` kèm ghi `rental_extensions` phải nằm trong cùng một `@Transactional` để bảo đảm tính nguyên tử (rollback toàn bộ nếu lỗi).
- **Cảnh báo:** không tự ý chạy `database/init.sql` khi chưa kiểm tra và cảnh báo trước vì script thực thi `DROP DATABASE IF EXISTS lenshub_db;`.

## 8. Quy tắc Frontend

- Giao tiếp Backend chỉ qua `src/api/rentalsApi.js`.
- Form tạo đơn phải chọn mặc định `deviceId` động từ danh sách thiết bị tải từ `GET /api/devices` và ngày mặc định dựa theo `today` từ `GET /api/health` (không hardcode `"1"` hay `"2026-12-24"`).
- Các bộ lọc `status`, `category`, `date` phải giữ nguyên trạng thái của nhau khi thay đổi bất kỳ bộ lọc nào và truyền đầy đủ qua query string.
- Mỗi thao tác (Nhận máy, Gia hạn, Trả máy) phải gọi API thật, hiển thị thông báo thành công/lỗi rõ ràng và tải lại danh sách đơn từ Backend.
- Lịch sử gia hạn phải đọc từ Backend/MySQL (`GET /api/rentals/{id}`), không lưu chỉ trong React state.
- Mọi số tiền hiển thị bằng VND định dạng `vi-VN` (giống hàm `money` hiện có).
- `npm run build` tại `lenshub-rental/frontend/` phải chạy không lỗi và trình duyệt không có lỗi đỏ trên Console.

## 9. Quy tắc kiểm thử

- Phải có cả kiểm thử tự động trong `backend/src/test/` (JUnit 5 kiểm tra các công thức, validate, biên ngày, trả sớm, báo cáo) và kiểm thử thực tế với Backend + MySQL + React đang chạy.
- Mọi ca kiểm thử trong `submission.md` phải ghi input và output từ lần chạy thật; tuyệt đối không ghi kết quả dự đoán hoặc giả mạo.
- Sau khi sửa mỗi nhóm chức năng, phải chạy kiểm thử tương ứng trước khi sang task tiếp theo.

## 10. Tệp và giá trị cấm sửa tùy tiện / quy tắc bảo mật Git

- **Không sửa:** `sample-agent.diff`, `lenshub-rental/database/init.sql`, giá trị `LENSHUB_TODAY` trong `lenshub-rental/.env`.
- **Không đọc/in/ghi/commit** giá trị `DB_PASSWORD` hoặc nội dung bí mật của `.env` vào tài liệu, log, commit message hoặc `submission.md`.
- **Không commit:** `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`.
- **Quy trình Git:** commit đầu tiên là starter-kit nguyên bản; ít nhất 3 commit tiến độ; luôn kiểm tra `git status`, `git diff`, `git diff --stat` và xác nhận không có `.env` trong staged files trước khi commit.

## 11. Quy trình xác minh trước khi báo hoàn thành

1. Backend build/test: `.\gradlew.bat test` và chạy thật bằng `.\gradlew.bat bootRun` từ `lenshub-rental/backend/`.
2. Frontend build: `npm run build` từ `lenshub-rental/frontend/` không lỗi.
3. Kiểm thử API thật trên MySQL cho toàn bộ ca thành công/lỗi của mục 4.1, 4.2, 4.3 và hồi quy chức năng cũ.
4. Kiểm thử UI trên trình duyệt: lọc kết hợp, nhận máy, gia hạn, xem lịch sử, trả máy, xem báo cáo, tải lại trang xác nhận dữ liệu bền vững, kiểm tra Console không lỗi đỏ, tạo đơn & chặn trùng lịch.
5. Kiểm tra Git: `git log --oneline`, `git diff --stat <commit-đầu> HEAD`, `git status` sạch, không có file nhạy cảm/build bị track.
6. Hoàn thiện `submission.md` bằng số liệu chạy thật.
