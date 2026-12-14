# PRD — Library Events Producer

**Trạng thái:** Đã triển khai hợp đồng domain và POST chỉ kiểm tra request. Kafka producer và PUT là các bài tiếp theo.

**Nguồn:** Tổng hợp từ nội dung bài học do người dùng cung cấp; không phải bản chép nguyên văn tài liệu trong bài học.

## 1. Bối cảnh và mục đích

Hệ thống thư viện cần thông báo cho các dịch vụ hạ nguồn khi thông tin sách được thêm hoặc cập nhật. Library Events Producer nhận yêu cầu qua REST API, kiểm tra dữ liệu và xuất bản sự kiện JSON lên Kafka topic `library-events`.

## 2. Mục tiêu

- Cung cấp API để gửi sự kiện thêm sách (`ADD`) và cập nhật sách (`UPDATE`).
- Chỉ xuất bản yêu cầu hợp lệ; trả về lỗi rõ ràng cho yêu cầu không hợp lệ.
- Dùng một hợp đồng JSON nhất quán để các dịch vụ tiêu thụ có thể xử lý sự kiện.
- Xác nhận Kafka đã nhận thông điệp trước khi báo yêu cầu thành công. Cơ chế gửi lại có thể tạo sự kiện trùng lặp.

## 3. Ngoài phạm vi

- Giao diện người dùng.
- Sự kiện xóa sách.
- Lưu trữ hoặc quản lý danh mục sách trong dịch vụ producer.
- Hàng đợi dead letter trong giai đoạn này.
- Kiểm thử tải hoặc đặt mục tiêu hiệu năng định lượng trong giai đoạn này.

## 4. Các bên liên quan

| Bên liên quan | Nhu cầu |
| --- | --- |
| API client và các dịch vụ nội bộ | Gửi sự kiện, nhận kết quả và lỗi dễ xử lý. |
| Dịch vụ tiêu thụ Kafka | Nhận thông điệp đúng schema và nhận diện được sự kiện trùng lặp. |
| Đội nền tảng/tích hợp | Cấu hình Kafka, vận hành topic và theo dõi lỗi xuất bản. |

## 5. API và quy tắc xử lý

POST chỉ nhận `ADD`; endpoint PUT trong kế hoạch chỉ nhận `UPDATE`. Controller và service POST được tách khỏi controller và service PUT dự kiến.

| Thao tác | Endpoint | `eventType` | Quy tắc ID |
| --- | --- | --- | --- |
| Thêm sách (đã triển khai) | `POST /libraryevents` | `ADD` | `libraryEventId` là `null`. |
| Cập nhật sách (dự kiến) | `PUT /api/v1/library-events` (đường dẫn đề xuất) | `UPDATE` | `libraryEventId` bắt buộc. |

1. API nhận một `LibraryEvent` dạng JSON.
2. Dịch vụ kiểm tra `eventType`, `libraryEventId` theo thao tác và sự hiện diện của `book` cùng các trường bắt buộc.
3. Trong bài POST hiện tại, request hợp lệ trả `200 OK` cùng event đã kiểm tra. Chưa xuất bản hoặc lưu event; phản hồi này chỉ xác nhận dữ liệu hợp lệ.
4. Trong bài Kafka tiếp theo, dịch vụ sẽ tuần tự hóa event thành JSON và gửi đến topic `library-events`. Chỉ báo xuất bản thành công sau khi Kafka broker xác nhận; điều này **không** có nghĩa là consumer đã xử lý xong.
5. Với yêu cầu không hợp lệ hoặc không thể xuất bản, dịch vụ trả về phản hồi lỗi có thông điệp và dấu thời gian.

## 6. Hợp đồng dữ liệu Layer 1

| Trường | Kiểu | Quy tắc |
| --- | --- | --- |
| `libraryEventId` | `long` hoặc `null` | `null` cho `ADD`, bắt buộc cho `UPDATE` theo ghi chú bài học. Ý nghĩa và nguồn tạo ID còn cần xác nhận. |
| `eventType` | `LibraryEventType` | Bắt buộc; chỉ nhận `ADD` hoặc `UPDATE` và phải khớp với endpoint. |
| `book` | object | Bắt buộc cho cả hai loại sự kiện. |
| `book.bookId` | `long` | Bắt buộc. |
| `book.bookName` | string | Bắt buộc, không được rỗng. |
| `book.bookAuthor` | string | Bắt buộc, không được rỗng. |
| Thuộc tính sách khác | Chưa xác định | Bổ sung vào schema sau khi thống nhất với consumer. |

Layer 1 dùng `@NotNull` cho `eventType`, `book` và `book.bookId`; dùng `@NotBlank` cho `book.bookName` và `book.bookAuthor`, cùng `@Valid` để kiểm tra lồng nhau. Ràng buộc cấp `LibraryEvent` yêu cầu `libraryEventId` là `null` khi `ADD` và có giá trị khi `UPDATE`. Giá trị `eventType` ngoài enum không hợp lệ khi chuyển JSON thành model. Controller POST đã gọi Bean Validation tại API.

Ví dụ payload cho thao tác thêm sách:

```json
{
  "libraryEventId": null,
  "eventType": "ADD",
  "book": {
    "bookId": 10,
    "bookName": "Clean Code",
    "bookAuthor": "Robert C. Martin"
  }
}
```

Ví dụ payload cho thao tác cập nhật sách:

```json
{
  "libraryEventId": 123,
  "eventType": "UPDATE",
  "book": {
    "bookId": 10,
    "bookName": "Clean Code — Revised",
    "bookAuthor": "Robert C. Martin"
  }
}
```

## 7. Hợp đồng Kafka và độ tin cậy

- Topic đích: `library-events`; giá trị thông điệp là JSON theo hợp đồng dữ liệu ở mục 6.
- Mục tiêu giao hàng: **at least once** cho thông điệp được Kafka xác nhận. Producer thử lại có backoff đối với lỗi tạm thời; consumer phải chịu được thông điệp trùng lặp.
- Khi Kafka không thể xác nhận thông điệp, API báo lỗi và không tuyên bố yêu cầu đã thành công. Trong trường hợp mất xác nhận, trạng thái xuất bản có thể chưa rõ; client cần xử lý việc gửi lại.
- Có thể dùng circuit breaker khi Kafka liên tục lỗi để tránh giữ yêu cầu quá lâu. Số lần thử lại, thời gian chờ và ngưỡng mở circuit breaker sẽ được chọn trong thiết kế kỹ thuật.
- Schema và cách chọn Kafka message key cần được thống nhất với consumer trước khi triển khai.

## 8. Phản hồi API và xử lý lỗi

| Tình huống | HTTP đề xuất | Nội dung |
| --- | --- | --- |
| POST hiện tại qua validation | `200 OK` | Trả event đã kiểm tra; không hàm ý đã xuất bản lên Kafka. |
| Kafka đã xác nhận thông điệp | `202 Accepted` | Xác nhận đã tiếp nhận để xử lý bất đồng bộ. |
| Payload thiếu trường, sai `eventType`, hoặc ID không hợp lệ | `400 Bad Request` | Mã lỗi, thông điệp rõ ràng, dấu thời gian. |
| Lỗi xuất bản Kafka hoặc lỗi hệ thống chưa dự kiến | `500 Internal Server Error` | Mã lỗi, thông điệp không lộ chi tiết nội bộ, dấu thời gian. |

Ví dụ lỗi:

```json
{
  "code": "VALIDATION_ERROR",
  "message": "book.bookName must not be blank",
  "timestamp": "2026-12-12T09:00:00Z"
}
```

`503 Service Unavailable` có thể diễn đạt lỗi Kafka tạm thời chính xác hơn `500`; cần thống nhất mã phản hồi trước khi chốt hợp đồng API.

## 9. Yêu cầu kỹ thuật

- Spring Boot 4, Spring Web MVC, Spring for Apache Kafka và Bean Validation.
- Java 25 là phiên bản mục tiêu theo ghi chú bài học. `pom.xml` hiện đặt Java 21, nên cần nâng cấu hình build và JDK khi bắt đầu triển khai nếu giữ yêu cầu Java 25.
- Cấu hình kết nối Kafka và topic phải tách khỏi mã nguồn để thay đổi theo môi trường.
- Chưa yêu cầu benchmark hiệu năng trong phạm vi PRD này.

## 10. Tiêu chí chấp nhận và kiểm thử

- **Unit test:** kiểm tra ánh xạ POST/`ADD`, PUT/`UPDATE`, các trường bắt buộc và việc gọi publisher đúng một lần với dữ liệu hợp lệ.
- **Integration test:** gửi yêu cầu hợp lệ và xác minh Kafka nhận JSON trên `library-events` với nội dung đúng.
- **Contract test:** xác minh tên trường, enum, kiểu dữ liệu và cấu trúc JSON theo schema đã thống nhất với consumer.
- **Negative test:** `eventType` sai, thiếu `book`, thiếu `bookId`, `bookName`/`bookAuthor` rỗng, ID sai quy tắc và Kafka không sẵn sàng; xác minh mã HTTP và cấu trúc lỗi.
- Test trường hợp gửi lại hoặc xác nhận thất lạc để kiểm tra hành vi trùng lặp và giới hạn của cam kết at least once.

## 11. Rủi ro và giảm thiểu

| Rủi ro | Cách giảm thiểu |
| --- | --- |
| Schema producer và consumer khác nhau | Thống nhất schema, version hóa khi cần và chạy contract test. |
| Thông điệp trùng lặp do thử lại | Xác định khóa nhận diện sự kiện; consumer xử lý idempotent. |
| Kafka gián đoạn | Retry có backoff, timeout, circuit breaker và phản hồi lỗi rõ ràng. |
| Không rõ trạng thái sau khi mất xác nhận | Ghi log/metric theo ID tương quan và quy định cách client gửi lại. |

## 12. Quyết định cần chốt

1. **Ý nghĩa `libraryEventId`:** đây là ID của từng sự kiện hay ID của bản ghi sách? Ghi chú vừa nói ID `null` khi thêm, vừa nói ID do upstream tạo. Cần xác định bên tạo ID và cách nhận diện sự kiện trùng lặp.
2. **Schema sách:** ngoài `bookId`, `bookName` và `bookAuthor`, có cần thêm trường nào khác không?
3. **Lỗi Kafka:** giữ `500` như nội dung trích xuất hay dùng `503` cho lỗi tạm thời? Cần thống nhất cả mã lỗi trong body.
4. **Kafka message key:** dùng trường nào để giữ thứ tự các cập nhật của cùng một cuốn sách?

## 13. Hiện trạng dự án

Project hiện có domain model bất biến `LibraryEvent`, `Book` và enum `LibraryEventType`, kèm ràng buộc Jakarta Bean Validation. POST `/libraryevents` đã có controller và service thêm sách riêng, trả lại request hợp lệ mà chưa xuất bản. Controller PUT, service cập nhật và Kafka publisher là các bước sau. Unit test validation được tách sang bước riêng trong `IMPLEMENTATION_PLAN_VIE.md`. `application.yaml` đã có cấu hình kết nối Kafka, serializer cho producer và topic `library-events`; mã nguồn chưa sử dụng cấu hình topic này. `compose.yaml` chưa khai báo Kafka service. Actuator và Prometheus cũng chưa được thêm vào `pom.xml`.
