package com.example.demo.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record Book(
        @NotNull Long bookId,
        @NotBlank String bookName,
        @NotBlank String bookAuthor
) {
}
