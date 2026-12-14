package com.example.demo.service.add;

import com.example.demo.domain.LibraryEvent;
import com.example.demo.domain.LibraryEventType;
import org.springframework.stereotype.Service;

@Service
public class AddLibraryEventService {
    public LibraryEvent validateAddEvent(LibraryEvent event) {
        if (event.libraryEventType() != LibraryEventType.ADD) {
            throw new InvalidLibraryEventTypeException("libraryEventType must be ADD for POST /v1/library-events");
        }

        return event;
    }
}
