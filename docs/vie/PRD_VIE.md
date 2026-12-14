# PRD — Library Events Producer

**Trạng thái:** Đã triển khai hợp đồng domain và POST chỉ kiểm tra request. Kafka producer và PUT là các bài tiếp theo. Hợp đồng API chuẩn theo PRD của repo mẫu.

**Nguồn:** Tổng hợp từ nội dung bài học do người dùng cung cấp và `library-events-producer-v2/docs/1_PRD.md` của repo mẫu; không phải bản chép nguyên văn.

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

POST chỉ nhận `ADD`; endpoint PUT trong kế hoạch chỉ nhận `UPDATE`. Cả hai dùng đường dẫn `/v1/library-events` và trường JSON `libraryEventType`. Controller và service POST được tách khỏi controller và service PUT dự kiến.

| Thao tác | Endpoint | `libraryEventType` | Quy tắc ID |
| --- | --- | --- | --- |
| Thêm sách (đã triển khai) | `POST /v1/library-events` | `ADD` | Có thể bỏ `libraryEventId`, gửi `null`, hoặc gửi ID do client cung cấp. |
| Cập nhật sách (dự kiến) | `PUT /v1/library-events` | `UPDATE` | `libraryEventId` bắt buộc. |

1. API nhận một `LibraryEvent` dạng JSON.
2. Dịch vụ kiểm tra `libraryEventType`, `libraryEventId` theo thao tác và sự hiện diện của `book` cùng các trường bắt buộc.
3. Trong bài POST hiện tại, request hợp lệ trả `200 OK` cùng event đã kiểm tra. Chưa xuất bản hoặc lưu event; phản hồi này chỉ xác nhận dữ liệu hợp lệ.
4. Trong bài Kafka tiếp theo, dịch vụ sẽ tuần tự hóa event thành JSON và gửi đến topic `library-events`. Sau khi Kafka broker xác nhận, POST trả `201 Created`, PUT trả `200 OK`, cùng event hợp lệ. Xác nhận này **không** có nghĩa là consumer đã xử lý xong.
5. Với yêu cầu không hợp lệ hoặc không thể xuất bản, dịch vụ trả về phản hồi lỗi có thông điệp và dấu thời gian.

## 6. Hợp đồng dữ liệu Layer 1

| Trường | Kiểu | Quy tắc |
| --- | --- | --- |
| `libraryEventId` | `long` hoặc `null` | Tùy chọn cho `ADD`; bắt buộc cho `UPDATE`. Ý nghĩa và nguồn tạo ID còn cần xác nhận. |
| `libraryEventType` | `LibraryEventType` | Bắt buộc; chỉ nhận `ADD` hoặc `UPDATE` và phải khớp với endpoint. |
| `book` | object | Bắt buộc cho cả hai loại sự kiện. |
| `book.bookId` | `long` | Bắt buộc. |
| `book.bookName` | string | Bắt buộc, không được rỗng. |
| `book.bookAuthor` | string | Bắt buộc, không được rỗng. |
| Thuộc tính sách khác | Chưa xác định | Bổ sung vào schema sau khi thống nhất với consumer. |

Layer 1 dùng `@NotNull` cho `libraryEventType`, `book` và `book.bookId`; dùng `@NotBlank` cho `book.bookName` và `book.bookAuthor`, cùng `@Valid` để kiểm tra lồng nhau. Ràng buộc cấp `LibraryEvent` yêu cầu `libraryEventId` có giá trị khi `UPDATE`. Giá trị `libraryEventType` ngoài enum không hợp lệ khi chuyển JSON thành model. Controller POST đã gọi Bean Validation tại API.

Ví dụ payload cho thao tác thêm sách:

```json
{
  "libraryEventId": null,
  "libraryEventType": "ADD",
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
  "libraryEventType": "UPDATE",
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
- Kafka message key là `libraryEventId` khi có giá trị, theo PRD mẫu. Khi không có ID, thông điệp không có key. Cần xác nhận cách này với consumer trước khi triển khai.

## 8. Phản hồi API và xử lý lỗi

| Tình huống | HTTP đề xuất | Nội dung |
| --- | --- | --- |
| POST hiện tại qua validation | `200 OK` | Trả event đã kiểm tra; không hàm ý đã xuất bản lên Kafka. |
| Kafka đã xác nhận thông điệp POST (tương lai) | `201 Created` | Trả event đã xuất bản. |
| Kafka đã xác nhận thông điệp PUT (tương lai) | `200 OK` | Trả event đã xuất bản. |
| Payload thiếu trường, sai `libraryEventType`, hoặc ID không hợp lệ | `400 Bad Request` | Mã lỗi, thông điệp rõ ràng, dấu thời gian. |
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
- Java 25 là phiên bản mục tiêu trong PRD mẫu. `pom.xml` hiện đặt Java 21; nâng cấu hình build và JDK là bước tương thích riêng trước khi sử dụng các tính năng Java 25.
- Cấu hình kết nối Kafka và topic phải tách khỏi mã nguồn để thay đổi theo môi trường.
- Website sau này cần gửi `libraryEventType` đến `/v1/library-events` và xử lý cấu trúc lỗi JSON đã mô tả. Nếu website chạy khác origin, cần cấu hình origin được phép hoặc proxy cùng origin khi tích hợp.
- Chưa yêu cầu benchmark hiệu năng trong phạm vi PRD này.

## 10. Tiêu chí chấp nhận và kiểm thử

- **Unit test:** kiểm tra ánh xạ POST/`ADD`, PUT/`UPDATE`, các trường bắt buộc và việc gọi publisher đúng một lần với dữ liệu hợp lệ.
- **Integration test:** gửi yêu cầu hợp lệ và xác minh Kafka nhận JSON trên `library-events` với nội dung đúng.
- **Contract test:** xác minh tên trường, enum, kiểu dữ liệu và cấu trúc JSON theo schema đã thống nhất với consumer.
- **Negative test:** `libraryEventType` sai, thiếu `book`, thiếu `bookId`, `bookName`/`bookAuthor` rỗng, thiếu ID cho `UPDATE` và Kafka không sẵn sàng; xác minh mã HTTP và cấu trúc lỗi.
- Test trường hợp gửi lại hoặc xác nhận thất lạc để kiểm tra hành vi trùng lặp và giới hạn của cam kết at least once.

## 11. Rủi ro và giảm thiểu

| Rủi ro | Cách giảm thiểu |
| --- | --- |
| Schema producer và consumer khác nhau | Thống nhất schema, version hóa khi cần và chạy contract test. |
| Thông điệp trùng lặp do thử lại | Xác định khóa nhận diện sự kiện; consumer xử lý idempotent. |
| Kafka gián đoạn | Retry có backoff, timeout, circuit breaker và phản hồi lỗi rõ ràng. |
| Không rõ trạng thái sau khi mất xác nhận | Ghi log/metric theo ID tương quan và quy định cách client gửi lại. |

## 12. Quyết định cần chốt

1. **Ý nghĩa `libraryEventId`:** đây là ID của từng sự kiện hay ID của bản ghi sách? `ADD` chấp nhận ID tùy chọn do client cung cấp; cần xác định bên tạo ID và cách nhận diện sự kiện trùng lặp.
2. **Schema sách:** ngoài `bookId`, `bookName` và `bookAuthor`, có cần thêm trường nào khác không?
3. **Lỗi Kafka:** giữ `500` như nội dung trích xuất hay dùng `503` cho lỗi tạm thời? Cần thống nhất cả mã lỗi trong body.
4. **Kafka message key:** xác nhận `libraryEventId` khi có giá trị có giữ được thứ tự consumer cần, nhất là khi `ADD` không có ID.

## 13. Hiện trạng dự án

Project hiện có domain model bất biến `LibraryEvent`, `Book` và enum `LibraryEventType`, kèm ràng buộc Jakarta Bean Validation. POST `/v1/library-events` đã có controller và service thêm sách riêng, nhận `libraryEventType`, trả lại request hợp lệ mà chưa xuất bản. Controller PUT, service cập nhật và Kafka publisher là các bước sau. Unit test validation được tách sang bước riêng trong `IMPLEMENTATION_PLAN_VIE.md`. `application.yaml` đã có cấu hình kết nối Kafka, serializer cho producer và topic `library-events`; mã nguồn chưa sử dụng cấu hình topic này. `compose.yaml` chưa khai báo Kafka service. Actuator và Prometheus cũng chưa được thêm vào `pom.xml`.

PRD và ví dụ của repo mẫu dùng `/v1/library-events` và `libraryEventType`, nhưng controller và record Java hiện tại trong repo mẫu lại dùng tên khác. Project này dùng nhất quán tên đã ghi trong PRD để website sau này có một hợp đồng API rõ ràng.
