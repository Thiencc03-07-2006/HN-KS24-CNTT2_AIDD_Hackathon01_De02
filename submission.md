# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 02
- **Họ và tên:** Cao Chí Thiện
- **Lớp:** HN-KS24-CNTT2
- **Link repository GitHub:** https://github.com/Thiencc03-07-2006/HN-KS24-CNTT2_AIDD_Hackathon01_De02
- **Hệ điều hành:** Windows
- **Phiên bản Java, Node.js:** Java 17.0.21.1 (Eclipse Adoptium Temurin), Node.js v26.15.0

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này). Ghi rõ tệp và mục chứa quyết định của bạn về trường hợp trả máy sớm (mục 4.3):

```text
- Quy ước dự án: AGENTS.md
- Đặc tả nghiệp vụ: docs/specs/lenshub-rental.md
- Kế hoạch triển khai (12 task): docs/plans/lenshub-rental-plan.md
- Quyết định trả máy sớm (mục 4.3): docs/specs/lenshub-rental.md — Mục 7
  "Quyết định nghiệp vụ tự chọn — Trả máy sớm (Mục 4.3)":
  Chọn Phương án A — KHÔNG hoàn tiền thuê cho những ngày chưa sử dụng.
  (lateDays = 0, lateFee = 0, giữ nguyên rentalFee/extensionFee/startDate/endDate,
  refundAmount = max(0, deposit - damageFee), extraCharge = max(0, damageFee - deposit),
  returnedDate = TODAY, status = RETURNED và giải phóng thiết bị ngay.)
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Lọc theo ngày, theo loại, nhận máy)

Ghi đầu vào và kết quả chạy thật: ca thành công và ca lỗi (VD: lọc ngày `2026-12-22`, ngày sai, loại sai, nhận máy chưa tới ngày, nhận máy đơn không tồn tại).

```shell
# Khởi tạo DB (đã được người dùng xác nhận) & chạy Backend:
Get-Content lenshub-rental/database/init.sql -Raw -Encoding UTF8 | mysql.exe -u root -h localhost -P 3306
cd lenshub-rental/backend && .\gradlew.bat bootRun --console=plain
curl.exe -s -i http://localhost:8080/api/health
# Bộ kiểm thử JUnit 5 + MockMvc:
.\gradlew.bat test --console=plain
# Kịch bản API thật trên MySQL 8.0.45 (localhost:8080/api)
```

```text
# Database initialization & Health API (MySQL 8.0.45, DESKTOP-VRM7TEG:3306):
INIT_EXIT=0, VERIFY_EXIT=0 | Tables: devices (6 rows), rentals (20 rows)
GET /api/health -> HTTP 200 | {"ok":true,"today":"2026-12-21"}
GET /api/devices -> HTTP 200 | 6 thiết bị (id 1..6)

# JUnit 5 + MockMvc (chạy lại ngày 2026-12-18 bằng `.\gradlew.bat test --rerun-tasks --console=plain`, BUILD SUCCESSFUL in 18s, exit code 0):
# Phạm vi: pure Mockito + standalone MockMvc (KHÔNG tải Spring context, KHÔNG kết nối/chạm MySQL thật; XML timestamp 2026-12-18T02:14:08Z–02:14:11Z).
- RentalServiceTest: 100/100 PASS (0 fail/error/skip) | RentalControllerTest: 18/18 PASS | GlobalExceptionHandlerTest: 2/2 PASS

# API thật trên MySQL (bằng chứng phiên trước; chưa tái chạy live trong phiên rà soát docs-only ngày 2026-12-18):
[PASS] GET /api/rentals?date=2026-12-22 -> HTTP 200 | IDs: 1,3,6,7 (gồm đơn #3, #6 kết thúc 2026-12-22)
[PASS] GET /api/rentals?date=2026-12-21 -> HTTP 200 | IDs: 1,3,6,7 (gồm đơn #1 bắt đầu 2026-12-21)
[PASS] GET /api/rentals?date=2026-13-01 -> HTTP 400 | {"error":"date is not a valid calendar date"}
[PASS] GET /api/rentals?date=2026-02-29 -> HTTP 400 | {"error":"date is not a valid calendar date"}
[PASS] GET /api/rentals?date=2026-12-5  -> HTTP 400 | {"error":"date must be a valid YYYY-MM-DD date"}
[PASS] GET /api/rentals?date=abc        -> HTTP 400 | {"error":"date must be a valid YYYY-MM-DD date"}
[PASS] GET /api/rentals?status=BAD      -> HTTP 400 | {"error":"Invalid status filter"}
[PASS] GET /api/rentals?category=CAMERA -> HTTP 200 (10 đơn)
[PASS] GET /api/rentals?category=LENS   -> HTTP 200 (10 đơn)
[PASS] GET /api/rentals?category=DRONE  -> HTTP 400 | {"error":"Invalid category filter"}
[PASS] GET /api/rentals?category=camera -> HTTP 400 | {"error":"Invalid category filter"}
[PASS] GET /api/rentals?category=LENS&status=PICKED_UP&date=2026-12-22 -> HTTP 200 | IDs: 6,7
[PASS] POST /api/rentals/abc/pickup -> HTTP 400 | {"error":"Invalid parameter: id"}
[PASS] POST /api/rentals/999/pickup -> HTTP 404 | {"error":"Rental not found"}
[PASS] POST /api/rentals/2/pickup   -> HTTP 409 | {"error":"Pick-up is only allowed during the rental period"}
[PASS] POST /api/rentals/3/pickup   -> HTTP 409 | {"error":"Only RESERVED rentals can be picked up"}
[PASS] POST /api/rentals/12/pickup  -> HTTP 409 | {"error":"Only RESERVED rentals can be picked up"}
[PASS] POST /api/rentals/13/pickup  -> HTTP 409 | {"error":"Only RESERVED rentals can be picked up"}
[PASS] POST /api/rentals/{id}/pickup (đơn động #27, 2026-12-21..22) -> HTTP 200 (PICKED_UP)

# Kiểm thử trình duyệt thật 10 bước (Chrome 159.0.8154.59 trên port 9222 qua CDP — mục 4.1; bằng chứng ghi nhận từ phiên trước, chưa tái chạy live ngày 2026-12-18, chưa lưu file screenshot/script CDP trong repo):
[PASS] Step 1: Tải trang http://localhost:5173/ -> "Ngày hệ thống: 2026-12-21", 6 thiết bị (mặc định Canon EOS R6), 27 dòng từ MySQL.
[PASS] Step 2: Lọc đồng thời PICKED_UP + LENS + 2026-12-22 -> giữ đủ 3 bộ lọc, hiện đúng đơn #6; nhấn "Xoá bộ lọc" -> đủ 27 dòng.
[PASS] Step 4: Nhận máy #2 (ngoài kỳ 2026-12-24..26) -> banner lỗi "Pick-up is only allowed during the rental period" (HTTP 409), giữ nguyên "Đã đặt"; nhận máy #1 (2026-12-21..23) -> HTTP 200, chuyển "Đang thuê".
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Gia hạn và lịch sử)

Ghi các ca: thêm 1–3 ngày, thêm từ 4 ngày, trùng đơn khác của cùng thiết bị, gia hạn lần 3, ngày mới sai, đơn quá hạn, xem lịch sử.

```shell
# Kiểm tra DDL bảng rental_extensions trên MySQL thật:
DESCRIBE rental_extensions;
SHOW CREATE TABLE rental_extensions\G
SELECT * FROM rental_extensions ORDER BY id;
# Kịch bản API thật & kiểm thử đồng thời (2 thread song song qua barrier trên localhost:8080/api)
```

```text
# DDL thực tế do Hibernate ddl-auto=update tạo (sau khi sửa explicit JPQL trong RentalExtensionRepository, commit a9c6e76):
CREATE TABLE `rental_extensions` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `added_days` int NOT NULL,
  `extended_date` date NOT NULL,
  `fee` int NOT NULL,
  `new_end_date` date NOT NULL,
  `old_end_date` date NOT NULL,
  `rental_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_rental_extensions_rental_id` (`rental_id`),
  CONSTRAINT `fk_rental_extensions_rental` FOREIGN KEY (`rental_id`) REFERENCES `rentals` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci

# API thật trên MySQL (bằng chứng phiên trước; chưa tái chạy live trong phiên rà soát docs-only ngày 2026-12-18):
[PASS] GET /api/rentals/abc -> HTTP 400 | {"error":"Invalid parameter: id"}
[PASS] GET /api/rentals/999 -> HTTP 404 | {"error":"Rental not found"}
[PASS] POST /api/rentals/999/extend (body rỗng) -> HTTP 404 | {"error":"Rental not found"}
[PASS] POST /api/rentals/9/extend -> HTTP 409 | {"error":"Maximum extension limit (2) reached"}
[PASS] POST /api/rentals/10/extend -> HTTP 409 | {"error":"Rental is overdue; return it instead of extending"}
[PASS] POST /api/rentals/12/extend -> HTTP 409 | {"error":"Only RESERVED or PICKED_UP rentals can be extended"}
[PASS] POST /api/rentals/13/extend -> HTTP 409 | {"error":"Only RESERVED or PICKED_UP rentals can be extended"}
[PASS] POST /api/rentals/4/extend {"newEndDate":"2026-12-28"} (trùng biên #5) -> HTTP 409 | {"error":"Device is booked by another rental in the extra days"}
[PASS] POST /api/rentals/7/extend {"newEndDate":"2026-12-24"} (trùng #8) -> HTTP 409 | {"error":"Device is booked by another rental in the extra days"}
[PASS] POST /api/rentals/1/extend (same endDate / +8d / 2026-13-01 / 2026-02-29 / {bad / {}) -> đều HTTP 400
[PASS] Gia hạn #6 (+3d qua CANCELLED #12 lên 2026-12-25) -> HTTP 200 | extensionCount=1, extensionFee=360000; GET /rentals/6 trả history[0].rentalId=6, fee=360000
[PASS] POST /api/rentals/6/extend {"newEndDate":"2026-12-26"} (trùng biên #20) -> HTTP 409
[PASS] Đơn động #22 (device 1, 300k/ngày, 2027-01-01..02):
  - Lần 1 +5 ngày (-> 2027-01-07): HTTP 200 | fee=1380000 (3x300000 + 2x240000)
  - Lần 2 +1 ngày (-> 2027-01-08): HTTP 200 | fee=300000, extensionCount=2, extensionFee=1680000, history.length=2
  - Lần 3 (-> 2027-01-09): HTTP 409 | {"error":"Maximum extension limit (2) reached"}

# Dữ liệu MySQL rental_extensions thực tế sau kiểm thử (7 dòng khớp 100%):
1 | added_days=3 | extended_date=2026-12-21 | fee=360000  | 2026-12-22 -> 2026-12-25 | rental_id=6
2 | added_days=5 | extended_date=2026-12-21 | fee=1380000 | 2027-01-02 -> 2027-01-07 | rental_id=22
3 | added_days=1 | extended_date=2026-12-21 | fee=300000  | 2027-01-07 -> 2027-01-08 | rental_id=22
4 | added_days=1 | extended_date=2026-12-21 | fee=250000  | 2027-02-02 -> 2027-02-03 | rental_id=23
5 | added_days=1 | extended_date=2026-12-21 | fee=250000  | 2027-02-03 -> 2027-02-04 | rental_id=23
6 | added_days=1 | extended_date=2026-12-21 | fee=250000  | 2027-03-02 -> 2027-03-03 | rental_id=26
7 | added_days=2 | extended_date=2026-12-21 | fee=500000  | 2027-03-03 -> 2027-03-05 | rental_id=26

# Kiểm thử concurrency 2 kết nối song song trên MySQL 8.0.45 InnoDB:
- C1 (2 extend đồng thời cùng 2027-02-04 trên id=23 khi extCount=1): [200, 400 "newEndDate must be after the current endDate"], extCount=2, history=2 (không stale read, không vượt 2 lần).
- C1b (2 extend đồng thời 2027-03-04 vs 2027-03-05 trên id=26 khi extCount=1): 2027-03-05 thắng HTTP 200, 2027-03-04 đọc fresh row và bị từ chối HTTP 400, extCount=2, history=2.
- C2 (extend 2027-02-12 vs create 2027-02-12..13 trên device 4): create=201 (id=25), extend=409 ("Device is booked by another rental in the extra days") — không bị REPEATABLE READ snapshot skew.
- C3 (extend vs return trên đơn PICKED_UP id=27): return=200, extend=409, DB: status=RETURNED, end_date=2026-12-22, extCount=0, history=0.

# Kiểm thử trình duyệt thật 10 bước (Chrome 159.0.8154.59 trên port 9222 qua CDP — mục 4.2 & reload; bằng chứng ghi nhận từ phiên trước, chưa tái chạy live ngày 2026-12-18, chưa lưu file screenshot/script CDP trong repo):
[PASS] Step 3: Mở "Lịch sử" đơn #6 -> panel "Lịch sử gia hạn đơn #6" hiển thị dòng id=1 (2026-12-22 -> 2026-12-25, 3 ngày, 360.000 VND, 2026-12-21).
[PASS] Step 5: Gia hạn #1 thêm 4 ngày lên 2026-12-27 -> banner "Đã gia hạn đơn #1 đến 2026-12-27 · Phí lần này: 1.140.000 VND", cập nhật tiền thuê 2.040.000 VND, "Gia hạn: 1 lần", thêm dòng id=8 vào bảng lịch sử.
[PASS] Step 6: Full reload (Page.reload ignoreCache=true) -> #1 vẫn hiển thị 2026-12-27, "Đang thuê", "Gia hạn: 1 lần"; mở "Lịch sử" vẫn thấy dòng id=8 (2026-12-23 -> 2026-12-27, 4 ngày, 1.140.000 VND, 2026-12-21) từ MySQL.
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Trả máy và báo cáo)

Ghi các ca: trả trễ 1–2 ngày, trả trễ từ 3 ngày, phí trễ chạm trần cọc, có phí hư hỏng, phí hư hỏng sai, trả đơn chưa nhận máy, trả sớm (theo quyết định của bạn), báo cáo một khoảng ngày, báo cáo sai tham số.

```shell
# Kịch bản API thật trên MySQL 8.0.45 & đối chiếu SQL độc lập:
SELECT COUNT(*) AS returned_count,
       SUM(CASE WHEN returned_date > end_date THEN 1 ELSE 0 END) AS late_count,
       ROUND(SUM(CASE WHEN returned_date > end_date THEN 1 ELSE 0 END) * 100.0 / COUNT(*), 0) AS late_rate_pct,
       SUM(rental_fee + extension_fee + late_fee + damage_fee) AS revenue
FROM rentals
WHERE status = 'RETURNED' AND returned_date BETWEEN '2026-12-01' AND '2026-12-21';
```

```text
# Báo cáo trước khi trả thêm (dữ liệu gốc init.sql #13..#17; bằng chứng phiên trước, chưa tái chạy live ngày 2026-12-18):
[PASS] GET /api/rentals/report?from=2026-12-01&to=2026-12-21 -> HTTP 200 | {"from":"2026-12-01","to":"2026-12-21","returnedCount":5,"lateCount":3,"lateRate":60,"revenue":4280000}
[PASS] GET /api/rentals/report?from=2026-12-05&to=2026-12-05 -> HTTP 200 | {"from":"2026-12-05","to":"2026-12-05","returnedCount":0,"lateCount":0,"lateRate":0,"revenue":0}
[PASS] GET /api/rentals/report?from=2026-12-10&to=2026-12-10 -> HTTP 200 | {"from":"2026-12-10","to":"2026-12-10","returnedCount":1,"lateCount":0,"lateRate":0,"revenue":900000}
[PASS] report thiếu from/to, ngày sai (2026-13-01), from > to (2026-12-22 > 2026-12-21) -> đều HTTP 400

# Trả máy lỗi & validate damageFee:
[PASS] POST /api/rentals/999/return -> HTTP 404 | {"error":"Rental not found"}
[PASS] POST /api/rentals/1/return (RESERVED), /12/return (CANCELLED), /13/return (RETURNED) -> đều HTTP 409
[PASS] POST /api/rentals/3/return damageFee = -100, 100.5, 100.0, "100", "abc", true, 999999999999, {bad -> đều HTTP 400

# Trả máy thành công & quyết toán thật trên MySQL:
[PASS] #10 (trễ 2 ngày @300k + hư 100k, cọc 1M): HTTP 200 | lateFee=300000, damageFee=100000, refundAmount=600000, extraCharge=0, returnedDate=2026-12-21
[PASS] Sau RETURNED #10 gọi pickup / extend / return -> đều HTTP 409
[PASS] #11 (trễ 5 ngày @350k chạm trần cọc 1.2M + hư 250k): HTTP 200 | lateFee=1200000, damageFee=250000, refundAmount=0, extraCharge=250000, returnedDate=2026-12-21
[PASS] #7 (trả sớm 2 ngày, 2026-12-18..23 trả 2026-12-21, Spec Mục 7): HTTP 200 | rentalFee=600000 (giữ nguyên), endDate=2026-12-23, lateFee=0, damageFee=0, refundAmount=400000, extraCharge=0, returnedDate=2026-12-21
[PASS] Đặt đơn mới #21 trên device 6 ngày 2026-12-22..23 sau khi #7 trả sớm -> HTTP 201 (thiết bị được giải phóng ngay)
[PASS] Đặt đơn trùng #21 trên device 6 ngày 2026-12-23..24 -> HTTP 409; > 14 ngày / ngày quá khứ / end < start -> đều HTTP 400

# Báo cáo sau #10, #11, #7 (và sau concurrency C3 id=27):
[PASS] Sau #10, #11, #7: GET /api/rentals/report?from=2026-12-01&to=2026-12-21 -> HTTP 200 | {"from":"2026-12-01","to":"2026-12-21","returnedCount":8,"lateCount":5,"lateRate":63,"revenue":9680000} (62.5% làm tròn HALF_UP -> 63%)
[PASS] Sau C3 (#27 trả sớm 700k), đối chiếu SQL độc lập: returned_count=9, late_count=5, late_rate_pct=56, revenue=10380000

# Kiểm thử trình duyệt thật 10 bước & Console (Chrome 159.0.8154.59 trên port 9222 qua CDP — mục 4.3 & hồi quy; bằng chứng ghi nhận từ phiên trước, chưa tái chạy live ngày 2026-12-18, chưa lưu file screenshot/script CDP trong repo):
[PASS] Step 7: Trả sớm #3 (2026-12-19..22, damageFee=50000) -> banner "Đã trả máy đơn #3 · Hoàn cọc: 750.000 VND · Thu thêm: 0 VND", quyết toán: Ngày trả 2026-12-21, Tiền thuê 1.000.000 VND, Phí gia hạn 0 VND, Phí trễ 0 VND, Phí hư hỏng 50.000 VND, Hoàn cọc 750.000 VND, Thu thêm 0 VND; dòng #3 chuyển "Đã trả" và chỉ còn nút "Lịch sử".
[PASS] Step 8: Báo cáo 2026-12-01..2026-12-21 -> 10 đơn đã trả / 5 trễ / 50% / 11.430.000 VND. Báo cáo sai 2026-12-22..2026-12-21 -> lỗi HTTP 400 "from date cannot be after to date", xoá thống kê cũ.
[PASS] Step 9: Tạo đơn "UI Regression Guest" (Canon EOS R6, 2026-12-28..29) -> "Đã tạo đơn #28" (28 dòng); tạo trùng "UI Overlap Check" (2026-12-29..30) -> HTTP 409 "Device is already rented in this period" (giữ 28 dòng).
[PASS] Step 10: Console & Network Audit (bằng chứng ghi nhận ở phiên trước, 42 API calls; chưa tái chạy live trong phiên docs-only ngày 2026-12-18 và không lưu file screenshot/CDP script/raw log trong repo):
  - Runtime.consoleAPICalled errors/warnings: 0 (chỉ Vite debug + React DevTools info)
  - Runtime.exceptionThrown: 0
  - API >= 400: đúng 3 ca test âm có chủ đích (409 /api/rentals/2/pickup, 400 /api/rentals/report?from=2026-12-22&to=2026-12-21, 409 /api/rentals); 0 lỗi HTTP bất ngờ.
  - Ghi chú nhẹ: 3 log 404 network cho /favicon.ico do starter-kit không có file favicon (lỗi tài nguyên 404 mức trình duyệt nằm ở CDP Log.entryAdded nên có thể hiện đỏ trong tab Console, không nằm trong Runtime.consoleAPICalled).
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `RentalService.java` (dòng 294 trong `sample-agent.diff`): `if (rental.getExtensionCount() > MAX_EXTENSION_COUNT)` (với `MAX_EXTENSION_COUNT = 2`). | Cho phép gia hạn thêm **lần thứ 3** khi `extensionCount == 2` vì `2 > 2` trả `false`; chỉ chặn từ lần thứ 4, vi phạm mục 4.2 ("mỗi đơn gia hạn tối đa 2 lần. Gia hạn thêm → 409"). **Ví dụ (`init.sql`):** đơn `#9` (Fujifilm X-T5, `2026-12-26..2026-12-29`, `extension_count = 2`, `extension_fee = 500.000`) khi gia hạn thêm 1 ngày lên `2026-12-30` sẽ trả `200`, tăng `extension_count = 3`, `extension_fee = 750.000` thay vì `409 Conflict`. | Đổi điều kiện sang `>=`: `if (rental.getExtensionCount() >= MAX_EXTENSION_COUNT)` để chặn ngay khi đơn đã đủ 2 lần gia hạn. |
| 2 | `RentalService.java` (dòng 299 trong `sample-agent.diff`): `.anyMatch(other -> other.getStartDate().isBefore(newEndDate) && other.getEndDate().isAfter(oldEndDate))`. | Bỏ sót trùng lịch ở **ngày biên** khi đơn khác bắt đầu đúng ngày kết thúc mới (`other.startDate == newEndDate`), vì `isBefore` trả `false` khi hai ngày bằng nhau; vi phạm mục 3 ("chung ít nhất 1 ngày") và mục 4.2. **Ví dụ (`init.sql`):** đơn `#4` (Canon RF 24-70mm, `2026-12-23..2026-12-25`, `RESERVED`) và đơn `#5` (cùng thiết bị `4`, `2026-12-28..2026-12-30`, `RESERVED`); gia hạn đơn `#4` lên `2026-12-28` trùng ngày `2026-12-28` nhưng mã lỗi vẫn cho phép `200`, gây đặt chồng thiết bị `4`. (Tương tự đơn `#7` lên `2026-12-24` đụng `#8`, đơn `#6` lên `2026-12-26` đụng `#20`.) | Tái sử dụng hàm sẵn có `periodsOverlap(oldEndDate.plusDays(1), newEndDate, other.getStartDate(), other.getEndDate())` (tương đương `!other.getStartDate().isAfter(newEndDate) && !other.getEndDate().isBefore(oldEndDate.plusDays(1))`). |
| 3 | `RentalService.java` (dòng 305–307 trong `sample-agent.diff`): `int fee = addedDays <= FULL_PRICE_ADDED_DAYS ? dailyRate * addedDays : (int) Math.round(dailyRate * 0.8 * addedDays);`. | Khi gia hạn từ 4 ngày trở lên, áp dụng giảm giá **80% cho toàn bộ số ngày thêm** thay vì chỉ giảm từ ngày thứ 4 trở đi; vi phạm công thức bậc thang mục 4.2 (ngày 1–3 tính 100%, từ ngày 4 tính 80%). **Ví dụ (`init.sql`):** đơn `#1` (Canon EOS R6, giá ngày `300.000`, `2026-12-21..2026-12-23`, không có đơn sau) gia hạn 5 ngày lên `2026-12-28` sẽ bị tính `300.000 × 0.8 × 5 = 1.200.000 VND`, thiếu **180.000 VND** so với đúng quy tắc PDF `3 × 300.000 + 2 × 240.000 = 1.380.000 VND`. | Tính tách hai bậc bằng số học nguyên `HALF_UP`: `fullDays = Math.min(addedDays, 3)`, `discountDays = Math.max(0, addedDays - 3)`, `discountAmount = (discountDays * (long) dailyRate * 80L + 50L) / 100L`, `fee = Math.toIntExact(fullDays * (long) dailyRate + discountAmount)`. |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
# Snapshot Git đã commit tại thời điểm 2026-12-18 (trước lượt rà soát/chỉnh sửa 4 file tài liệu cuối chưa commit):
# Branch: feat/lenshub-rental | Upstream: origin/feat/lenshub-rental
# HEAD:   1c6e06ae984a4878362dec57302a3547a5820efd (khớp origin/feat/lenshub-rental & remote HEAD)
# Remote: origin https://github.com/Thiencc03-07-2006/HN-KS24-CNTT2_AIDD_Hackathon01_De02.git (HTTP 200 công khai)
# master: 21fb477 (local only; giữ nguyên baseline, chưa push lên origin)

# git status (tại snapshot commit 1c6e06a, trước khi sửa tài liệu cuối):
On branch feat/lenshub-rental
Your branch is up to date with 'origin/feat/lenshub-rental'.

nothing to commit, working tree clean

# Ghi chú phân biệt mốc thời gian Git (2026-12-18):
# - Snapshot đã commit tại 1c6e06a: branch feat/lenshub-rental đồng bộ origin/feat/lenshub-rental, working tree clean (19 file đã commit).
# - Trước khi commit đợt tài liệu cuối: 4 file được hiệu chỉnh để đồng bộ mô tả/bằng chứng gồm AGENTS.md, docs/specs/lenshub-rental.md, docs/plans/lenshub-rental-plan.md, submission.md.
# - Sau khi commit và push đợt tài liệu cuối: xem commit HEAD mới nhất qua `git log -1 --oneline` và `git status` (không ghi trước commit hash mới trong tài liệu này).

# git log --oneline (10 commit từ 1c6e06a về baseline 21fb477):
1c6e06a (HEAD -> feat/lenshub-rental, origin/feat/lenshub-rental) docs(submission): record real Chrome 10-step UI and console verification
a22481f docs(submission): update verified MySQL, DDL, API, concurrency, and review evidence
a9c6e76 fix(backend): use explicit JPQL query in RentalExtensionRepository
2540911 docs(submission): record sample-agent review and verified test/build evidence
bab2bc2 fix: prevent extendRental stale cache/snapshot, guard UI races, expand tests
a86aa67 feat(frontend): integrate filters, pickup, extend history, return, and report UI
dd0df63 feat(backend): add extension history table, extend API, return settlement, and report API
6abf6d2 feat(backend): fix date filter, add category filter, and pickup API
b05e508 docs: add AGENTS.md, spec, and implementation plan
21fb477 (master) chore: initial unmodified starter-kit

# git diff --stat 21fb477 1c6e06a (đã commit, trước lượt chỉnh sửa tài liệu cuối):
 AGENTS.md                                          | 120 +++
 docs/plans/lenshub-rental-plan.md                  | 249 ++++++
 docs/specs/lenshub-rental.md                       | 415 ++++++++++
 .../com/lenshub/controller/RentalController.java   |  38 +-
 .../java/com/lenshub/dto/ExtendRentalRequest.java  |   8 +
 .../java/com/lenshub/dto/ReturnReportResponse.java |  32 +
 .../lenshub/exception/GlobalExceptionHandler.java  |  14 +
 .../java/com/lenshub/model/RentalExtension.java    |  75 ++
 .../com/lenshub/repository/DeviceRepository.java   |   9 +
 .../repository/RentalExtensionRepository.java      |  12 +
 .../com/lenshub/repository/RentalRepository.java   |  22 +
 .../java/com/lenshub/service/RentalService.java    | 238 +++++-
 .../lenshub/controller/RentalControllerTest.java   | 302 +++++++
 .../exception/GlobalExceptionHandlerTest.java      |  52 ++
 .../com/lenshub/service/RentalServiceTest.java     | 864 +++++++++++++++++++++
 lenshub-rental/frontend/src/App.jsx                | 617 +++++++++++++--
 lenshub-rental/frontend/src/api/rentalsApi.js      |  52 +-
 lenshub-rental/frontend/src/styles.css             | 100 ++-
 submission.md                                      | 212 ++++-
 19 files changed, 3363 insertions(+), 68 deletions(-)

# git diff 21fb477 1c6e06a -- sample-agent.diff lenshub-rental/database/init.sql:
(rỗng — 2 file bảo vệ không thay đổi)

# npm run build (trong lenshub-rental/frontend/, chạy lại ngày 2026-12-18):
vite v5.4.21 building for production...
✓ 32 modules transformed.
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-DHKqHnfd.css    2.71 kB │ gzip:  0.98 kB
dist/assets/index-DhS7PknT.js   156.53 kB │ gzip: 49.90 kB
✓ built in 511ms
(exit code 0)

# Independent Code Review (21fb477..a9c6e76):
- Round 1 (21fb477..a86aa67): 1 Critical + 4 Important (đã sửa ở bab2bc2) + 5 Minor (ghi nhận hoãn).
- Round 2 (a86aa67..a9c6e76): 0 Critical, 0 Important, 5 Minor — Ready to merge: Yes.

# Nhận xét phạm vi thay đổi:
Toàn bộ 19 tệp đã commit trong 21fb477..1c6e06a nằm đúng trong phạm vi tài liệu (AGENTS.md, docs/), Backend (src/main, src/test), Frontend (src/) và submission.md. Các file bảo vệ `sample-agent.diff` và `lenshub-rental/database/init.sql` không đổi so với `21fb477`; các file cấu hình công khai chứa `LENSHUB_TODAY` (`.env.example`, `application.properties`) cũng giữ nguyên so với `21fb477`. Tệp `.env` được `.gitignore` bỏ qua, không được track và không đọc/tiết lộ nội dung trong quá trình rà soát; không commit `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/` hay thư mục `.agents/`. Đợt hoàn thiện tài liệu cuối (2026-12-18) chỉ chỉnh sửa trong nhóm 4 file tài liệu đã rà soát (`AGENTS.md`, `docs/specs/lenshub-rental.md`, `docs/plans/lenshub-rental-plan.md`, `submission.md`).

# Ghi chú kết nối Browser UI & giới hạn nhỏ còn tồn tại:
- Subagent browser mặc định (mcp_chrome_devtools_list_pages) chỉ tìm DevToolsActivePort ở profile mặc định AppData\Local\Google\Chrome\User Data nên không kết nối port 9222. Do đó phiên trước đã kết nối trực tiếp bằng Node.js WebSocket qua chuẩn Chrome DevTools Protocol (CDP) tới chính cửa sổ Chrome thật của người dùng tại http://localhost:9222 (Chrome/159.0.8154.59, tab http://localhost:5173/) để chạy đủ 10 bước UI và kiểm tra Console/Network thật.
- 3 log 404 network duy nhất là /favicon.ico (starter-kit không có file favicon); 0 lỗi JS/React runtime ghi nhận trong Runtime.consoleAPICalled.
```

---

## 7. Đối chiếu yêu cầu đề thi & phạm vi xác minh (snapshot `2026-12-18`)

| Nhóm yêu cầu PDF | PASS | PARTIAL | NOT VERIFIED | FAIL | Ghi chú trung thực |
|---|---:|---:|---:|---:|---|
| Chức năng 4.1, 4.2, 4.3 & trả sớm | 11 | 0 | 0 | 0 | Xác minh qua source code + `120/120` unit/MockMvc test chạy lại ngày `2026-12-18` (mock repo, không phải DB thật). |
| Backend/API, error format, không hardcode | 6 | 0 | 0 | 0 | Xác minh trực tiếp trong `src/main` + `git grep` + test. |
| Database (tĩnh, schema, khóa) | 3 | 0 | 1 | 0 | `init.sql` nguyên vẹn, entity & locking PASS. **NOT VERIFIED:** truy vấn sống `SHOW TABLES`/`DESCRIBE`/`SELECT` trong phiên ngày `2026-12-18` (port `3306` nghe, không có `mysql` trên PATH, không đọc `.env`). |
| Frontend/UI & Build | 5 | 1 | 0 | 0 | `App.jsx`/`rentalsApi.js` đủ luồng 4.1–4.3; `npm run build` PASS. **PARTIAL:** chưa tái kiểm tra Console live trong phiên này và ghi nhận 3 log 404 `/favicon.ico` (starter-kit). |
| Kiểm thử (unit vs integration MySQL/UI) | 1 | 0 | 4 | 0 | **PASS:** `120/120` unit/MockMvc chạy mới. **NOT VERIFIED** *(trong phiên docs-only ngày `2026-12-18`)*: `bootRun` trên `init.sql` gốc, API/concurrency live MySQL, 10 bước Chrome UI (chưa lưu screenshot/CDP script trong repo) và hồi quy live trên stack đang chạy — các mục này hiện dựa trên bằng chứng phiên trước ghi tại §2–§4. |
| Quy trình AI-driven & `sample-agent.diff` | 4 | 0 | 0 | 0 | `b05e508` (AGENTS/spec/plan) commit trước code `6abf6d2`; `sample-agent.diff` nguyên vẹn và đủ 3 lỗi ở §5. |
| Tài liệu (`submission.md`, `AGENTS.md`, spec, plan) | 2 | 2 | 0 | 0 | Thông tin cá nhân & số liệu bằng chứng nhất quán toán học. **PARTIAL** *(trạng thái tại thời điểm rà soát trước commit tài liệu cuối)*: đã sửa đồng bộ `AGENTS.md` (bỏ `ReturnRentalRequest`), checkbox Spec §13, bảng trạng thái Plan và `submission.md` §6–§7; trạng thái sau commit/push xem qua `git log -1` và `git status` (không ghi trước commit hash mới). |
| Git & nộp bài | 3 | 1 | 1 | 0 | Commit đầu `21fb477` + 9 commit tiến độ tới `1c6e06a` (snapshot clean trước commit tài liệu cuối), không track `.env`/build/`node_modules`/`.agents/`, `.env` được ignore và không đọc nội dung, remote `origin/feat/lenshub-rental` (HTTP `200`). **PARTIAL:** tên repo có hậu tố `_De02` so với mẫu `[Tên Lớp]_AIDD_Hackathon01`. **NOT VERIFIED:** chưa có bằng chứng đã nộp link repo lên hệ thống thi. |

> **Tổng cộng:** **35 PASS · 4 PARTIAL · 6 NOT VERIFIED · 0 FAIL** *(phân loại giữ nguyên theo bằng chứng tại thời điểm rà soát ngày `2026-12-18`, không tuyên bố đã nộp bài lên hệ thống thi; phân biệt rõ kiểm thử chạy lại ngày `2026-12-18` gồm `120/120` unit/MockMvc và `npm run build` với các bằng chứng live MySQL/CDP ghi nhận ở phiên trước và các kiểm thử chưa tái xác minh live).*
