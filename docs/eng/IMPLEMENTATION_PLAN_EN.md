# Implementation Plan — Library Events Producer

**Source:** [PRD.en.md](PRD.en.md)

**Current delivery:** Layer 1 and the validation-only POST endpoint in Layer 2. Kafka publishing is the next lesson; validation unit tests remain a separate step.

## Confirmed contract for Layer 1

- `LibraryEvent` is an immutable record with `libraryEventId`, `eventType`, and `book`.
- `Book` is an immutable record with `bookId`, `bookName`, and `bookAuthor`.
- `LibraryEventType` contains exactly `ADD` and `UPDATE`. The JSON contract uses these uppercase values.
- `eventType`, `book`, and `book.bookId` are required. `book.bookName` and `book.bookAuthor` must not be blank. Validation cascades from `LibraryEvent` to `Book`.
- For `ADD`, `libraryEventId` must be `null`; for `UPDATE`, it must be present.
- The REST API accepts `ADD` only on POST and `UPDATE` only on PUT. The POST endpoint is implemented in Layer 2; PUT remains planned.

## Layer 1 — Domain model and validation (implemented)

1. Define `Book` and `LibraryEvent` as Java records in `com.example.demo.domain`.
2. Define the `LibraryEventType` enum with `ADD` and `UPDATE`.
3. Add Jakarta Bean Validation annotations to required fields and cascade validation to `Book` with `@Valid`.
4. Add a class-level constraint for the `libraryEventId` rule, since it depends on `eventType`.
5. Compile production sources with `mvn -DskipTests compile`. Do not add validation unit tests in this layer.
6. Use the AI coding assistant to generate and update the code and plan. Commit with the exact message: `implement the domain models for book and library event with validation rules`.

**Completion condition:** The records, enum, and constraints compile; the Vietnamese and English PRDs and plans describe the same field names and rules.

## Layer 2 — POST endpoint and add service (implemented)

- Implement POST `/libraryevents` in a controller dedicated to the add flow, with a separate `AddLibraryEventService`.
- Apply `@Valid` to the `LibraryEvent` request and reject any `eventType` other than `ADD` with `400 Bad Request`.
- Return `200 OK` with the validated event during this validation-only stage. This response does not claim that the event was published or persisted.
- Keep the PUT controller and update service separate; do not add a Kafka producer in this layer.

## Layer 3 — Kafka publisher and local environment (next)

- Implement a publisher that reads the topic from `application.yaml`, serializes `LibraryEvent` as JSON, and waits for a broker acknowledgment before reporting success.
- Define timeout and retry behavior with backoff, and report publishing failures without claiming success.
- Add a usable local Kafka service to `compose.yaml` and verify connectivity.
- Connect the existing add service to the publisher and replace the validation-only POST response with the agreed broker-acknowledged response.

## Layer 4 — PUT endpoint and update service

- Implement a separate PUT controller and a dedicated update service for `UPDATE` events.
- Invoke Bean Validation with `@Valid`, accept only `UPDATE`, and require `libraryEventId` to be present.
- Have the update service call the shared Kafka publisher. Return success only after broker acknowledgment and apply the same error contract.

## Layer 5 — Validation unit tests (separate learning step)

- Use a Jakarta `Validator` to check valid `ADD` and `UPDATE` events.
- Check null `eventType`, null `book`, null `bookId`, blank `bookName` and `bookAuthor`, and invalid `libraryEventId` combinations.
- Confirm nested violations point to `book` fields and that valid records have no violations.

## Layer 6 — API, integration, and contract tests

- Test the POST controller and add service separately from the PUT controller and update service, including method-to-event mapping, validation, responses, and publisher calls.
- Verify the published JSON and topic using Kafka integration tests.
- Check the JSON contract with consumers and cover broker failures and uncertain acknowledgments.

## Decisions still required before later layers

- Define the meaning and source of `libraryEventId`, including how duplicate events are identified.
- Decide whether the book schema needs more fields and choose the Kafka message key.
- Choose the HTTP status and error code for temporary Kafka failures.
