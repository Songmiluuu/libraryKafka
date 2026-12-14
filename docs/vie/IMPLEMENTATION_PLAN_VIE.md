# Kế hoạch triển khai — Library Events Producer

**Nguồn:** [PRD_VIE.md](PRD_VIE.md)

**Phạm vi hiện tại:** Layer 1 và POST chỉ kiểm tra request ở Layer 2. Kafka producer là bài tiếp theo; unit test validation vẫn là bước riêng.

## Hợp đồng đã chốt cho Layer 1

- `LibraryEvent` là record bất biến gồm `libraryEventId`, `libraryEventType` và `book`.
- `Book` là record bất biến gồm `bookId`, `bookName` và `bookAuthor`.
- Enum `LibraryEventType` chỉ gồm `ADD` và `UPDATE`. Hợp đồng JSON dùng đúng các giá trị chữ hoa này.
- `libraryEventType`, `book` và `book.bookId` bắt buộc. `book.bookName` và `book.bookAuthor` không được rỗng hoặc chỉ có khoảng trắng. Validation đi từ `LibraryEvent` xuống `Book`.
- Với `ADD`, `libraryEventId` là tùy chọn; với `UPDATE`, trường này phải có giá trị.
- REST API chỉ nhận `ADD` qua POST và `UPDATE` qua PUT. POST được triển khai ở Layer 2; PUT vẫn nằm trong kế hoạch.

## Layer 1 — Domain model và validation (đã triển khai)

1. Định nghĩa `Book` và `LibraryEvent` bằng Java record trong `com.example.demo.domain`.
2. Định nghĩa enum `LibraryEventType` với `ADD` và `UPDATE`.
3. Gắn Jakarta Bean Validation cho các trường bắt buộc và dùng `@Valid` để kiểm tra lồng nhau trong `Book`.
4. Tạo ràng buộc cấp record cho `libraryEventId` vì quy tắc này phụ thuộc vào `libraryEventType`.
5. Biên dịch mã nguồn chính bằng `mvn -DskipTests compile`. Không viết unit test validation trong layer này.
6. Dùng AI coding assistant để tạo và cập nhật mã nguồn cùng kế hoạch. Commit với đúng thông điệp: `implement the domain models for book and library event with validation rules`.

**Điều kiện hoàn thành:** Các record, enum và ràng buộc biên dịch được; PRD và kế hoạch tiếng Việt, tiếng Anh dùng cùng tên trường và quy tắc.

## Layer 2 — POST endpoint và service thêm sách (đã triển khai)

- Tạo POST `/v1/library-events` trong controller riêng cho luồng thêm sách, với `AddLibraryEventService` tách riêng.
- Dùng `@Valid` cho request `LibraryEvent`; trả `400 Bad Request` nếu `libraryEventType` khác `ADD`.
- Ở giai đoạn chỉ kiểm tra request, trả `200 OK` cùng event hợp lệ. Phản hồi này không khẳng định event đã được xuất bản hoặc lưu trữ.
- Giữ controller PUT và service cập nhật tách riêng; không tạo Kafka producer trong layer này.

## Layer 3 — Kafka publisher và môi trường local (bài tiếp theo)

- Tạo publisher đọc topic từ `application.yaml`, tuần tự hóa `LibraryEvent` thành JSON và chờ broker xác nhận trước khi báo thành công.
- Xác định timeout, retry có backoff và báo lỗi xuất bản mà không tuyên bố thành công.
- Bổ sung Kafka service có thể chạy vào `compose.yaml` và kiểm tra kết nối.
- Kết nối service thêm sách hiện có với publisher, rồi thay phản hồi POST chỉ kiểm tra request bằng `201 Created` sau khi broker xác nhận.

## Layer 4 — PUT endpoint và service cập nhật sách

- Tạo controller PUT `/v1/library-events` riêng và một service riêng cho sự kiện `UPDATE`.
- Gọi Bean Validation bằng `@Valid`, chỉ nhận `UPDATE` trong `libraryEventType` và yêu cầu `libraryEventId` có giá trị.
- Service cập nhật gọi Kafka publisher dùng chung. Chỉ trả `200 OK` sau khi broker xác nhận và dùng cùng hợp đồng lỗi.

## Layer 5 — Unit test validation (bước học riêng)

- Dùng Jakarta `Validator` để kiểm tra sự kiện `ADD` và `UPDATE` hợp lệ.
- Kiểm tra `libraryEventType` null, `book` null, `bookId` null, `bookName` và `bookAuthor` rỗng, cùng trường hợp thiếu `libraryEventId` cho `UPDATE`.
- Xác nhận lỗi validation lồng nhau chỉ đúng trường của `book` và record hợp lệ không có lỗi.

## Layer 6 — Kiểm thử API, tích hợp và hợp đồng

- Kiểm tra controller POST và service thêm sách riêng với controller PUT và service cập nhật, gồm ánh xạ phương thức sang loại sự kiện, validation, phản hồi và lời gọi publisher.
- Kiểm tra JSON cùng topic thực tế bằng integration test với Kafka.
- Xác minh hợp đồng JSON với consumer và bao phủ lỗi broker, trường hợp mất xác nhận.

## Quyết định cần chốt trước các layer sau

- Xác định ý nghĩa và nguồn tạo `libraryEventId`, kể cả cách nhận diện sự kiện trùng lặp.
- Quyết định có thêm trường sách hay không và xác nhận dùng `libraryEventId` làm Kafka message key khi có giá trị.
- Chọn mã HTTP và mã lỗi cho lỗi Kafka tạm thời.
