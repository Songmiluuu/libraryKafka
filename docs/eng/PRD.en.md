# PRD — Library Events Producer

**Status:** The domain contract and validation-only POST endpoint are implemented. Kafka publishing and the PUT endpoint are future lessons. The canonical API contract follows the reference PRD.

**Source:** Compiled from lesson content provided by the user and the upstream `library-events-producer-v2/docs/1_PRD.md`; this is not a verbatim copy.

## 1. Background and purpose

The library system needs to notify downstream services when book information is added or updated. The Library Events Producer receives requests through a REST API, validates the data, and publishes JSON events to the Kafka topic `library-events`.

## 2. Goals

- Provide an API for submitting book addition (`ADD`) and book update (`UPDATE`) events.
- Publish only valid requests and return clear errors for invalid requests.
- Use a consistent JSON contract so consuming services can process the events.
- Confirm that Kafka has received a message before reporting the request as successful. Retries may produce duplicate events.

## 3. Out of scope

- A user interface.
- Book deletion events.
- Storing or managing the book catalog in the producer service.
- A dead-letter queue at this stage.
- Load testing or quantitative performance targets at this stage.

## 4. Stakeholders

| Stakeholder | Need |
| --- | --- |
| API clients and internal services | Submit events and receive results and errors that are easy to handle. |
| Kafka consuming services | Receive messages that follow the schema and identify duplicate events. |
| Platform/integration team | Configure Kafka, operate the topic, and monitor publishing failures. |

## 5. API and processing rules

POST accepts only `ADD`, and the future PUT endpoint will accept only `UPDATE`. Both methods use `/v1/library-events` and the JSON field `libraryEventType`. The POST controller and its service are separate from the planned PUT controller and service.

| Operation | Endpoint | `libraryEventType` | ID rule |
| --- | --- | --- | --- |
| Add a book (implemented) | `POST /v1/library-events` | `ADD` | `libraryEventId` may be omitted, `null`, or provided by the caller. |
| Update a book (planned) | `PUT /v1/library-events` | `UPDATE` | `libraryEventId` is required. |

1. The API accepts a `LibraryEvent` in JSON format.
2. The service validates `libraryEventType` and `libraryEventId` against the operation, and checks that `book` and its required fields are present.
3. In the current POST lesson, a valid request returns `200 OK` with the validated event. No event is published or stored, so this response confirms validation only.
4. In the future Kafka lesson, the service will serialize the event to JSON and send it to the `library-events` topic. After a Kafka broker acknowledgment, POST will return `201 Created` and PUT will return `200 OK`, each echoing the validated event. An acknowledgment **does not** mean a consumer has finished processing the event.
5. For an invalid request or a publishing failure, the service returns an error response with a message and timestamp.

## 6. Layer 1 data contract

| Field | Type | Rule |
| --- | --- | --- |
| `libraryEventId` | `long` or `null` | Optional for `ADD`; required for `UPDATE`. Its meaning and source still need confirmation. |
| `libraryEventType` | `LibraryEventType` | Required; only `ADD` or `UPDATE`, and must match the endpoint. |
| `book` | object | Required for both event types. |
| `book.bookId` | `long` | Required. |
| `book.bookName` | string | Required; must not be blank. |
| `book.bookAuthor` | string | Required; must not be blank. |
| Other book attributes | To be determined | Add them to the schema after reaching agreement with consumers. |

Layer 1 uses `@NotNull` for `libraryEventType`, `book`, and `book.bookId`; `@NotBlank` for `book.bookName` and `book.bookAuthor`; and `@Valid` for nested validation. A `LibraryEvent` constraint requires `libraryEventId` for `UPDATE`. A `libraryEventType` outside the enum is invalid during JSON-to-model conversion. The POST controller invokes Bean Validation at the API boundary.

Example payload for adding a book:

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

Example payload for updating a book:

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

## 7. Kafka contract and reliability

- Destination topic: `library-events`; message values are JSON following the data contract in section 6.
- Delivery goal: **at least once** for messages acknowledged by Kafka. The producer retries temporary failures with backoff; consumers must tolerate duplicate messages.
- When Kafka cannot acknowledge a message, the API reports an error and does not claim the request succeeded. If an acknowledgment is lost, the publishing outcome may be uncertain; the client must handle resubmission.
- A circuit breaker may be used when Kafka fails repeatedly to avoid holding requests for too long. The retry count, wait time, and circuit-breaker threshold will be chosen during technical design.
- The Kafka message key is `libraryEventId` when present, following the reference PRD. When the ID is absent, the message has no key. Confirm this behavior with consumers before implementation.

## 8. API responses and error handling

| Situation | Proposed HTTP status | Content |
| --- | --- | --- |
| Current POST request passes validation | `200 OK` | Returns the validated event; no Kafka publication is implied. |
| Kafka has acknowledged a POST message (future) | `201 Created` | Returns the published event. |
| Kafka has acknowledged a PUT message (future) | `200 OK` | Returns the published event. |
| The payload is missing a field, has an invalid `libraryEventType`, or has an invalid ID | `400 Bad Request` | Error code, clear message, and timestamp. |
| Kafka publishing fails or an unexpected system error occurs | `500 Internal Server Error` | Error code, message that does not expose internal details, and timestamp. |

Example error:

```json
{
  "code": "VALIDATION_ERROR",
  "message": "book.bookName must not be blank",
  "timestamp": "2026-12-12T09:00:00Z"
}
```

`503 Service Unavailable` may describe a temporary Kafka failure more accurately than `500`; the response status should be agreed upon before finalizing the API contract.

## 9. Technical requirements

- Spring Boot 4, Spring Web MVC, Spring for Apache Kafka, and Bean Validation.
- Java 25 is the target version in the reference PRD. `pom.xml` currently specifies Java 21; upgrading the build and JDK is a separate compatibility step before adopting Java 25 features.
- Kafka connection and topic settings must be kept outside the source code so they can vary by environment.
- A future website must send `libraryEventType` to `/v1/library-events` and handle the documented JSON error shape. If it runs on a different origin, configure an explicit allowed origin or a same-origin proxy during website integration.
- Performance benchmarking is not required within the scope of this PRD.

## 10. Acceptance criteria and testing

- **Unit tests:** Verify POST/`ADD` and PUT/`UPDATE` mapping, required fields, and that the publisher is called exactly once for valid data.
- **Integration tests:** Submit a valid request and verify that Kafka receives JSON with the correct content on `library-events`.
- **Contract tests:** Verify field names, enum values, data types, and JSON structure against the schema agreed upon with consumers.
- **Negative tests:** Cover invalid `libraryEventType`, missing `book` or `bookId`, blank `bookName`/`bookAuthor`, missing ID for `UPDATE`, and Kafka unavailability; verify HTTP status codes and error structure.
- Test resubmission or lost acknowledgments to check duplicate-event behavior and the limits of the at-least-once guarantee.

## 11. Risks and mitigations

| Risk | Mitigation |
| --- | --- |
| Producer and consumer schemas differ | Agree on a schema, version it when necessary, and run contract tests. |
| Retries produce duplicate messages | Define an event identifier; consumers process messages idempotently. |
| Kafka becomes unavailable | Use retries with backoff, timeouts, a circuit breaker, and clear error responses. |
| The outcome is unclear after a lost acknowledgment | Log and measure using a correlation ID, and define how clients should resubmit requests. |

## 12. Decisions to finalize

1. **Meaning of `libraryEventId`:** Is it the ID of an individual event or the ID of a book record? `ADD` accepts an optional caller-provided ID; determine who creates it and how duplicate events are identified.
2. **Book schema:** Are any fields needed beyond `bookId`, `bookName`, and `bookAuthor`?
3. **Kafka failures:** Keep `500` as in the extracted content or use `503` for temporary failures? Agree on the error code in the response body as well.
4. **Kafka message key:** Confirm that using `libraryEventId` when present preserves the ordering consumers need, especially when `ADD` has no ID.

## 13. Current project state

The project has immutable `LibraryEvent` and `Book` domain models and a `LibraryEventType` enum with Jakarta Bean Validation constraints. POST `/v1/library-events` now has a dedicated controller and add service, accepts `libraryEventType`, and returns the validated request without publishing it. The PUT controller, update service, and Kafka publisher are future steps. Validation unit tests are a separate step in `IMPLEMENTATION_PLAN_EN.md`. `application.yaml` contains Kafka connection settings, a producer serializer, and the `library-events` topic setting; the source code does not yet use the topic setting. `compose.yaml` does not define a Kafka service. Actuator and Prometheus have not been added to `pom.xml` either.

The reference repository's PRD and examples specify `/v1/library-events` and `libraryEventType`, while its current Java controller and record use different names. This project uses the documented names consistently so a future website has one API contract.
