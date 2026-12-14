package com.example.demo.domain.validation;

import com.example.demo.domain.LibraryEvent;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public final class LibraryEventIdValidator implements ConstraintValidator<ValidLibraryEventId, LibraryEvent> {
    @Override
    public boolean isValid(LibraryEvent event, ConstraintValidatorContext context) {
        if (event == null || event.libraryEventType() == null) {
            return true;
        }

        boolean valid = switch (event.libraryEventType()) {
            case ADD -> true;
            case UPDATE -> event.libraryEventId() != null;
        };
        if (valid) {
            return true;
        }

        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate("is required for UPDATE")
                .addPropertyNode("libraryEventId")
                .addConstraintViolation();
        return false;
    }
}
