# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 02
- **Họ và tên:**
- **Lớp:**
- **Link repository GitHub:**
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
# Đã chạy (JUnit 5 + MockMvc trên branch feat/lenshub-rental, không phụ thuộc MySQL):
cd lenshub-rental/backend
.\gradlew.bat test --console=plain
```

```text
# Kết quả đã xác minh thật (BUILD SUCCESSFUL in 21s, exit code 0):
- RentalServiceTest: 100/100 PASS (0 failures, 0 errors, 0 skipped)
- RentalControllerTest: 18/18 PASS (0 failures, 0 errors, 0 skipped)
- GlobalExceptionHandlerTest: 2/2 PASS (0 failures, 0 errors, 0 skipped)
Bao phủ 4.1 trong unit/MockMvc test:
- Lọc ngày endDate == 2026-12-22, startDate == 2026-12-21, đơn 1 ngày, ngày ngoài kỳ.
- Ngày sai: 2026-13-01, 2026-02-29, 2026-04-31, 2026-12-5, abc, "   " -> HTTP 400.
- Status sai: BAD, reserved, "   " -> HTTP 400.
- Category: CAMERA, LENS, kết hợp LENS + PICKED_UP + 2026-12-22; sai (DRONE, camera, lens, "   ") -> HTTP 400.
- Nhận máy: biên startDate/endDate -> 200 PICKED_UP; sai trạng thái/ngoài kỳ -> 409; không tồn tại -> 404; id "abc" -> 400.

# API thật trên MySQL & kiểm thử trình duyệt (mục 4.1):
NOT VERIFIED (BLOCKED) — database lenshub_db chưa tồn tại trên MySQL 8.0.45 và chưa có xác nhận chạy lenshub-rental/database/init.sql (chứa DROP DATABASE IF EXISTS lenshub_db;).
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Gia hạn và lịch sử)

Ghi các ca: thêm 1–3 ngày, thêm từ 4 ngày, trùng đơn khác của cùng thiết bị, gia hạn lần 3, ngày mới sai, đơn quá hạn, xem lịch sử.

```shell
# Đã chạy (JUnit 5 + MockMvc trên branch feat/lenshub-rental, không phụ thuộc MySQL):
cd lenshub-rental/backend
.\gradlew.bat test --console=plain
```

```text
# Kết quả đã xác minh thật (BUILD SUCCESSFUL in 21s, exit code 0, tổng 120/120 PASS):
- Phí bậc thang (số học nguyên HALF_UP):
  300000 x 1 = 300000; x 3 = 900000; x 4 = 1140000; x 5 = 1380000; x 7 = 1860000;
  100001 x 4 = 380004; 100001 x 5 = 460005; 100002 x 5 = 460009.
- Khóa chống race condition: InOrder Device -> Rental, không gọi findById(Rental) trước lock, dùng locking read findByDeviceIdAndStatusInForUpdate.
- Lần 2 (1 -> 2) thành công; lần 3 (extensionCount == 2) -> 409.
- Trùng ngày biên other.startDate == newEndDate -> 409; liền kề newEndDate + 1 -> 200; đơn CANCELLED bị loại bởi ACTIVE_STATUSES.
- Đơn quá hạn (endDate < TODAY), RETURNED, CANCELLED -> 409; không tồn tại (kể cả body rỗng) -> 404.
- newEndDate <= oldEndDate, +8 ngày, sai định dạng/ngày không tồn tại, JSON hỏng, overflow extensionFee -> 400.
- GET /api/rentals/{id} và POST /api/rentals/{id}/extend trả rentalId phẳng trong history[].

# Bảng MySQL rental_extensions (DESCRIBE / SHOW CREATE TABLE), API thật & reload trình duyệt (mục 4.2):
NOT VERIFIED (BLOCKED) — database lenshub_db chưa tồn tại trên MySQL 8.0.45 và chưa có xác nhận chạy lenshub-rental/database/init.sql.
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Trả máy và báo cáo)

Ghi các ca: trả trễ 1–2 ngày, trả trễ từ 3 ngày, phí trễ chạm trần cọc, có phí hư hỏng, phí hư hỏng sai, trả đơn chưa nhận máy, trả sớm (theo quyết định của bạn), báo cáo một khoảng ngày, báo cáo sai tham số.

```shell
# Đã chạy (JUnit 5 + MockMvc trên branch feat/lenshub-rental, không phụ thuộc MySQL):
cd lenshub-rental/backend
.\gradlew.bat test --console=plain
```

```text
# Kết quả đã xác minh thật (BUILD SUCCESSFUL in 21s, exit code 0, tổng 120/120 PASS):
- Phí trễ & trần cọc (số học nguyên HALF_UP):
  lateDays=0 -> 0; rate 150000: 1d -> 75000, 2d -> 150000;
  rate 120000: 3d -> 240000; rate 350000 deposit 1200000: 5d -> 1200000 (chạm trần);
  rate 100000 deposit 400000: 8d -> 400000 (chạm trần); rate 100001: 1d -> 50001, 2d -> 100001.
- Quyết toán: hoàn cọc (trễ 300k + hư 100k, cọc 1M -> hoàn 600k, thu thêm 0);
  hoà vốn (cọc 1.2M, trễ 1.2M -> 0/0); thu thêm (cọc 1.2M, trễ 1.2M + hư 250k -> hoàn 0, thu thêm 250k).
- damageFee: body rỗng / {} / null -> 0; Integer.MAX_VALUE -> hợp lệ;
  -1, 100.5, 100.0, "100", "abc", true, [], {}, 2147483648, 999999999999, JSON primitive/hỏng -> 400.
- Trả sớm (đơn giả lập 2026-12-18..2026-12-23 trả ngày 2026-12-21): giữ nguyên rentalFee=600000, startDate/endDate; lateFee=0, refundAmount=400000, extraCharge=0, returnedDate=2026-12-21.
- Sai trạng thái (RESERVED/RETURNED/CANCELLED) -> 409; không tồn tại -> 404; sau RETURNED gọi pickup/extend/return -> 409.
- Báo cáo: dữ liệu khớp mẫu #13..#17 (5 đơn, 3 trễ, 60%, 4280000 VND); rỗng -> 0/0/0/0;
  1/3 -> 33%, 2/3 -> 67%, 1/8 (12.5%) -> 13% (HALF_UP); doanh thu kiểu long (3000000000);
  thiếu/sai tham số hoặc from > to -> 400; route /report ưu tiên hơn /{id}.

# API thật, đối chiếu SQL & kiểm thử trình duyệt (mục 4.3):
NOT VERIFIED (BLOCKED) — database lenshub_db chưa tồn tại trên MySQL 8.0.45 và chưa có xác nhận chạy lenshub-rental/database/init.sql.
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
# git log --oneline (nhánh feat/lenshub-rental; nhánh master giữ nguyên ở baseline 21fb477):
bab2bc2 fix: prevent extendRental stale cache/snapshot, guard UI races, expand tests
a86aa67 feat(frontend): integrate filters, pickup, extend history, return, and report UI
dd0df63 feat(backend): add extension history table, extend API, return settlement, and report API
6abf6d2 feat(backend): fix date filter, add category filter, and pickup API
b05e508 docs: add AGENTS.md, spec, and implementation plan
21fb477 chore: initial unmodified starter-kit

# git diff --stat 21fb477 HEAD (trước commit cập nhật submission.md):
 AGENTS.md                                          | 120 +++
 docs/plans/lenshub-rental-plan.md                  | 249 ++++++
 docs/specs/lenshub-rental.md                       | 415 ++++++++++
 .../com/lenshub/controller/RentalController.java   |  38 +-
 .../java/com/lenshub/dto/ExtendRentalRequest.java  |   8 +
 .../java/com/lenshub/dto/ReturnReportResponse.java |  32 +
 .../lenshub/exception/GlobalExceptionHandler.java  |  14 +
 .../java/com/lenshub/model/RentalExtension.java    |  75 ++
 .../com/lenshub/repository/DeviceRepository.java   |   9 +
 .../repository/RentalExtensionRepository.java      |   9 +
 .../com/lenshub/repository/RentalRepository.java   |  22 +
 .../java/com/lenshub/service/RentalService.java    | 238 +++++-
 .../lenshub/controller/RentalControllerTest.java   | 302 +++++++
 .../exception/GlobalExceptionHandlerTest.java      |  52 ++
 .../com/lenshub/service/RentalServiceTest.java     | 864 +++++++++++++++++++++
 lenshub-rental/frontend/src/App.jsx                | 617 +++++++++++++--
 lenshub-rental/frontend/src/api/rentalsApi.js      |  52 +-
 lenshub-rental/frontend/src/styles.css             | 100 ++-
 18 files changed, 3160 insertions(+), 56 deletions(-)

# npm run build (trong lenshub-rental/frontend/):
vite v5.4.21 building for production...
✓ 32 modules transformed.
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-DHKqHnfd.css    2.71 kB │ gzip:  0.98 kB
dist/assets/index-DhS7PknT.js   156.53 kB │ gzip: 49.90 kB
✓ built in 743ms
(exit code 0)

# Nhận xét phạm vi thay đổi:
Toàn bộ thay đổi nằm đúng trong phạm vi tài liệu (AGENTS.md, docs/), Backend (src/main, src/test), Frontend (src/) và submission.md. Không sửa sample-agent.diff, database/init.sql, .env hay cấu hình công nghệ nền; không commit .env, backend/build/, backend/.gradle/, frontend/node_modules/, frontend/dist/ hay thư mục .agents/.

# Lưu ý trạng thái:
Phần kiểm thử tích hợp trên MySQL thật (init.sql, DESCRIBE rental_extensions, API curl thật, UI trình duyệt 10 bước) đang chờ xác nhận chạy database/init.sql và sẽ được cập nhật vào mục 2–4 sau khi chạy xong.
```
