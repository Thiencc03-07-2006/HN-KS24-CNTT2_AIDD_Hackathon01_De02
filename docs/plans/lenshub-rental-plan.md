# Kế hoạch triển khai — LensHub Rental

Kế hoạch này chia công việc thành **12 task nhỏ** theo đúng thứ tự phụ thuộc, bám sát `AGENTS.md` và `docs/specs/lenshub-rental.md`. Mỗi task đều có phạm vi file rõ ràng, kết quả mong đợi, cách kiểm thử và điều kiện hoàn thành độc lập.

## Lộ trình commit dự kiến (sau commit đầu tiên `21fb477`)

1. `21fb477` — `chore: initial unmodified starter-kit` *(đã hoàn thành)*
2. `docs: add AGENTS.md, spec, and implementation plan` *(sau khi rà soát Task 12 / tài liệu)*
3. `feat(backend): fix date filter, add category filter, and pickup API` *(Task 2–4)*
4. `feat(backend): add extension history table, extend API, return settlement, and report API` *(Task 5–8)*
5. `feat(frontend): integrate filters, pickup, extend history, return, and report UI` *(Task 9)*
6. `test(backend): add tests, verify sample-agent diff review, and finalize submission` *(Task 10–12)*

---

## Task 1 — Chuẩn bị và xác minh môi trường

- **Phụ thuộc:** Không.
- **Mục tiêu:** Bảo đảm MySQL (`lenshub_db`), Gradle wrapper, và thư viện Frontend sẵn sàng trước khi triển khai code.
- **File dự kiến ảnh hưởng:** Không sửa mã nguồn; cài `lenshub-rental/frontend/node_modules/` (ignored), khởi tạo `lenshub_db` bằng `lenshub-rental/database/init.sql` **sau khi được người dùng xác nhận**.
- **Công việc cụ thể:**
  1. Kiểm tra lại `lenshub_db` chưa tồn tại (đã xác nhận chưa tồn tại).
  2. Sau khi người dùng đồng ý, chạy `lenshub-rental/database/init.sql` để tạo `lenshub_db` với 6 thiết bị và 20 đơn mẫu (không sửa `init.sql` và không sửa `.env`).
  3. Xác minh bảng `devices` (6 dòng) và `rentals` (20 dòng).
  4. Chạy `npm install` tại `lenshub-rental/frontend/` (kiểm tra `git status` không bị thêm `node_modules/`).
- **Kết quả mong đợi:** MySQL có `lenshub_db` với đủ 6 thiết bị, 20 đơn; `node_modules` sẵn sàng; `.env` không đổi.
- **Cách kiểm thử:**
  - Truy vấn `SELECT COUNT(*) FROM devices` (= 6) và `SELECT COUNT(*) FROM rentals` (= 20).
  - Kiểm tra `git status` chỉ hiển thị file tài liệu mới nếu chưa commit tài liệu.
- **Điều kiện hoàn thành:** DB truy vấn được từ Backend `.\gradlew.bat bootRun` và `GET /api/health` trả `{"ok":true,"today":"2026-12-21"}`.

---

## Task 2 — Sửa lỗi lọc ngày và củng cố xử lý ngoại lệ chung

- **Phụ thuộc:** Task 1.
- **Mục tiêu:** Sửa triệt để 2 lỗi lọc ngày (`endDate == D` bị sót và ngày sai trả `500`) và chuẩn hoá lỗi HTTP `400` cho tham số sai kiểu.
- **File dự kiến ảnh hưởng:**
  - `lenshub-rental/backend/src/main/java/com/lenshub/service/RentalService.java`
  - `lenshub-rental/backend/src/main/java/com/lenshub/exception/GlobalExceptionHandler.java`
- **Công việc cụ thể:**
  1. Trong `RentalService.listRentals`: thay `LocalDate.parse(dateFilter)` bằng `parseStrictDate(dateFilter, "date")`.
  2. Đổi điều kiện lọc ngày từ `r.getEndDate().isAfter(targetDate)` sang `!r.getEndDate().isBefore(targetDate)`.
  3. Trong `GlobalExceptionHandler`: thêm handler trả JSON `{ "error": "..." }` HTTP `400` cho `MethodArgumentTypeMismatchException` và `MissingServletRequestParameterException`.
- **Kết quả mong đợi:** Lọc ngày `D` trả đủ mọi đơn `startDate <= D <= endDate`; ngày sai định dạng hoặc không tồn tại trả HTTP `400`.
- **Cách kiểm thử:**
  - Gọi `GET /api/rentals?date=2026-12-22` (thấy đủ đơn kết thúc `2026-12-22`, ví dụ #3, #6).
  - Gọi `GET /api/rentals?date=2026-12-21` (thấy đủ đơn bắt đầu `2026-12-21`, ví dụ #1).
  - Gọi `date=2026-13-01`, `date=2026-02-29`, `date=abc`, `date=2026-12-5` → đều HTTP `400` `{ "error": "..." }`.
- **Điều kiện hoàn thành:** Tất cả ca trên trả đúng status và nội dung; không còn HTTP `500`.

---

## Task 3 — Bổ sung lọc loại thiết bị (`category`)

- **Phụ thuộc:** Task 2.
- **Mục tiêu:** Hỗ trợ lọc `category` (`CAMERA` / `LENS`) kết hợp đồng thời với `status` và `date`.
- **File dự kiến ảnh hưởng:**
  - `lenshub-rental/backend/src/main/java/com/lenshub/controller/RentalController.java`
  - `lenshub-rental/backend/src/main/java/com/lenshub/service/RentalService.java`
- **Công việc cụ thể:**
  1. Thêm `@RequestParam(required = false) String category` vào `RentalController.listRentals`.
  2. Trong `RentalService.listRentals`: parse nghiêm ngặt `DeviceCategory.valueOf(categoryFilter)` (bỏ qua nếu null/rỗng `""`; sai trả `400 { "error": "Invalid category filter" }`).
  3. Lọc đồng thời theo `status`, `category`, `date` (toán tử `AND`), giữ nguyên sắp xếp `id ASC`.
- **Kết quả mong đợi:** Lọc riêng từng tiêu chí và kết hợp cả 3 tiêu chí trả đúng tập đơn; loại sai trả HTTP `400`.
- **Cách kiểm thử:**
  - Gọi `category=CAMERA`, `category=LENS`.
  - Gọi `category=DRONE`, `category=camera` → HTTP `400`.
  - Gọi `category=LENS&status=PICKED_UP&date=2026-12-22` và đối chiếu thủ công từng đơn trả về.
- **Điều kiện hoàn thành:** Đúng tập đơn, đúng thứ tự `id ASC`, không phá vỡ gọi API cũ không có `category`.

---

## Task 4 — Chức năng nhận máy (`pickup`) và bảo vệ transaction/lock cho tạo đơn

- **Phụ thuộc:** Task 3.
- **Mục tiêu:** Hoàn thiện `POST /api/rentals/{id}/pickup` theo mục 4.1 và bổ sung khóa `Device` + `@Transactional` cho `createRental`.
- **File dự kiến ảnh hưởng:**
  - `lenshub-rental/backend/src/main/java/com/lenshub/repository/DeviceRepository.java`
  - `lenshub-rental/backend/src/main/java/com/lenshub/repository/RentalRepository.java`
  - `lenshub-rental/backend/src/main/java/com/lenshub/service/RentalService.java`
  - `lenshub-rental/backend/src/main/java/com/lenshub/controller/RentalController.java`
- **Công việc cụ thể:**
  1. Thêm `@Lock(LockModeType.PESSIMISTIC_WRITE)` query `findByIdForUpdate` trên `DeviceRepository` và `RentalRepository`.
  2. Cập nhật `createRental` với `@Transactional`, khóa `Device` trước khi kiểm tra trùng lịch, tính tiền bằng `Math.toIntExact(days * (long) device.getDailyRate())`.
  3. Viết `pickUpRental(Long rentalId)` với `@Transactional`: khóa `Rental` (`404` nếu không có), kiểm tra `status == RESERVED` (`409`), kiểm tra `startDate <= today <= endDate` (`409`), đổi sang `PICKED_UP` và lưu.
  4. Mở endpoint `POST /api/rentals/{id}/pickup`.
- **Kết quả mong đợi:** Chỉ đơn `RESERVED` trong kỳ thuê được nhận và chuyển thành `PICKED_UP`; các ca lỗi trả đúng `400`/`404`/`409`.
- **Cách kiểm thử:**
  - Nhận đơn không tồn tại (`404`), id không phải số (`400`), đơn `PICKED_UP`/`RETURNED`/`CANCELLED` (`409`), đơn `RESERVED` chưa tới ngày / đã quá ngày (`409`).
  - Nhận đơn `RESERVED` hợp lệ trong kỳ thuê (`200`, `status = PICKED_UP`), kiểm tra lại trong DB.
- **Điều kiện hoàn thành:** Toàn bộ ca thành công/lỗi đúng HTTP status; tạo đơn cũ vẫn hoạt động bình thường.

---

## Task 5 — Thiết kế Entity & Repository lịch sử gia hạn (`rental_extensions`)

- **Phụ thuộc:** Task 4.
- **Mục tiêu:** Tạo schema MySQL lưu bền vững lịch sử gia hạn mà không sửa `database/init.sql`.
- **File dự kiến ảnh hưởng:**
  - `lenshub-rental/backend/src/main/java/com/lenshub/model/RentalExtension.java` *(mới)*
  - `lenshub-rental/backend/src/main/java/com/lenshub/repository/RentalExtensionRepository.java` *(mới)*
- **Công việc cụ thể:**
  1. Tạo Entity `RentalExtension` ánh xạ bảng `rental_extensions` gồm `id`, `rentalId` (hoặc `@ManyToOne` tới `Rental` + FK `rental_id`), `oldEndDate`, `newEndDate`, `addedDays`, `fee`, `extendedDate`, kèm index `idx_rental_extensions_rental_id`.
  2. Lưu ý: trả JSON trường `rentalId` (dạng số `Long`) để payload gọn nhẹ và không lồng lại toàn bộ object `Rental`.
  3. Tạo `RentalExtensionRepository` với `findByRentalIdOrderByIdAsc(Long rentalId)`.
- **Kết quả mong đợi:** Khi Backend khởi động (`ddl-auto=update`), bảng `rental_extensions` tự động được tạo trong MySQL với đủ cột, FK tới `rentals(id)` và index.
- **Cách kiểm thử:** Khởi động Backend, chạy `DESCRIBE rental_extensions;` và `SHOW CREATE TABLE rental_extensions;` trên MySQL.
- **Điều kiện hoàn thành:** Schema khớp Spec mục 8; `init.sql` không bị chỉnh sửa.

---

## Task 6 — Chức năng gia hạn đơn thuê, tính phí bậc thang & API chi tiết/lịch sử

- **Phụ thuộc:** Task 5.
- **Mục tiêu:** Hoàn thiện `GET /api/rentals/{id}` và `POST /api/rentals/{id}/extend` đúng quy tắc 4.2, có transaction và chống race condition.
- **File dự kiến ảnh hưởng:**
  - `lenshub-rental/backend/src/main/java/com/lenshub/dto/ExtendRentalRequest.java` *(mới)*
  - `lenshub-rental/backend/src/main/java/com/lenshub/service/RentalService.java`
  - `lenshub-rental/backend/src/main/java/com/lenshub/controller/RentalController.java`
- **Công việc cụ thể:**
  1. Tách helper thuần `calculateExtensionFee(int dailyRate, int addedDays)` dùng số học nguyên `HALF_UP` (1–3 ngày: 100%, ≥ 4 ngày: 80%) và `Math.toIntExact`.
  2. Viết `getRentalDetail(Long rentalId)` trả `{ "rental": ..., "history": ... }` (`404` nếu không tồn tại).
  3. Viết `extendRental(Long rentalId, String rawNewEndDate)` với `@Transactional`:
     - Đọc đơn (`404` nếu không thấy) để lấy `deviceId`.
     - Khóa `Device` (`PESSIMISTIC_WRITE`), rồi khóa `Rental` (`PESSIMISTIC_WRITE`).
     - Validate theo thứ tự: trạng thái (`RESERVED`/`PICKED_UP` → else `409`), `newEndDate` hợp lệ & `> oldEndDate` & `addedDays <= 7` (`400`), không quá hạn (`oldEndDate >= today` → else `409`), `extensionCount < 2` (`409`), không trùng lịch trên `[oldEndDate + 1, newEndDate]` qua `periodsOverlap` với các đơn `RESERVED`/`PICKED_UP` khác cùng thiết bị (`409`).
     - Cập nhật `endDate`, `extensionCount + 1`, `extensionFee + fee` (kiểm tra overflow `Math.toIntExact`), lưu `RentalExtension` với `extendedDate = today`.
     - Trả `{ "rental": saved, "fee": fee, "history": history }`.
  4. Mở `GET /api/rentals/{id}` và `POST /api/rentals/{id}/extend` (chấp nhận body rỗng `required = false` để lỗi validation trả đúng `404`/`409`/`400`).
- **Kết quả mong đợi:** Phí bậc thang chính xác; chặn đủ ca lỗi 400/404/409; lịch sử lưu nguyên tử trong MySQL.
- **Cách kiểm thử:** Kiểm thử thêm 1, 3, 4, 5, 7, 8 ngày; ngày sai/không sau ngày cũ; đơn quá hạn/CANCELLED/RETURNED/không tồn tại; lần 2 và lần 3; trùng lịch (kể cả `other.startDate == newEndDate`); đi qua ngày của đơn `CANCELLED`; đối chiếu `SELECT * FROM rental_extensions;`.
- **Điều kiện hoàn thành:** Mọi ca trong TC-42-01..TC-42-10 PASS và `rental_extensions` khớp với `rentals.extension_count` / `extension_fee`.

---

## Task 7 — Chức năng trả máy, quyết toán tiền cọc & quy tắc trả sớm

- **Phụ thuộc:** Task 6.
- **Mục tiêu:** Hoàn thiện `POST /api/rentals/{id}/return` đúng quy tắc 4.3 và quyết định trả sớm (không hoàn tiền thuê ngày chưa sử dụng).
- **File dự kiến ảnh hưởng:**
  - `lenshub-rental/backend/src/main/java/com/lenshub/service/RentalService.java`
  - `lenshub-rental/backend/src/main/java/com/lenshub/controller/RentalController.java`
- **Công việc cụ thể:**
  1. Tách helper thuần `parseDamageFee(JsonNode body)` (thiếu body / `{}` / `null` → `0`; bắt buộc là JSON object, nếu có `damageFee != null` thì phải `isIntegralNumber() && canConvertToInt() && >= 0`, ngược lại `400`).
  2. Tách helper thuần `calculateLateFee(int dailyRate, int deposit, long lateDays)` (ngày 1–2: 50%, ngày 3+: 100%, số học nguyên `HALF_UP`, trần bằng `deposit`).
  3. Viết `returnRental(Long rentalId, JsonNode body)` với `@Transactional` khóa `Rental`:
     - `404` nếu không tồn tại.
     - `409` nếu trạng thái khác `PICKED_UP`.
     - Parse `damageFee` (`400` nếu sai).
     - Tính `lateDays = max(0, today - endDate)`, `lateFee`, `totalCharge`, `refundAmount`, `extraCharge`.
     - Trả sớm (`today < endDate`): `lateDays = 0`, `lateFee = 0`, giữ nguyên `rentalFee`, `extensionFee`, `startDate`, `endDate`.
     - Cập nhật `status = RETURNED`, `returnedDate = today`, 4 trường tiền quyết toán và trả `{ "rental": saved }`.
  4. Mở `POST /api/rentals/{id}/return` với `@RequestBody(required = false) JsonNode body`.
- **Kết quả mong đợi:** Quyết toán chính xác mọi trường hợp (sớm, đúng hạn, trễ 1–2 ngày, trễ ≥ 3 ngày, chạm trần cọc, hoàn cọc, hoà cọc, thu thêm); sau `RETURNED` không thể nhận/gia hạn/trả lại (`409`).
- **Cách kiểm thử:** Gọi API thật và kiểm chứng toàn bộ TC-43-01..TC-43-09 (gồm `damageFee` âm, `100.5`, `100.0`, `"100"`, `"abc"`, `true`, `null`, `{}`).
- **Điều kiện hoàn thành:** Mọi bất biến `refundAmount == 0 || extraCharge == 0` và `deposit - totalCharge == refundAmount - extraCharge` đúng 100%, khớp quyết định trả sớm.

---

## Task 8 — Chức năng báo cáo trả máy

- **Phụ thuộc:** Task 7.
- **Mục tiêu:** Hoàn thiện `GET /api/rentals/report?from=YYYY-MM-DD&to=YYYY-MM-DD`.
- **File dự kiến ảnh hưởng:**
  - `lenshub-rental/backend/src/main/java/com/lenshub/dto/ReturnReportResponse.java` *(mới)*
  - `lenshub-rental/backend/src/main/java/com/lenshub/repository/RentalRepository.java`
  - `lenshub-rental/backend/src/main/java/com/lenshub/service/RentalService.java`
  - `lenshub-rental/backend/src/main/java/com/lenshub/controller/RentalController.java`
- **Công việc cụ thể:**
  1. Thêm query method `findByStatusAndReturnedDateBetweenOrderByIdAsc(RentalStatus status, LocalDate from, LocalDate to)` trong `RentalRepository`.
  2. Viết `getReturnReport(String rawFrom, String rawTo)`: parse nghiêm ngặt cả `from` và `to` (`400` nếu thiếu/sai), kiểm tra `!from.isAfter(to)` (`400` nếu `from > to`), tính `returnedCount`, `lateCount` (`returnedDate.isAfter(endDate)`), `lateRate` (`HALF_UP`, `0` nếu `returnedCount == 0`), `revenue` (`long` tổng `rentalFee + extensionFee + lateFee + damageFee`).
  3. Mở `@GetMapping("/report")` trong `RentalController` với `@RequestParam(required = false)`.
- **Kết quả mong đợi:** Báo cáo đúng mọi khoảng ngày (gồm hai đầu và khoảng 1 ngày); không bị xung đột route với `/{id}`; sai tham số trả `400`.
- **Cách kiểm thử:** Gọi báo cáo trên khoảng có dữ liệu `init.sql` (`2026-12-01`..`2026-12-21` → 5 đơn, 3 trễ, `60%`, `4.280.000 VND`), khoảng rỗng (`0, 0, 0, 0`), khoảng 1 ngày biên, thiếu `from`/`to`, ngày sai, `from > to`.
- **Điều kiện hoàn thành:** Số liệu khớp 100% đối chiếu thủ công và SQL.

---

## Task 9 — Tích hợp giao diện React

- **Phụ thuộc:** Task 8.
- **Mục tiêu:** Đưa đầy đủ chức năng 4.1, 4.2, 4.3 lên React UI mà không làm hỏng luồng cũ và không hardcode dữ liệu mẫu.
- **File dự kiến ảnh hưởng:**
  - `lenshub-rental/frontend/src/api/rentalsApi.js`
  - `lenshub-rental/frontend/src/App.jsx`
  - `lenshub-rental/frontend/src/styles.css`
- **Công việc cụ thể:**
  1. Trong `rentalsApi.js`: bổ sung `category` cho `fetchRentals`; thêm `fetchRentalDetail(id)`, `pickUpRental(id)`, `extendRental(id, newEndDate)`, `returnRental(id, damageFee)`, `fetchReturnReport(from, to)`.
  2. Trong `App.jsx`:
     - Chọn mặc định `deviceId` từ `devices[0]` sau khi tải `GET /api/devices` và ngày mặc định dựa theo `today` từ `GET /api/health`.
     - Thêm ô chọn `category` (`CAMERA` / `LENS`) và nút xoá bộ lọc, giữ nguyên giá trị các bộ lọc khác khi thay đổi 1 bộ lọc.
     - Mở rộng bảng danh sách hiển thị loại thiết bị, số lần gia hạn, thông tin quyết toán khi đã trả, và cột **Thao tác** (`Nhận máy`, `Gia hạn`, `Lịch sử`, `Trả máy`).
     - Thêm khu vực panel/form thao tác Gia hạn + xem Lịch sử (luôn lấy từ `GET /api/rentals/{id}`), và form Trả máy (nhập `damageFee` tùy chọn, hiển thị kết quả quyết toán).
     - Thêm card **Báo cáo trả máy** (`from`, `to`, nút `Xem báo cáo`, hiển thị 4 chỉ số + lỗi nếu nhập sai).
  3. Cập nhật `styles.css` gọn gàng, nhất quán bảng màu hiện có.
- **Kết quả mong đợi:** Thực hiện trọn vẹn mọi nghiệp vụ từ trình duyệt, reload trang vẫn thấy dữ liệu và lịch sử gia hạn từ MySQL.
- **Cách kiểm thử:** `npm run build` thành công + thao tác thực tế trên trình duyệt (TC-UI-01), kiểm tra Console không có lỗi đỏ.
- **Điều kiện hoàn thành:** Build sạch, UI dễ dùng, không lỗi Console, không hardcode ID/ngày/số tiền.

---

## Task 10 — Kiểm thử tự động và kiểm thử hồi quy toàn diện

- **Phụ thuộc:** Task 9.
- **Mục tiêu:** Đảm bảo có cả bộ JUnit test và bằng chứng API/UI thực tế trên DB thật; không hồi quy chức năng cũ.
- **File dự kiến ảnh hưởng:**
  - `lenshub-rental/backend/src/test/java/com/lenshub/service/RentalServiceTest.java` *(mới)*
  - `lenshub-rental/backend/src/test/java/com/lenshub/controller/RentalControllerTest.java` *(mới, nếu cần)*
- **Công việc cụ thể:**
  1. Viết JUnit 5 test bao phủ công thức phí gia hạn (bao gồm tỷ lệ giá lẻ `HALF_UP`), phí trễ + trần cọc, quyết toán, trả sớm, parse `damageFee`, báo cáo (kể cả tỷ lệ `1/3`, `2/3`, rỗng) và lọc ngày/loại (không phụ thuộc ID cố định).
  2. Chạy `.\gradlew.bat test` từ `lenshub-rental/backend/`.
  3. Chạy kịch bản kiểm thử API thật cho toàn bộ TC-41, TC-42, TC-43, TC-REG (ghi lại lệnh và output thật). Lưu ý nếu cần nạp lại dữ liệu gốc `init.sql` để chạy bộ bằng chứng sạch, phải cảnh báo và thực hiện đúng trình tự Dừng Backend → nạp `init.sql` → Bật Backend.
  4. Mở trình duyệt kiểm tra đủ 10 bước kiểm thử tích hợp UI (lọc, nhận, gia hạn, xem lịch sử, trả, báo cáo, reload, đối chiếu dữ liệu, Console, tạo đơn & chặn trùng lịch).
  5. Thử kiểm chứng thêm kịch bản chạy với giá trị dữ liệu mới (tạo thiết bị/đơn mới qua API hoặc test độc lập) để chắc chắn không có hardcode.
- **Kết quả mong đợi:** 100% test tự động PASS; mọi ca API/UI thực tế khớp Spec; không lỗi Console.
- **Cách kiểm thử:** Output `.\gradlew.bat test`, kết quả HTTP/JSON thực tế, log SQL kiểm tra bảng `rental_extensions`, kết quả kiểm tra trình duyệt.
- **Điều kiện hoàn thành:** Lưu đầy đủ bằng chứng thật để điền vào `submission.md`.

---

## Task 11 — Phản biện `sample-agent.diff`

- **Phụ thuộc:** Task 10 (có thể đọc song song sau Spec, không sửa file gốc).
- **Mục tiêu:** Phân tích chính xác đúng 3 lỗi nghiệp vụ trong `sample-agent.diff` và đối chiếu với PDF mục 3, 4.
- **File dự kiến ảnh hưởng:** Chỉ ghi kết quả vào `submission.md` (tuyệt đối **không sửa** `sample-agent.diff`).
- **Công việc cụ thể:**
  1. Đọc kỹ từng hunk trong `sample-agent.diff`.
  2. Xác định chính xác 3 lỗi nghiệp vụ; với mỗi lỗi ghi: đoạn mã lỗi, quy tắc bị vi phạm, hậu quả thực tế, ví dụ bằng dữ liệu mẫu `init.sql`, cách sửa đúng.
  3. Xác minh `git diff sample-agent.diff` rỗng.
- **Kết quả mong đợi:** Bảng mục 5 trong `submission.md` có đủ 3 dòng chính xác, rõ ràng, đối chiếu đúng code và PDF.
- **Cách kiểm thử:** Kiểm tra lại từng dòng mã dẫn chứng trong `sample-agent.diff` và kiểm tra phép tính ví dụ bằng dữ liệu `init.sql`.
- **Điều kiện hoàn thành:** Đủ 3 lỗi, mỗi lỗi đầy đủ đoạn mã + hậu quả/ví dụ + cách sửa; `sample-agent.diff` nguyên vẹn.

---

## Task 12 — Hoàn thiện `submission.md`, kiểm tra Git & bàn giao

- **Phụ thuộc:** Task 11.
- **Mục tiêu:** Hoàn thiện phiếu nộp bài bằng bằng chứng chạy thật và bảo đảm repository sạch, đúng chuẩn chấm điểm.
- **File dự kiến ảnh hưởng:** `submission.md`.
- **Công việc cụ thể:**
  1. Điền đầy đủ các mục 1–6 của `submission.md` (không xoá cấu trúc biểu mẫu bắt buộc).
  2. Chạy `npm run build` trong `lenshub-rental/frontend/` và dán kết quả thật.
  3. Kiểm tra không có `.env`, mật khẩu, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/` trong git history hay staged files.
  4. Commit cuối cùng, kiểm tra `git log --oneline`, `git diff --stat 21fb477 HEAD`, `git status` sạch, rồi cập nhật đúng output thật vào mục 6 nếu cần commit cuối. (Lưu ý tránh vòng lặp thay đổi `git diff --stat`: chạy `git diff --stat 21fb477 HEAD` cho các commit code/tài liệu rồi ghi nhận chính xác, hoặc ghi rõ commit thống kê.)
- **Kết quả mong đợi:** `submission.md` đầy đủ bằng chứng thật; Git có commit đầu nguyên bản + ≥ 3 commit tiến độ; `git status` sạch.
- **Cách kiểm thử:** Chạy `git log --oneline`, `git status`, `git ls-files | Select-String "\.env$|node_modules|/build/|\.gradle"`.
- **Điều kiện hoàn thành:** Không có file nhạy cảm/build bị track; báo cáo bàn giao theo đủ 12 mục.

---

## Trạng thái đối chiếu thực tế (snapshot tại commit `1c6e06a`, cập nhật `2026-12-18`)

> Bảng dưới đây ghi nhận trạng thái thực tế dựa trên mã nguồn, lịch sử Git, lần chạy lại `120/120` unit/MockMvc test + `npm run build` ngày `2026-12-18` và bằng chứng phiên trước trong `submission.md`. Các kiểm tra live MySQL / `bootRun` / Chrome chưa tái chạy trong phiên docs-only được giữ đúng trạng thái `NOT VERIFIED` hoặc `PARTIAL`.

| Task | Commit liên quan | Trạng thái | Ghi chú bằng chứng |
|---|---|---|---|
| Task 1 — Môi trường & `init.sql` | `21fb477` (baseline) | **NOT VERIFIED** *(tái xác minh phiên này)* | Port `3306` đang nghe, `node_modules` đã có, `init.sql` nguyên vẹn; kết quả nạp DB 6/20 dòng là bằng chứng phiên trước (`submission.md` §2). Không chạy lại `init.sql` và không đọc `.env`. |
| Task 2 — Sửa lọc ngày & `GlobalExceptionHandler` | `6abf6d2` | **PASS** | Code + fresh unit/MockMvc test (`120/120` suite) PASS. |
| Task 3 — Lọc `category` | `6abf6d2` | **PASS** | Code + fresh unit/MockMvc test PASS. |
| Task 4 — `pickup` & khóa `createRental` | `6abf6d2` | **PASS** | Code + `@Transactional`/lock + fresh unit/MockMvc test PASS; API thật ghi nhận phiên trước. |
| Task 5 — `RentalExtension` & repository | `dd0df63`, `a9c6e76` | **PASS** *(static/code)* | Entity, FK, index, explicit JPQL PASS; DDL thực tế trên MySQL là bằng chứng phiên trước (`submission.md` §3), chưa tái truy vấn sống. |
| Task 6 — `extend` & `GET /{id}` | `dd0df63`, `bab2bc2` | **PASS** | Code + khóa `Device → Rental` + fresh unit/MockMvc test PASS; concurrency C1/C1b/C2/C3 ghi nhận phiên trước. |
| Task 7 — `return` & quyết định trả sớm | `dd0df63` | **PASS** | Khớp Spec §7, fresh unit/MockMvc test PASS; API thật ghi nhận phiên trước. |
| Task 8 — Báo cáo trả máy `report` | `dd0df63` | **PASS** | Route `/report`, công thức `HALF_UP`, fresh unit/MockMvc test PASS; SQL đối chiếu ghi nhận phiên trước. |
| Task 9 — Giao diện React | `a86aa67`, `bab2bc2` | **PARTIAL** | Code + race guards + fresh `npm run build` PASS; chưa tái kiểm tra Console live trong phiên này và có 3 log 404 `/favicon.ico` ghi nhận từ starter-kit. |
| Task 10 — Kiểm thử tự động & hồi quy thực tế | `6abf6d2`..`1c6e06a` | **PARTIAL** | `120/120` unit/MockMvc (mock repo) chạy mới PASS; kiểm thử live API/concurrency/10 bước Chrome UI chưa tái chạy trong phiên docs-only (không có file screenshot/script CDP trong repo). |
| Task 11 — Phản biện `sample-agent.diff` | `2540911`, `a22481f` | **PASS** | `sample-agent.diff` nguyên vẹn; cả 3 lỗi nghiệp vụ (dòng 294, 299, 305–307) xác minh chính xác. |
| Task 12 — `submission.md`, Git & bàn giao | `a22481f`, `1c6e06a` *(trước commit tài liệu cuối)* | **PARTIAL** | Đã cập nhật đồng bộ tài liệu trước khi tạo commit tài liệu cuối (không ghi trước commit hash mới); chưa xác minh nộp link repo lên hệ thống thi. |
