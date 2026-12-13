package com.example.demo.domain;

import com.example.demo.domain.validation.ValidLibraryEventId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

@ValidLibraryEventId
public record LibraryEvent(
        Long libraryEventId,
        @NotNull EventType eventType,
        @NotNull @Valid Book book
) {
}
