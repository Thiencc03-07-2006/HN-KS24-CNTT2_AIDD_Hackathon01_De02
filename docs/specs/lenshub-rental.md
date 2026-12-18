# Đặc tả nghiệp vụ — LensHub Rental

Tài liệu này đặc tả đầy đủ yêu cầu nghiệp vụ, API, cơ sở dữ liệu, giao diện React, xử lý lỗi, trường hợp biên và quyết định trả máy sớm cho bài thi **AI-Driven Software Development – Hackathon 01, Đề số 02 (LensHub Rental)**.

> Mọi quy tắc trong tài liệu phải hoạt động động trên bất kỳ bộ dữ liệu nào có cùng cấu trúc bảng với `lenshub-rental/database/init.sql`, tuyệt đối không viết cứng ID thiết bị, ID đơn, khách hàng, ngày tháng hoặc số tiền từ dữ liệu mẫu.

---

## 1. Problem (Vấn đề cần giải quyết)

Ứng dụng nội bộ `lenshub-rental` hiện mới hỗ trợ xem thiết bị, xem/lọc đơn thuê (theo `status` và `date`) và tạo đơn thuê mới, nhưng còn tồn tại lỗi và thiếu các luồng nghiệp vụ cốt lõi:

1. Lọc theo ngày `date` bỏ sót đơn kết thúc đúng ngày `D` (`endDate == D`) và trả HTTP `500` khi ngày nhập sai định dạng hoặc không tồn tại.
2. Chưa có bộ lọc theo loại thiết bị (`CAMERA` / `LENS`) kết hợp với `status` và `date`.
3. Chưa có chức năng **nhận máy** (`RESERVED` → `PICKED_UP`).
4. Chưa có chức năng **gia hạn đơn thuê** có tính phí bậc thang, kiểm tra giới hạn/trùng lịch và lưu **lịch sử gia hạn** bền vững trong MySQL.
5. Chưa có chức năng **trả máy**, tính phí trễ (có trần bằng tiền cọc), quyết toán tiền hoàn cọc / thu thêm, xử lý quy tắc **trả máy sớm** và **báo cáo trả máy** theo khoảng ngày.

---

## 2. Scope In (Phạm vi thực hiện)

- **Mục 4.1:**
  - Sửa lỗi lọc ngày `startDate <= D <= endDate`, trả HTTP `400` khi ngày sai.
  - Bổ sung lọc `category` (`CAMERA` / `LENS`) kết hợp đồng thời với `status` và `date`, trả HTTP `400` khi loại sai.
  - API + UI nhận máy (`RESERVED` → `PICKED_UP`, chỉ trong kỳ thuê `startDate <= TODAY <= endDate`).
- **Mục 4.2:**
  - Thiết kế và tạo bảng MySQL `rental_extensions` (tự động tạo qua Hibernate `ddl-auto=update`).
  - API + UI gia hạn đơn thuê (tối đa 7 ngày/lần, tối đa 2 lần/đơn, chặn quá hạn, chặn trùng lịch kể cả ngày biên, phí 100% ngày 1–3 và 80% ngày 4–7).
  - API `GET /api/rentals/{id}` và UI xem lịch sử gia hạn từng đơn (bền vững sau khi tải lại trang).
- **Mục 4.3:**
  - API + UI trả máy (`PICKED_UP` → `RETURNED`), nhận `damageFee` tùy chọn, tính `lateFee` (ngày 1–2: 50%/ngày, ngày ≥ 3: 100%/ngày, trần bằng tiền cọc), tính `refundAmount` và `extraCharge`, lưu `returnedDate = TODAY`.
  - Triển khai quyết định nghiệp vụ trả máy sớm (Mục 7).
  - API + UI báo cáo trả máy theo khoảng `from`..`to` (gồm hai đầu): tổng đơn đã trả, số đơn trả trễ, tỷ lệ trả trễ (%) và doanh thu.
- **Bảo toàn và kiểm thử:**
  - Giữ nguyên chức năng cũ (`GET /api/health`, `GET /api/devices`, `GET /api/rentals`, `POST /api/rentals`).
  - Kiểm thử đơn vị/tích hợp Backend, kiểm thử API thật trên MySQL và kiểm thử giao diện React trên trình duyệt.
  - Phản biện 3 lỗi trong `sample-agent.diff` và hoàn thiện `submission.md`.

---

## 3. Scope Out (Phạm vi không thực hiện)

- Không thêm/sửa/xoá thiết bị (CRUD `devices`).
- Không bổ sung chức năng huỷ đơn thuê (`CANCELLED`) hoặc sửa thông tin đơn (tên khách, thiết bị, `startDate`).
- Không xây dựng đăng nhập, phân quyền hay tài khoản người dùng.
- Không tích hợp cổng thanh toán hoặc xuất hóa đơn PDF/Excel.
- Không sửa `lenshub-rental/database/init.sql`, `sample-agent.diff` và giá trị `LENSHUB_TODAY` trong `lenshub-rental/.env`.
- Không tự tạo dữ liệu lịch sử gia hạn giả cho các đơn mẫu #9 và #15 có sẵn trong `init.sql` (các đơn này giữ nguyên `extension_count`/`extension_fee` trong bảng `rentals`; bảng `rental_extensions` lưu lịch sử các lần gia hạn thực hiện qua API).
- Không thay đổi cấu trúc response hiện có của `GET /api/health`, `GET /api/devices`, `GET /api/rentals`, `POST /api/rentals`.
- Không nâng cấp phiên bản Java, Spring Boot, React, Vite hoặc thêm thư viện ngoài khi không cần thiết.

---

## 4. Existing Behavior (Hành vi hiện có cần bảo toàn)

| Endpoint | Hành vi hiện có | Ghi chú bảo toàn |
|---|---|---|
| `GET /api/health` | Trả `200 { "ok": true, "today": "YYYY-MM-DD" }` đọc từ `LENSHUB_TODAY`. | Giữ nguyên. |
| `GET /api/devices` | Trả `200 { "devices": [...] }` sắp xếp `id ASC`. | Giữ nguyên. |
| `GET /api/rentals` | Trả `200 { "rentals": [...] }` sắp xếp `id ASC`, hỗ trợ lọc `status`, `date`. | Mở rộng thêm `category` và sửa lỗi lọc `date`. |
| `POST /api/rentals` | Validate `customerName`, `deviceId`, `startDate >= TODAY`, `endDate >= startDate`, số ngày ≤ 14, không trùng lịch với đơn `RESERVED`/`PICKED_UP`; tính `rentalFee = (endDate - startDate + 1) * dailyRate`, lấy `deposit` của thiết bị; trả `201 { "rental": ... }`. | Giữ nguyên contract, bổ sung `@Transactional` + khóa `Device` chống race condition. |
| React UI | Bảng danh sách đơn, ô lọc `status` và `date`, biểu mẫu tạo đơn. | Bảo toàn các thao tác cũ; sửa mặc định `deviceId`/ngày khởi tạo để không phụ thuộc dữ liệu mẫu. |

---

## 5. Quy ước nền của hệ thống

1. **Ngày hệ thống (`TODAY`):** đọc từ cấu hình `lenshub.today` (`LENSHUB_TODAY` trong `.env`, mặc định `2026-12-21`). Không dùng `LocalDate.now()`, không hardcode ngày.
2. **Đếm ngày thuê:** tính cả `startDate` và `endDate` → `days = (endDate - startDate) + 1`. `rentalFee = days * dailyRate`.
3. **Trùng lịch:** hai khoảng `[startA, endA]` và `[startB, endB]` (đều gồm cả hai đầu) của cùng một thiết bị trùng nhau khi `!startA.isAfter(endB) && !startB.isAfter(endA)`. Chỉ đơn `RESERVED` hoặc `PICKED_UP` giữ thiết bị; `CANCELLED` và `RETURNED` không giữ thiết bị.
4. **Đơn vị tiền:** số nguyên VND, làm tròn `HALF_UP` đến đồng bằng số học nguyên (tránh sai số `double`). Dùng `long` ở các phép tính trung gian và `Math.toIntExact(...)` khi ghi vào cột `INT`.
5. **Định dạng lỗi:** JSON `{ "error": "<message>" }` với HTTP `400` (dữ liệu sai), `404` (không tìm thấy), `409` (vi phạm trạng thái hoặc quy tắc nghiệp vụ).

---

## 6. Functional Requirements & API Behavior

### 6.1. Mục 4.1 — Lọc đơn thuê & Nhận máy

#### A. `GET /api/rentals?status=...&category=...&date=...`
- Tất cả tham số đều tùy chọn; tham số vắng hoặc chuỗi rỗng `""` được coi là không lọc.
- `status`: nếu có giá trị khác rỗng, phải khớp chính xác `RESERVED`, `PICKED_UP`, `RETURNED` hoặc `CANCELLED`. Sai (kể cả khoảng trắng, chữ thường, giá trị lạ) → HTTP `400 { "error": "Invalid status filter" }`.
- `category`: nếu có giá trị khác rỗng, phải khớp chính xác `CAMERA` hoặc `LENS`. Sai → HTTP `400 { "error": "Invalid category filter" }`.
- `date`: nếu có giá trị khác rỗng, phải đúng định dạng `YYYY-MM-DD` và là ngày lịch có thật (qua `parseStrictDate`). Sai → HTTP `400`.
- Điều kiện lọc ngày `D`: `startDate <= D AND endDate >= D` (bao gồm cả ngày bắt đầu và ngày kết thúc).
- Các bộ lọc kết hợp đồng thời bằng phép `AND`.
- Kết quả sắp xếp tăng dần theo `id`, trả HTTP `200`:
  ```json
  { "rentals": [ { "id": 1, "device": { ... }, ... } ] }
  ```

#### B. `POST /api/rentals/{id}/pickup`
- Không cần request body.
- Thứ tự kiểm tra:
  1. `id` không phải số nguyên hợp lệ → HTTP `400`.
  2. Không tìm thấy đơn → HTTP `404 { "error": "Rental not found" }`.
  3. Trạng thái khác `RESERVED` (`PICKED_UP`, `RETURNED`, `CANCELLED`) → HTTP `409 { "error": "Only RESERVED rentals can be picked up" }`.
  4. `TODAY < startDate` hoặc `TODAY > endDate` → HTTP `409 { "error": "Pick-up is only allowed during the rental period" }`.
- Khi hợp lệ (trong `@Transactional` với khóa `PESSIMISTIC_WRITE` trên `Rental`):
  - Chuyển `status = PICKED_UP`.
  - Lưu vào DB và trả HTTP `200 { "rental": <Rental đã cập nhật> }`.

### 6.2. Mục 4.2 — Gia hạn đơn thuê & Lịch sử

#### A. `GET /api/rentals/{id}`
- Mục đích: lấy thông tin chi tiết đơn và danh sách lịch sử gia hạn từ MySQL (dùng khi tải lại trang hoặc mở xem lịch sử).
- `id` không phải số hợp lệ → HTTP `400`; không tìm thấy → HTTP `404`.
- Trả HTTP `200`:
  ```json
  {
    "rental": { ... },
    "history": [
      {
        "id": 1,
        "rentalId": 4,
        "oldEndDate": "2026-12-25",
        "newEndDate": "2026-12-27",
        "addedDays": 2,
        "fee": 300000,
        "extendedDate": "2026-12-21"
      }
    ]
  }
  ```
- Danh sách `history` sắp xếp tăng dần theo `id` (mảng rỗng `[]` nếu chưa có bản ghi gia hạn trong `rental_extensions`).

#### B. `POST /api/rentals/{id}/extend`
- Request body JSON:
  ```json
  { "newEndDate": "2026-12-27" }
  ```
- Thứ tự kiểm tra (trong `@Transactional`, khóa `Device` trước rồi khóa `Rental` bằng `PESSIMISTIC_WRITE`):
  1. `id` không phải số hợp lệ → HTTP `400`; JSON hỏng cú pháp → HTTP `400`.
  2. Không tìm thấy đơn → HTTP `404 { "error": "Rental not found" }`.
  3. Trạng thái phải là `RESERVED` hoặc `PICKED_UP`. Nếu `RETURNED` hoặc `CANCELLED` → HTTP `409 { "error": "Only RESERVED or PICKED_UP rentals can be extended" }`.
  4. `newEndDate` bắt buộc, đúng định dạng `YYYY-MM-DD`, là ngày lịch có thật → nếu thiếu/null/sai → HTTP `400`.
  5. `newEndDate` phải sau ngày kết thúc hiện tại (`newEndDate > oldEndDate`) → nếu `<= oldEndDate` → HTTP `400`.
  6. `addedDays = ChronoUnit.DAYS.between(oldEndDate, newEndDate)`. Nếu `addedDays > 7` → HTTP `400 { "error": "One extension adds at most 7 days" }`.
  7. Đơn quá hạn: nếu `oldEndDate < TODAY` → HTTP `409 { "error": "Rental is overdue; return it instead of extending" }`.
  8. Số lần gia hạn: nếu `extensionCount >= 2` → HTTP `409 { "error": "Maximum extension limit (2) reached" }`.
  9. Trùng lịch: kiểm tra các đơn **khác** (`other.id != rental.id`) có cùng `deviceId` và trạng thái thuộc `{ RESERVED, PICKED_UP }` có trùng với khoảng ngày được thêm `[oldEndDate + 1, newEndDate]` hay không bằng `periodsOverlap(oldEndDate.plusDays(1), newEndDate, other.startDate, other.endDate)`.
     - Nếu trùng (kể cả `other.startDate == newEndDate`) → HTTP `409 { "error": "Device is booked by another rental in the extra days" }`.
- **Công thức phí gia hạn (tính riêng cho từng lần gia hạn, theo `rental.device.dailyRate`):**
  - `fullDays = min(addedDays, 3)` (tính 100% giá ngày).
  - `discountDays = max(0, addedDays - 3)` (tính 80% giá ngày).
  - `discountAmount = (discountDays * dailyRate * 80L + 50L) / 100L` (làm tròn `HALF_UP` đến đồng VND bằng số học nguyên).
  - `fee = Math.toIntExact(fullDays * (long) dailyRate + discountAmount)`.
  - Ví dụ PDF: `addedDays = 5`, `dailyRate = 300.000` → `3 × 300.000 + (2 × 300.000 × 80 + 50) / 100 = 900.000 + 480.000 = 1.380.000 VND`.
  - *(Nếu tổng vượt giới hạn `int` khi test dữ liệu bất thường → HTTP `400` thay vì overflow âm thầm.)*
- **Cập nhật nguyên tử trong cùng transaction:**
  - `rental.endDate = newEndDate`
  - `rental.extensionCount = oldExtensionCount + 1`
  - `rental.extensionFee = Math.toIntExact((long) oldExtensionFee + fee)` (nếu vượt `int` → HTTP `400`)
  - Thêm 1 bản ghi vào `rental_extensions`: `rentalId`, `oldEndDate`, `newEndDate`, `addedDays`, `fee`, `extendedDate = TODAY`.
- Response HTTP `200`:
  ```json
  {
    "rental": { ... },
    "fee": 300000,
    "history": [ ... ]
  }
  ```

### 6.3. Mục 4.3 — Trả máy, Quyết toán & Báo cáo

#### A. `POST /api/rentals/{id}/return`
- Request body JSON (tùy chọn):
  ```json
  { "damageFee": 80000 }
  ```
  - Chấp nhận body rỗng, `{}`, hoặc `{"damageFee": null}` → mặc định `damageFee = 0`.
  - Nếu body không phải JSON object (ví dụ `[]`, `"abc"`, số) → HTTP `400`.
  - Nếu trường `damageFee` có mặt và khác `null`: phải là số JSON nguyên (`isIntegralNumber()`), `>= 0`, nằm trong miền `int`. Từ chối bằng HTTP `400`: số âm (`-1000`), số thực (`1000.5` hoặc `1000.0`), chuỗi (`"1000"`, `"abc"`, `""`), boolean (`true`/`false`), mảng/object, số vượt `Integer.MAX_VALUE`.
- Thứ tự kiểm tra (trong `@Transactional` với khóa `PESSIMISTIC_WRITE` trên `Rental`):
  1. `id` không phải số hợp lệ → HTTP `400`; JSON hỏng cú pháp → HTTP `400`.
  2. Không tìm thấy đơn → HTTP `404 { "error": "Rental not found" }`.
  3. Trạng thái khác `PICKED_UP` (`RESERVED`, `RETURNED`, `CANCELLED`) → HTTP `409 { "error": "Only PICKED_UP rentals can be returned" }`.
  4. Validate `damageFee` theo quy tắc trên → sai trả HTTP `400`.
- **Công thức tính phí trễ:**
  - `lateDays = Math.max(0L, ChronoUnit.DAYS.between(rental.endDate, TODAY))`.
  - `halfRateDays = Math.min(lateDays, 2L)` (mỗi ngày 50% `dailyRate`).
  - `fullRateDays = Math.max(0L, lateDays - 2L)` (mỗi ngày 100% `dailyRate`).
  - `halfRateAmount = (halfRateDays * dailyRate * 50L + 50L) / 100L` (làm tròn `HALF_UP` bằng số học nguyên).
  - `rawLateFee = halfRateAmount + fullRateDays * (long) dailyRate`.
  - `lateFee = Math.toIntExact(Math.min(rawLateFee, (long) rental.deposit))` (giới hạn trần bằng tiền cọc của đơn `rental.deposit`).
- **Công thức quyết toán:**
  - `totalCharge = (long) lateFee + (long) damageFee`.
  - `refundAmount = Math.toIntExact(Math.max(0L, (long) rental.deposit - totalCharge))`.
  - `extraCharge = Math.toIntExact(Math.max(0L, totalCharge - (long) rental.deposit))`.
  - Bất biến kiểm chứng: `refundAmount == 0 || extraCharge == 0` và `deposit - totalCharge == refundAmount - extraCharge`.
- **Cập nhật DB:**
  - `rental.lateFee = lateFee`
  - `rental.damageFee = damageFee`
  - `rental.refundAmount = refundAmount`
  - `rental.extraCharge = extraCharge`
  - `rental.status = RETURNED`
  - `rental.returnedDate = TODAY`
  - Giữ nguyên `rental.rentalFee`, `rental.extensionFee`, `rental.startDate`, `rental.endDate` (theo quyết định trả sớm ở Mục 7).
- Response HTTP `200`: `{ "rental": <Rental đã cập nhật gồm status, lateFee, damageFee, refundAmount, extraCharge, returnedDate> }`.
- Sau khi `RETURNED`, mọi yêu cầu `pickup`, `extend`, `return` lên đơn đó đều trả HTTP `409`. Đồng thời đơn không còn giữ thiết bị.

#### B. `GET /api/rentals/report?from=YYYY-MM-DD&to=YYYY-MM-DD`
- Route tĩnh `/report` được ưu tiên trước `/{id}` trong Spring MVC (phải kiểm thử thực tế để xác nhận không bị map nhầm sang `Long id`).
- Cả `from` và `to` đều bắt buộc (khai báo `@RequestParam(required = false)` để kiểm tra đồng nhất qua `parseStrictDate`), không rỗng, đúng định dạng `YYYY-MM-DD` và là ngày lịch có thật → sai/thiếu trả HTTP `400`.
- `from` phải `<= to` → nếu `from.isAfter(to)` trả HTTP `400 { "error": "from date cannot be after to date" }`.
- Phạm vi tính toán: tất cả đơn có `status == RETURNED`, `returnedDate != null`, và `from <= returnedDate <= to` (gồm cả hai đầu `from` và `to`).
- Các chỉ số trả về:
  - `from`: chuỗi `YYYY-MM-DD`.
  - `to`: chuỗi `YYYY-MM-DD`.
  - `returnedCount`: tổng số đơn `RETURNED` trong khoảng.
  - `lateCount`: số đơn trong tập trên có `returnedDate.isAfter(endDate)` (trễ ít nhất 1 ngày).
  - `lateRate`: tỷ lệ trả trễ (%) làm tròn `HALF_UP` thành số nguyên; bằng `0` khi `returnedCount == 0`. Công thức nguyên: `returnedCount == 0 ? 0 : (int) ((lateCount * 200L + returnedCount) / (2L * returnedCount))`.
  - `revenue`: tổng `long` của `(long) rentalFee + extensionFee + lateFee + damageFee` trên các đơn đó (`0` nếu không có đơn). Không cộng `deposit`, `refundAmount` hay `extraCharge`.
- Response HTTP `200`:
  ```json
  {
    "from": "2026-12-01",
    "to": "2026-12-21",
    "returnedCount": 5,
    "lateCount": 3,
    "lateRate": 60,
    "revenue": 4280000
  }
  ```

---

## 7. Quyết định nghiệp vụ tự chọn — Trả máy sớm (Mục 4.3)

### Câu hỏi nghiệp vụ
> Nếu khách trả thiết bị trước ngày kết thúc hợp đồng (`TODAY < endDate`), có hoàn lại tiền thuê của những ngày chưa sử dụng không? Nếu có, tính như thế nào?

### Phân tích các phương án

| Phương án | Mô tả | Ảnh hưởng đến `rentalFee`, doanh thu & quyết toán | Ưu / Nhược điểm |
|---|---|---|---|
| **Phương án A (ĐÃ CHỌN)** | **Không hoàn tiền thuê** cho những ngày chưa sử dụng. | `rentalFee` và `extensionFee` giữ nguyên; `lateDays = 0`, `lateFee = 0`; `refundAmount = max(0, deposit - damageFee)`; `extraCharge = max(0, damageFee - deposit)`; doanh thu báo cáo ghi nhận đủ `rentalFee + extensionFee + damageFee`; `returnedDate = TODAY`; giải phóng thiết bị ngay. | Đơn giản, nhất quán với schema hiện có (không có cột hoàn tiền thuê `rental_refund`), phản ánh đúng chi phí cơ hội khi giữ lịch thiết bị, dễ kiểm chứng tự động và đối chiếu doanh thu thủ công. |
| Phương án B | Hoàn 100% giá ngày cho số ngày chưa sử dụng. | Phải trừ ngược vào `rentalFee` hoặc thêm cột hoàn riêng, gây nhập nhằng với `refundAmount` (vốn chỉ dùng cho hoàn tiền cọc `deposit - totalCharge`) và làm sai lệch ý nghĩa `rentalFee` đã chốt lúc đặt. | Phức tạp hơn, xung đột với cấu trúc `rentals` và công thức `refundAmount` trong đề; dễ phát sinh bất đồng khi chấm `revenue`. |
| Phương án C | Hoàn một phần (vd 50% số ngày chưa dùng). | Như Phương án B nhưng thêm hệ số tùy ý và phát sinh bài toán làm tròn, cộng với xử lý phức tạp nếu đơn đã từng gia hạn giảm giá 80%. | Quá phức tạp, không có căn cứ trong đề và khó giải thích/bảo trì. |

### Quyết định chính thức
**Chọn Phương án A: KHÔNG hoàn tiền thuê cho những ngày chưa sử dụng.**

- **Lý do lựa chọn:**
  1. Thiết bị chụp ảnh được khoá lịch trong suốt kỳ thuê đã đặt, cửa hàng chịu chi phí cơ hội do từ chối khách khác đặt cùng khoảng ngày.
  2. Khớp hoàn toàn với công thức quyết toán và schema `rentals` của đề (`refundAmount = max(0, deposit - (lateFee + damageFee))`, `revenue = rentalFee + extensionFee + lateFee + damageFee`) mà không cần đổi nghĩa các cột gốc.
  3. Quy tắc đơn giản, tất định, không sinh thêm tranh cãi về tỷ lệ hoàn hay hoàn phí gia hạn bậc thang 100%/80%.
- **Hành vi khi `TODAY < endDate`:**
  - `lateDays = 0`, `lateFee = 0`.
  - `rentalFee`, `extensionFee`, `startDate`, `endDate` giữ nguyên.
  - `damageFee` vẫn được tính bình thường (mặc định `0`).
  - `refundAmount = max(0, deposit - damageFee)`, `extraCharge = max(0, damageFee - deposit)`.
  - `status = RETURNED`, `returnedDate = TODAY`. Thiết bị ngay lập tức không còn bị chặn lịch cho các đơn khác.

### Ca kiểm thử quyết định trả sớm
- **Dữ liệu đầu vào (từ `init.sql` với `TODAY = 2026-12-21`):**
  - Đơn `#7`: thiết bị `6` (Sigma 35mm Art, giá ngày `100.000`, cọc `400.000`), kỳ thuê `2026-12-18` → `2026-12-23`, `rentalFee = 600.000`, `extensionFee = 0`, trạng thái `PICKED_UP`.
  - Thao tác: `POST /api/rentals/7/return` với body `{}` (`damageFee = 0`) — trả sớm **2 ngày**.
- **Kết quả mong đợi:**
  - HTTP `200`.
  - `status = "RETURNED"`, `returnedDate = "2026-12-21"`.
  - `startDate = "2026-12-18"`, `endDate = "2026-12-23"` (không bị ghi đè).
  - `rentalFee = 600000` (không hoàn 200.000 cho 2 ngày chưa dùng), `extensionFee = 0`.
  - `lateFee = 0`, `damageFee = 0`, `refundAmount = 400000`, `extraCharge = 0`.
  - Trong báo cáo `from=2026-12-21&to=2026-12-21`, đơn `#7` tính là đã trả đúng hạn (`lateCount = 0`), đóng góp `600.000 VND` vào `revenue`.
  - Nếu sau đó có đơn khác đặt thiết bị `6` ngày `2026-12-22` → `2026-12-23`, hệ thống **cho phép tạo đơn** vì đơn `#7` đã `RETURNED`.
- *(Biến thể có `damageFee = 50000`: `lateFee = 0`, `damageFee = 50000`, `refundAmount = 350000`, `extraCharge = 0`, `rentalFee` vẫn `600000`, đóng góp doanh thu `650000`.)*

---

## 8. Database Requirements

- **Không sửa `lenshub-rental/database/init.sql`.**
- Bảng `devices` và `rentals` giữ nguyên hoàn toàn cấu trúc gốc.
- **Bảng mới `rental_extensions`** (khai báo qua `@Entity RentalExtension`, tự động tạo bởi Hibernate `spring.jpa.hibernate.ddl-auto=update`):

| Cột | Kiểu MySQL | Ràng buộc | Ý nghĩa |
|---|---|---|---|
| `id` | `BIGINT` | `PRIMARY KEY AUTO_INCREMENT` | Khóa chính tự tăng. |
| `rental_id` | `BIGINT` | `NOT NULL`, `FOREIGN KEY REFERENCES rentals(id)` | Đơn thuê được gia hạn. |
| `old_end_date` | `DATE` | `NOT NULL` | Ngày kết thúc trước khi gia hạn. |
| `new_end_date` | `DATE` | `NOT NULL` | Ngày kết thúc sau khi gia hạn. |
| `added_days` | `INT` | `NOT NULL` | Số ngày thêm (`new_end_date - old_end_date`). |
| `fee` | `INT` | `NOT NULL` | Phí VND của lần gia hạn này. |
| `extended_date` | `DATE` | `NOT NULL` | Ngày thực hiện gia hạn (`TODAY`). |

- **Index:** `idx_rental_extensions_rental_id` trên cột `rental_id` để tăng tốc truy vấn lịch sử theo đơn.
- **Transaction & khóa:**
  - `createRental`: `@Transactional`, `PESSIMISTIC_WRITE` trên `Device`.
  - `extendRental`: `@Transactional`, đọc `deviceId` của đơn → `PESSIMISTIC_WRITE` trên `Device` → `PESSIMISTIC_WRITE` trên `Rental` → kiểm tra lại tất cả điều kiện nghiệp vụ và trùng lịch → cập nhật `rentals` và chèn `rental_extensions`.
  - `pickUpRental`: `@Transactional`, `PESSIMISTIC_WRITE` trên `Rental`.
  - `returnRental`: `@Transactional`, `PESSIMISTIC_WRITE` trên `Rental`.

---

## 9. Frontend Requirements

1. **Bộ lọc danh sách đơn (`filter-row`):**
   - Giữ ô chọn `status` và ô chọn `date`.
   - Thêm ô chọn `category` (`Tất cả loại`, `Máy ảnh (CAMERA)`, `Ống kính (LENS)`).
   - Khi thay đổi 1 bộ lọc, giữ nguyên giá trị 2 bộ lọc còn lại; có nút **Xoá bộ lọc** tiện thao tác.
2. **Form tạo đơn:**
   - Chọn mặc định `deviceId` từ thiết bị đầu tiên trả về bởi `GET /api/devices` (không hardcode `"1"`).
   - Ngày mặc định dựa theo `today` từ `GET /api/health` (không hardcode ngày cố định).
3. **Bảng danh sách đơn:**
   - Hiển thị thêm loại thiết bị (`CAMERA`/`LENS`), số lần gia hạn, phí trễ / phí hư hỏng / hoàn cọc / thu thêm / ngày trả (hoặc tóm tắt gọn khi `RETURNED`).
   - Cột **Thao tác** cho từng đơn:
     - `Nhận máy`: hiển thị khi `status === "RESERVED"`, gọi `POST /api/rentals/{id}/pickup`, cập nhật danh sách và hiện banner kết quả (thành công hoặc lỗi `409` nếu ngoài kỳ thuê).
     - `Gia hạn`: hiển thị khi `status === "RESERVED"` hoặc `PICKED_UP`, mở khung/panel nhập `newEndDate`, gọi `POST /api/rentals/{id}/extend`, hiển thị phí lần này + lịch sử và tải lại danh sách.
     - `Lịch sử`: xem lịch sử gia hạn từ `GET /api/rentals/{id}` cho mọi đơn (đặc biệt để sau khi reload trang vẫn mở xem được lịch sử đã lưu trong MySQL; hiển thị rõ thông báo khi chưa có lịch sử).
     - `Trả máy`: hiển thị khi `status === "PICKED_UP"`, mở khung/panel nhập `damageFee` (tùy chọn, rỗng = `0`), gọi `POST /api/rentals/{id}/return`, hiển thị kết quả quyết toán (`lateFee`, `damageFee`, `refundAmount`, `extraCharge`, `returnedDate`) và tải lại danh sách.
4. **Khu vực Báo cáo trả máy:**
   - Hai ô ngày `from` và `to` + nút `Xem báo cáo`.
   - Gọi `GET /api/rentals/report?from=...&to=...`.
   - Hiển thị: số đơn đã trả, số đơn trả trễ, tỷ lệ trả trễ (`%`), doanh thu (`VND`).
   - Hiển thị thông báo lỗi rõ ràng từ Backend khi thiếu ngày, ngày sai hoặc `from > to`.
5. **Trải nghiệm & ổn định:**
   - Mọi thao tác giữ nguyên style CSS hiện có của LensHub, không lỗi đỏ trên Console, không lưu lịch sử chỉ trong state mà luôn lấy từ Backend.

---

## 10. Validation & Error Handling Summary

| Nhóm lỗi | HTTP Status | Ví dụ |
|---|---|---|
| Tham số lọc sai | `400` | `date=2026-13-01`, `date=2026-02-29`, `status=BAD`, `category=DRONE` |
| Dữ liệu `newEndDate` sai | `400` | thiếu/rỗng, `2026-13-01`, `2026-02-29`, `newEndDate <= oldEndDate`, `addedDays > 7` |
| Dữ liệu `damageFee` sai | `400` | `-1`, `100.5`, `"abc"`, `true`, `999999999999` |
| Tham số báo cáo sai | `400` | thiếu `from` hoặc `to`, ngày sai, `from > to` |
| Tham số path/JSON sai kiểu | `400` | `POST /api/rentals/abc/pickup`, `GET /api/rentals/abc`, JSON lỗi cú pháp, tổng tiền vượt `Integer.MAX_VALUE` |
| Không tồn tại | `404` | `id` không có trong DB cho `GET /{id}`, `pickup`, `extend`, `return`, `deviceId` khi tạo đơn |
| Vi phạm trạng thái / quy tắc | `409` | nhận đơn không `RESERVED` hoặc ngoài kỳ thuê; gia hạn `RETURNED`/`CANCELLED`, quá hạn, quá 2 lần, trùng lịch; trả đơn không `PICKED_UP`; thao tác lại đơn đã `RETURNED` |

Tất cả trả JSON `{ "error": "..." }`.

---

## 11. Edge Cases (Trường hợp biên đã rà soát)

1. Lọc `date = D` khi `startDate == D` hoặc `endDate == D` (và đơn 1 ngày `startDate == endDate == D`).
2. Ngày không tồn tại: năm không nhuận `2026-02-29`, tháng 30 ngày `2026-04-31`, tháng `2026-13-01`, thiếu số 0 `2026-12-5`, chuỗi rác `abc`, chỉ khoảng trắng `"   "`.
3. Nhận máy đúng ngày biên: `TODAY == startDate` (cho phép), `TODAY == endDate` (cho phép), `TODAY == startDate - 1` (`409`), `TODAY == endDate + 1` (`409`).
4. Gia hạn đúng ngày biên: `addedDays == 1`, `3`, `4`, `7` (cho phép); `addedDays == 0`, `-1`, `8` (`400`).
5. Gia hạn đúng ngày `TODAY == endDate` (chưa quá hạn → cho phép nếu đủ điều kiện khác).
6. Gia hạn khi `endDate == TODAY - 1` (đã quá hạn → `409`).
7. Trùng lịch ngày biên khi gia hạn: đơn khác có `startDate == newEndDate` → `409`; đơn khác có `startDate == newEndDate + 1` → cho phép; đơn trùng là `CANCELLED` hoặc `RETURNED` → cho phép.
8. Gia hạn lần 2 (chuyển `extensionCount` 1 → 2): cho phép. Gia hạn lần 3 (`extensionCount == 2`): `409`.
9. Gia hạn có tỷ lệ 80% trên giá ngày lẻ (ví dụ `100.001 VND`, `addedDays = 4`) → làm tròn `HALF_UP` bằng số học nguyên, không sai số dấu phẩy động.
10. Trả máy đúng `endDate` (`lateDays == 0`, `lateFee == 0`).
11. Trả trễ 1, 2, 3+ ngày và trả trễ nhiều ngày làm phí trễ thô vượt quá tiền cọc (`lateFee` bị chặn bằng `rental.deposit`).
12. `lateFee + damageFee` nhỏ hơn `deposit` (có `refundAmount`), bằng `deposit` (cả hai bằng 0), lớn hơn `deposit` (có `extraCharge`).
13. `damageFee` rỗng / vắng / `null` (mặc định `0`), bằng `0`, âm, float `100.5` hoặc `100.0`, chuỗi `"100"`, boolean `true`, vượt `Integer.MAX_VALUE`.
14. Trả sớm (`TODAY < endDate`): giữ nguyên `rentalFee` + `extensionFee`, `lateFee = 0`, `returnedDate = TODAY`, giải phóng thiết bị cho đặt mới/gia hạn.
15. Báo cáo 1 ngày (`from == to`), khoảng không có đơn `RETURNED` (`returnedCount = 0, lateCount = 0, lateRate = 0, revenue = 0`), đơn `RETURNED` nằm đúng ngày biên `from` hoặc `to`, đơn `CANCELLED`/`PICKED_UP`/`RESERVED` nằm trong khoảng không được tính vào báo cáo.
16. Tỷ lệ trả trễ không chẵn (vd `1/3` → `33`, `2/3` → `67`) làm tròn `HALF_UP`.
17. Dữ liệu khác `init.sql` (ID bắt đầu khác 1, đơn giá khác, `LENSHUB_TODAY` khác).
18. Hai yêu cầu gia hạn/tạo đơn đồng thời trên cùng thiết bị được tuần tự hoá qua khóa `PESSIMISTIC_WRITE` trên `Device`.

---

## 12. Test Cases (Ma trận kiểm thử)

### 4.1 — Lọc & Nhận máy
- TC-41-01: `GET /api/rentals?date=2026-12-22` → trả đủ đơn có `startDate <= 2026-12-22 <= endDate` (gồm các đơn kết thúc `2026-12-22`).
- TC-41-02: `GET /api/rentals?date=2026-12-21` → trả đủ đơn bắt đầu `2026-12-21`.
- TC-41-03: `GET /api/rentals?date=2026-13-01` → `400`; `date=2026-02-29` → `400`; `date=abc` → `400`.
- TC-41-04: `GET /api/rentals?category=CAMERA`, `category=LENS` → đúng loại; `category=DRONE` → `400`; `category=camera` → `400`.
- TC-41-05: `GET /api/rentals?category=LENS&status=PICKED_UP&date=2026-12-22` → giao đúng cả 3 điều kiện.
- TC-41-06: `POST /api/rentals/{id}/pickup` với đơn `RESERVED` trong kỳ thuê → `200`, `status = PICKED_UP`.
- TC-41-07: `pickup` đơn không tồn tại → `404`.
- TC-41-08: `pickup` đơn đã `PICKED_UP`, `RETURNED`, `CANCELLED` → `409`.
- TC-41-09: `pickup` đơn `RESERVED` có `startDate > TODAY` hoặc `endDate < TODAY` → `409`.

### 4.2 — Gia hạn & Lịch sử
- TC-42-01: Gia hạn thêm 1 ngày, 3 ngày → phí `100% × addedDays × dailyRate`, lưu lịch sử MySQL.
- TC-42-02: Gia hạn thêm 4 ngày, 5 ngày, 7 ngày → ngày 1–3 giá 100%, ngày 4+ giá 80% (kiểm chứng `3 × 300.000 + 2 × 240.000 = 1.380.000`).
- TC-42-03: Gia hạn thêm 8 ngày → `400`; `newEndDate == oldEndDate` hoặc nhỏ hơn → `400`.
- TC-42-04: `newEndDate` sai định dạng (`2026-12-5`), ngày không tồn tại (`2026-13-01`, `2026-02-29`), thiếu body → `400`.
- TC-42-05: Gia hạn đơn quá hạn (`endDate < TODAY`) → `409`.
- TC-42-06: Gia hạn đơn `CANCELLED`, `RETURNED` → `409`; đơn không tồn tại → `404`.
- TC-42-07: Gia hạn lần 2 thành công; lần 3 → `409`.
- TC-42-08: Gia hạn trùng lịch với đơn `RESERVED`/`PICKED_UP` khác (bao gồm đơn khác bắt đầu đúng `newEndDate`) → `409`.
- TC-42-09: Gia hạn qua ngày của đơn `CANCELLED`/`RETURNED` khác cùng thiết bị → `200` thành công.
- TC-42-10: `GET /api/rentals/{id}` và tải lại trang React vẫn trả/hiển thị đầy đủ `history` đã lưu trong MySQL.

### 4.3 — Trả máy, Trả sớm & Báo cáo
- TC-43-01: Trả đúng ngày kết thúc → `lateFee = 0`, `refundAmount = deposit`, `extraCharge = 0`.
- TC-43-02: Trả trễ 1 ngày, 2 ngày → mỗi ngày 50% `dailyRate`.
- TC-43-03: Trả trễ ≥ 3 ngày → ngày 1–2 (50%), ngày 3+ (100%); trường hợp trễ vượt cọc → `lateFee = deposit`.
- TC-43-04: Có `damageFee`: ca hoàn cọc (`totalCharge < deposit`), ca hoà (`totalCharge == deposit`), ca thu thêm (`totalCharge > deposit`).
- TC-43-05: Không truyền `damageFee` / `{}` / `null` → mặc định `0`.
- TC-43-06: `damageFee` âm (`-100`), float (`100.5`, `100.0`), chuỗi (`"abc"`, `"100"`), boolean (`true`) → `400`.
- TC-43-07: Trả đơn `RESERVED`, `RETURNED`, `CANCELLED` → `409`; đơn không tồn tại → `404`.
- TC-43-08: Sau khi `RETURNED`, gọi `pickup` hoặc `extend` hoặc `return` lại → `409`.
- TC-43-09: Trả sớm (Mục 7, vd đơn #7 trả ngày `2026-12-21` thay vì `2026-12-23`) → `lateFee = 0`, giữ nguyên `rentalFee`, hoàn đủ cọc trừ `damageFee`, giải phóng thiết bị cho đặt mới.
- TC-43-10: Báo cáo có dữ liệu (đối chiếu thủ công `returnedCount`, `lateCount`, `lateRate`, `revenue`).
- TC-43-11: Báo cáo khoảng không có đơn `RETURNED` → mọi chỉ số `0`.
- TC-43-12: Báo cáo thiếu `from`/`to`, ngày sai, `from > to` → `400`.

### Hồi quy & UI
- TC-REG-01: `GET /api/devices`, `POST /api/rentals` (tạo thành công, chặn trùng lịch với `RESERVED`/`PICKED_UP`, cho phép trùng với `CANCELLED`/`RETURNED`, chặn > 14 ngày).
- TC-UI-01: Trên trình duyệt thực hiện đủ: lọc kết hợp, nhận máy, gia hạn, xem lịch sử, trả máy, xem báo cáo, reload kiểm tra dữ liệu & lịch sử còn nguyên, Console không có lỗi đỏ, tạo đơn & chặn trùng lịch vẫn hoạt động.

---

## 13. Acceptance Criteria (Tiêu chí nghiệm thu — cập nhật đối chiếu 2026-12-18)

- [x] Tất cả yêu cầu 4.1, 4.2, 4.3 hoạt động đúng với HTTP status `200`/`201`/`400`/`404`/`409` và format lỗi `{ "error": "..." }`. *(Xác minh trực tiếp qua source code + 120/120 unit/MockMvc test chạy lại ngày `2026-12-18`; kiểm thử API thật trên MySQL là bằng chứng phiên trước trong `submission.md` §2–§4, chưa tái chạy live trong phiên docs-only này.)*
- [ ] Không hardcode dữ liệu mẫu; chạy đúng trên dữ liệu khác `init.sql`. *(Đã xác minh tĩnh qua `git grep` và unit test dùng dữ liệu tổng hợp không phụ thuộc `init.sql`; chưa chạy thử live trên một bộ dữ liệu MySQL hoàn toàn khác `init.sql`.)*
- [ ] `rental_extensions` tồn tại bền vững trong MySQL, tự tạo khi khởi động với `init.sql` gốc (`ddl-auto=update`). *(Đã xác minh entity `RentalExtension`, JPQL, `ddl-auto=update` và `init.sql` nguyên vẹn; DDL/7 dòng thực tế ghi nhận ở phiên trước trong `submission.md` §3, chưa tái truy vấn MySQL trực tiếp trong phiên docs-only này.)*
- [x] Giao dịch `@Transactional` và khóa bản ghi bảo vệ tính nhất quán khi gia hạn/tạo đơn. *(Xác minh trực tiếp trong `RentalService`/`RentalRepository`/`DeviceRepository` và unit test `InOrder`; kiểm thử concurrency C1/C1b/C2/C3 trên MySQL là bằng chứng phiên trước trong `submission.md` §3.)*
- [x] Quyết định trả sớm khớp chính xác Mục 7 trong cả code, test và báo cáo. *(Xác minh trực tiếp tại `RentalService.returnRental`, `RentalServiceTest.returnRental_earlyReturn_keepsRentalFeeUnchangedAndRefundsDeposit` và phép tính `#7`, `#3`, `#27` trong `submission.md` §4.)*
- [ ] React build (`npm run build`) không lỗi, thao tác UI đầy đủ 4.1–4.3, reload còn dữ liệu, Console không lỗi đỏ. *(`npm run build` đã xác nhận exit `0` ngày `2026-12-18`; tuy nhiên kiểm thử Chrome 10 bước/reload chỉ là bằng chứng tóm tắt phiên trước, chưa có file screenshot/script CDP trong repo, và `submission.md` §4 ghi nhận 3 log network 404 `/favicon.ico` từ starter-kit có thể hiển thị đỏ trong Console.)*
- [ ] Chức năng cũ không bị hỏng; Backend chạy bằng `.\gradlew.bat bootRun` với `init.sql` gốc. *(Hồi quy đã xác minh qua code và unit/MockMvc test; chưa tái chạy live `bootRun` trên `init.sql` gốc trong phiên docs-only này.)*
