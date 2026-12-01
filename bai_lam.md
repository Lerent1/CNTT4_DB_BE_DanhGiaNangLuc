# Bài làm CinemaBox – Database + Backend

Họ tên: Nguyễn Tuấn Minh
Mã sinh viên: PTIT-HN-166
Lớp: k24-CNTT4

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [x] I1  - [x] I2  - [x] I3  - [ ] Endpoint GET /api/rooms/{id}
- [x] F1  - [x] F2  - [x] F3  - [ ] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có): Trước mốc 1 đã viết bản nháp các tệp SQL (I1–I3, F1–F3) và làm một phần endpoint `GET /api/rooms/{id}` (chưa có `showtimeCount`), `GET /api/customers/{id}` (chưa có tạo mới và phân trang). Sang Pha 2 đã sửa các tệp SQL, bổ sung phần còn thiếu của 4.1.4 và 4.2.4 (không sửa code cũ đang chạy), đồng thời hoàn thiện mục 4.3 (đặt vé, huỷ vé, xử lý đồng thời, ràng buộc DB và test).

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Kết hợp **khoá `ReentrantLock` theo từng `showtimeId`** ở tầng `BookingService` với **khoá bi quan (`PESSIMISTIC_WRITE` / `SELECT ... FOR UPDATE`)** trong `ShowtimeRepository.findByIdForUpdate` bên trong transaction của `BookingTransactionService`. Các request vào cùng một suất chiếu sẽ xếp hàng tuần tự trước khi vào transaction (tránh hết `LOCK_TIMEOUT` trên H2 khi cổng thanh toán mất ~80ms/lần và tránh từ chối nhầm `409` khi vẫn còn ghế), trong khi các suất chiếu khác nhau vẫn xử lý song song. Đồng thời, bảng `showtimes` trong `schema.sql` có thêm ràng buộc `CHECK (available_seats >= 0)` để bảo vệ ở tầng cơ sở dữ liệu. Cách này đã được kiểm chứng qua các test đa luồng trong `BookingApiTest` (`datVeDongThoiCungMotSuat_khongBanVuotVaKhongTuChoiNham` và `datVeDongThoiLanThanhToanLoi_duLieuVaMaTraVeDung`).

### Cách bạn hoàn tác khi thanh toán lỗi

Toàn bộ quy trình đặt vé chạy trong `@Transactional(rollbackFor = Exception.class)` ở `BookingTransactionService.createBookingInTx`. Sau khi kiểm tra đủ ghế và trừ `available_seats` (kèm `saveAndFlush`), hệ thống gọi `PaymentGateway.charge(customerId, totalAmount)`. Khi cổng thanh toán từ chối và ném `PaymentFailedException` (RuntimeException), Spring tự động rollback transaction nên `available_seats` giữ nguyên và không có bản ghi `Booking` nào được lưu; `GlobalExceptionHandler` bắt `PaymentFailedException` để trả về HTTP `402 PAYMENT_FAILED` theo đúng định dạng `ApiError`.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

Lớp `vn.rikkei.cinemabox.booking.BookingApiTest`:
- `datVeThanhCong_standardVaGoldGiam20PhanTram`: Đặt vé hợp lệ cho khách `STANDARD` và `GOLD` (giảm 20%), kiểm tra HTTP 201, `totalAmount`, `status = CONFIRMED`, `paymentRef`, và số ghế bị trừ đúng.
- `datVeLoiDauVaoVaKhongTimThay_traDungMaLoi`: Kiểm tra `400 VALIDATION_FAILED` (thiếu trường, `quantity` ngoài 1..6), `400 BAD_REQUEST` (JSON lỗi), `404 NOT_FOUND` (khách hoặc suất chiếu không tồn tại).
- `datVeKhongDuGhe_tra409VaKhongDoiDuLieu`: Kiểm tra khi không đủ ghế trả `409 NOT_ENOUGH_SEATS` và DB không thay đổi.
- `thanhToanBiTuChoi_tra402VaHoanTacDuLieu`: Kiểm tra khi tổng tiền > 1.000.000đ trả `402 PAYMENT_FAILED`, ghế hoàn tác nguyên vẹn và không lưu vé.
- `huyVeThanhCongVaChanHuyLanHai`: Kiểm tra `POST /api/bookings/{id}/cancel` hoàn ghế trả `200 CANCELLED`, huỷ lại trả `409 INVALID_STATE`, id không tồn tại trả `404 NOT_FOUND`.
- `rangBuocCoSoDuLieu_chanSoGheAm`: Kiểm tra DB tự chặn cập nhật `available_seats < 0` bằng `DataIntegrityViolationException`.
- `datVeDongThoiCungMotSuat_khongBanVuotVaKhongTuChoiNham`: 20 luồng đặt đồng thời vào suất còn 8 ghế -> đúng 8 request trả 201, 12 request trả 409, `available_seats = 0`.
- `datVeDongThoiLanThanhToanLoi_duLieuVaMaTraVeDung`: 12 luồng đặt đồng thời gồm 6 luồng hợp lệ (201) và 6 luồng vượt hạn mức thanh toán (402) -> đối soát đúng số ghế còn lại và tổng vé `CONFIRMED`.

Lớp `vn.rikkei.cinemabox.customer.RoomAndCustomerApiTest`:
- `xemPhongChieu_coSuatChieu_khongSuatChieu_vaKhongTonTai`: Kiểm tra `GET /api/rooms/{id}` trả đủ 4 trường gồm `showtimeCount` đếm từ DB (cả phòng có suất, phòng trống `0`, và `404 NOT_FOUND`).
- `taoVaXemKhachHang_hopLe_macDinhStandard_vaDocLaiDuoc`: Kiểm tra `POST /api/customers` trim `fullName`, mặc định `STANDARD`, trả `201` và đọc lại qua `GET /api/customers/{id}`.
- `taoKhachHang_loiValidate_emailTrung_memberLevelLa_vaJsonHong`: Kiểm tra `400 VALIDATION_FAILED` (kể cả `fullName` sau trim dưới 2 ký tự, `memberLevel` lạ), `409 CONFLICT` khi trùng email, `400 BAD_REQUEST` khi JSON hỏng.
- `danhSachKhachHangPhanTrang_sapXepEmail_trangVuotQua_vaThamSoSai`: Kiểm tra `GET /api/customers` mặc định `page=0, size=8`, sort `email` tăng dần, trang vượt quá trả `content` rỗng, và `page`/`size` sai trả `400 BAD_REQUEST`.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Thiết kế phần 4.3 (đặt vé, huỷ vé, xử lý đồng thời và rollback) giữ nguyên 4.1 và 4.2 | Kết hợp `ReentrantLock` theo `showtimeId` với `PESSIMISTIC_WRITE`, thêm `CHECK (available_seats >= 0)` và `GlobalExceptionHandler` cho các mã lỗi 4.3 | Giữ thiết kế khoá theo `showtimeId` kết hợp `@Transactional` tách riêng sang `BookingTransactionService` để tránh lỗi self-invocation của Spring AOP và tránh H2 lock timeout khi `FakePaymentGateway` mất 80ms/request; kiểm chứng qua `BookingApiTest`. |
| 2 | Viết test đồng thời lẫn thanh toán lỗi trên cùng một suất chiếu | Gợi ý tạo suất chiếu thử nghiệm với 15 ghế cho 6 request 2 vé + 6 request 5 vé lỗi thanh toán | Sửa số ghế khởi tạo trong test từ 15 lên 20 sau khi chạy `./gradlew.bat test` lần đầu bị fail do các luồng 2 vé lấy trước 12 ghế làm 1 luồng 5 vé nhận `409 NOT_ENOUGH_SEATS` thay vì đi tới cổng thanh toán `402`; sau khi sửa và chạy lại toàn bộ 10 test đều xanh. |
| 3 | Bổ sung tính năng nâng cao huỷ vé (`POST /api/bookings/{id}/cancel`), ràng buộc DB `CHECK (available_seats >= 0)` và xử lý lỗi tập trung | Thêm `cancelBookingInTx` khoá bi quan `Booking` rồi `Showtime`, thêm `ck_showtimes_available_seats` trong `schema.sql`, mở rộng `GlobalExceptionHandler` | Giữ toàn bộ để đảm bảo huỷ vé trả ghế chính xác, không huỷ trùng (trả `409 INVALID_STATE`) và DB tự chặn số ghế âm; kiểm chứng qua `huyVeThanhCongVaChanHuyLanHai` và `rangBuocCoSoDuLieu_chanSoGheAm`. |
| 4 | Kiểm tra build và toàn bộ test tự động | Chạy `.\gradlew.bat test bootJar` | Giữ nguyên; xác nhận toàn bộ 10/10 test (`TuKiemTraTest` và `BookingApiTest`) đều xanh và đóng gói `cinemabox.jar` thành công. |
| 5 | Sửa lỗi tên cột, JOIN và ràng buộc trong 5 tệp SQL (`i2`, `i3`, `f1`, `f2`, `f3`) theo đúng `schema.sql` | Sửa `id`/`name`/`member_level`, thêm bảng trung gian `showtimes` ở `i3` và `f2`, lọc giờ `CAST(start_time AS TIME)` ở `i2`, đổi `role` sang `CHECK` và FK `rooms(id)` ở `f1` | Giữ toàn bộ và chạy kiểm chứng trực tiếp cả 6 tệp SQL trên H2 chế độ MySQL với `schema.sql` và `data.sql` (kèm test dữ liệu đúng/sai cho `employees`). |
| 6 | Bổ sung phần còn thiếu của 4.1.4 (`showtimeCount`) và 4.2.4 (tạo khách hàng, phân trang, validate, lỗi) giữ nguyên code cũ | Thêm `countByRoomId`, trường `showtimeCount` cho `RoomResponse`, `CreateCustomerRequest`, `POST /api/customers`, `GET /api/customers`, `DuplicateException` và `BadRequestException` | Giữ phương thức `getById` cũ và chỉ bổ sung phần mới; kiểm chứng bằng 4 test trong `RoomAndCustomerApiTest` và chạy xanh toàn bộ 14/14 test (`./gradlew.bat test bootJar`). |
