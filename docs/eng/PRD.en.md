# PRD — Library Events Producer

**Status:** The domain contract and validation-only POST endpoint are implemented. Kafka publishing and the PUT endpoint are future lessons.

**Source:** Compiled from lesson content provided by the user; this is not a verbatim copy of the lesson materials.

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

POST accepts only `ADD`, and the future PUT endpoint will accept only `UPDATE`. The POST controller and its service are separate from the planned PUT controller and service.

| Operation | Endpoint | `eventType` | ID rule |
| --- | --- | --- | --- |
| Add a book (implemented) | `POST /libraryevents` | `ADD` | `libraryEventId` is `null`. |
| Update a book (planned) | `PUT /api/v1/library-events` (proposed path) | `UPDATE` | `libraryEventId` is required. |

1. The API accepts a `LibraryEvent` in JSON format.
2. The service validates `eventType` and `libraryEventId` against the operation, and checks that `book` and its required fields are present.
3. In the current POST lesson, a valid request returns `200 OK` with the validated event. No event is published or stored, so this response confirms validation only.
4. In the future Kafka lesson, the service will serialize the event to JSON and send it to the `library-events` topic. A publishing success response will follow a Kafka broker acknowledgment; this **does not** mean a consumer has finished processing the event.
5. For an invalid request or a publishing failure, the service returns an error response with a message and timestamp.

## 6. Layer 1 data contract

| Field | Type | Rule |
| --- | --- | --- |
| `libraryEventId` | `long` or `null` | `null` for `ADD`; required for `UPDATE` according to the lesson notes. Its meaning and source still need confirmation. |
| `eventType` | `LibraryEventType` | Required; only `ADD` or `UPDATE`, and must match the endpoint. |
| `book` | object | Required for both event types. |
| `book.bookId` | `long` | Required. |
| `book.bookName` | string | Required; must not be blank. |
| `book.bookAuthor` | string | Required; must not be blank. |
| Other book attributes | To be determined | Add them to the schema after reaching agreement with consumers. |

Layer 1 uses `@NotNull` for `eventType`, `book`, and `book.bookId`; `@NotBlank` for `book.bookName` and `book.bookAuthor`; and `@Valid` for nested validation. A `LibraryEvent` constraint requires `libraryEventId` to be `null` for `ADD` and present for `UPDATE`. An `eventType` outside the enum is invalid during JSON-to-model conversion. The POST controller invokes Bean Validation at the API boundary.

Example payload for adding a book:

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

Example payload for updating a book:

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

## 7. Kafka contract and reliability

- Destination topic: `library-events`; message values are JSON following the data contract in section 6.
- Delivery goal: **at least once** for messages acknowledged by Kafka. The producer retries temporary failures with backoff; consumers must tolerate duplicate messages.
- When Kafka cannot acknowledge a message, the API reports an error and does not claim the request succeeded. If an acknowledgment is lost, the publishing outcome may be uncertain; the client must handle resubmission.
- A circuit breaker may be used when Kafka fails repeatedly to avoid holding requests for too long. The retry count, wait time, and circuit-breaker threshold will be chosen during technical design.
- The schema and the choice of Kafka message key must be agreed upon with consumers before implementation.

## 8. API responses and error handling

| Situation | Proposed HTTP status | Content |
| --- | --- | --- |
| Current POST request passes validation | `200 OK` | Returns the validated event; no Kafka publication is implied. |
| Kafka has acknowledged the message | `202 Accepted` | Confirms that the event has been accepted for asynchronous processing. |
| The payload is missing a field, has an invalid `eventType`, or has an invalid ID | `400 Bad Request` | Error code, clear message, and timestamp. |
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
- Java 25 is the target version according to the lesson notes. `pom.xml` currently specifies Java 21, so the build configuration and JDK must be upgraded when implementation begins if Java 25 remains a requirement.
- Kafka connection and topic settings must be kept outside the source code so they can vary by environment.
- Performance benchmarking is not required within the scope of this PRD.

## 10. Acceptance criteria and testing

- **Unit tests:** Verify POST/`ADD` and PUT/`UPDATE` mapping, required fields, and that the publisher is called exactly once for valid data.
- **Integration tests:** Submit a valid request and verify that Kafka receives JSON with the correct content on `library-events`.
- **Contract tests:** Verify field names, enum values, data types, and JSON structure against the schema agreed upon with consumers.
- **Negative tests:** Cover invalid `eventType`, missing `book` or `bookId`, blank `bookName`/`bookAuthor`, IDs that violate the rules, and Kafka unavailability; verify HTTP status codes and error structure.
- Test resubmission or lost acknowledgments to check duplicate-event behavior and the limits of the at-least-once guarantee.

## 11. Risks and mitigations

| Risk | Mitigation |
| --- | --- |
| Producer and consumer schemas differ | Agree on a schema, version it when necessary, and run contract tests. |
| Retries produce duplicate messages | Define an event identifier; consumers process messages idempotently. |
| Kafka becomes unavailable | Use retries with backoff, timeouts, a circuit breaker, and clear error responses. |
| The outcome is unclear after a lost acknowledgment | Log and measure using a correlation ID, and define how clients should resubmit requests. |

## 12. Decisions to finalize

1. **Meaning of `libraryEventId`:** Is it the ID of an individual event or the ID of a book record? The notes say both that the ID is `null` when adding a book and that it is generated upstream. Determine who creates the ID and how duplicate events are identified.
2. **Book schema:** Are any fields needed beyond `bookId`, `bookName`, and `bookAuthor`?
3. **Kafka failures:** Keep `500` as in the extracted content or use `503` for temporary failures? Agree on the error code in the response body as well.
4. **Kafka message key:** Which field should be used to preserve the order of updates to the same book?

## 13. Current project state

The project has immutable `LibraryEvent` and `Book` domain models and a `LibraryEventType` enum with Jakarta Bean Validation constraints. POST `/libraryevents` now has a dedicated controller and add service, and returns the validated request without publishing it. The PUT controller, update service, and Kafka publisher are future steps. Validation unit tests are a separate step in `IMPLEMENTATION_PLAN_EN.md`. `application.yaml` contains Kafka connection settings, a producer serializer, and the `library-events` topic setting; the source code does not yet use the topic setting. `compose.yaml` does not define a Kafka service. Actuator and Prometheus have not been added to `pom.xml` either.
