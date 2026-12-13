package com.example.demo.domain.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = LibraryEventIdValidator.class)
public @interface ValidLibraryEventId {
    String message() default "libraryEventId must be null for ADD and present for UPDATE";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
