package com.example.demo.domain.validation;

import com.example.demo.domain.LibraryEvent;
import com.example.demo.domain.LibraryEventType;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public final class LibraryEventIdValidator implements ConstraintValidator<ValidLibraryEventId, LibraryEvent> {
    @Override
    public boolean isValid(LibraryEvent event, ConstraintValidatorContext context) {
        if (event == null || event.eventType() == null) {
            return true;
        }

        boolean valid = switch (event.eventType()) {
            case ADD -> event.libraryEventId() == null;
            case UPDATE -> event.libraryEventId() != null;
        };
        if (valid) {
            return true;
        }

        context.disableDefaultConstraintViolation();
        String message = event.eventType() == LibraryEventType.ADD
                ? "must be null for ADD"
                : "is required for UPDATE";
        context.buildConstraintViolationWithTemplate(message)
                .addPropertyNode("libraryEventId")
                .addConstraintViolation();
        return false;
    }
}
