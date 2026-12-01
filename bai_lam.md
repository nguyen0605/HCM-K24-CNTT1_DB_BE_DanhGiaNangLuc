# Bài làm CinemaBox – Database + Backend

Họ tên: Vũ Đăng Nguyên
Mã sinh viên: N24DTCN056
Lớp: HCM-K24-CNTT1

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [x] I1  - [x] I2  - [x] I3  - [x] Endpoint GET /api/bookings/{id}
- [x] F1  - [x] F2  - [x] F3  - [x] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có):

- Pha 1 làm ở mức AI-0: không sử dụng bất kỳ công cụ AI nào.

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Tôi dùng khóa bi quan (PESSIMISTIC_WRITE) trên dòng suất chiếu trong transaction: mỗi request đặt vé khóa dòng showtime trước khi đọc available_seats và trừ ghế, nên các request vào cùng một suất chiếu được xử lý tuần tự, không đọc được số ghế cũ. Tôi chọn khóa bi quan vì luồng đặt vé ngắn và cần chắc chắn không bán vượt; đồng thời thêm ràng buộc CHECK (available_seats >= 0) trong schema để chặn tuyệt đối ở tầng dữ liệu. Đã kiểm chứng bằng test đa luồng: 10 request cùng đặt 1 ghế vào suất còn 5 ghế, kết quả đúng 5 request thành công, available_seats về 0, không âm.

### Cách bạn hoàn tác khi thanh toán lỗi

Toàn bộ thao tác đặt vé nằm trong một phương thức @Transactional: trừ ghế và lưu booking CONFIRMED trước, sau đó gọi PaymentGateway.charge để lấy payment_ref. Nếu cổng thanh toán ném PaymentFailedException thì transaction rollback toàn bộ, ghế được trả lại và không có booking CONFIRMED nào của lần đặt đó. Đã kiểm chứng bằng test thanh toán bị từ chối: available_seats giữ nguyên và không phát sinh booking.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

Lớp BookingFeatureTest:

- taoVeThanhCong_traVe201_vaTruGhe: đặt vé hợp lệ trả 201, đúng số tiền, trạng thái CONFIRMED, trừ ghế.
- khachGold_duocGiam15PhanTram: khách GOLD được giảm 15% (làm tròn xuống).
- quantityNgoaiKhoang_tra400: quantity ngoài 1..8 trả 400 VALIDATION_FAILED.
- khongDuGhe_tra409_vaKhongDoiDuLieu: không đủ ghế trả 409 NOT_ENOUGH_SEATS, dữ liệu không đổi.
- thanhToanThatBai_tra402_vaHoanTacDuLieu: cổng từ chối trả 402 và rollback dữ liệu.
- huyVe_traGheVaCancelled: huỷ vé trả ghế và chuyển CANCELLED.
- huyVeDaHuy_tra409: huỷ vé không ở CONFIRMED trả 409 INVALID_STATE.
- xemChiTietVe_traDuBayTruong: GET /api/bookings/{id} trả đủ 7 trường.
- xemChiTietKhongTonTai_tra404: id không tồn tại trả 404 NOT_FOUND.
- dongThoi_khongBanVuotSoGhe: 10 luồng cùng đặt một suất, không bán vượt số ghế.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Chống bán vượt số ghế khi nhiều người đặt cùng lúc nên làm thế nào | AI gợi ý hai hướng: khóa lạc quan (@Version) hoặc khóa bi quan (PESSIMISTIC_WRITE) trên dòng showtime | Giữ khóa bi quan: luồng đặt vé ngắn, cần chắc chắn không oversell; đã kiểm chứng bằng test đa luồng 10 request cho 5 ghế, đúng 5 thành công và available_seats về 0 |
| 2 | Làm sao hoàn tác khi thanh toán lỗi | AI gợi ý đặt trừ ghế + lưu booking và gọi charge trong cùng transaction để rollback khi ném PaymentFailedException | Giữ, nhưng sửa thứ tự: trừ ghế và lưu booking trước rồi mới charge, để exception làm rollback cả hai; kiểm chứng bằng test thanh toán bị từ chối thấy ghế không đổi và không có booking |
| 3 | Có nên thêm ràng buộc ở tầng CSDL không | AI gợi ý thêm CHECK (available_seats >= 0) và test huỷ vé trả ghế | Giữ: thêm CHECK vào schema và viết test huỷ vé; đã chạy thử chèn available_seats âm thì H2 chặn |