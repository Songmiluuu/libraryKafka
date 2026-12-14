package com.example.demo.service.add;

import com.example.demo.domain.LibraryEvent;
import com.example.demo.domain.LibraryEventType;
import org.springframework.stereotype.Service;

@Service
public class AddLibraryEventService {
    public LibraryEvent validateAddEvent(LibraryEvent event) {
        if (event.eventType() != LibraryEventType.ADD) {
            throw new InvalidLibraryEventTypeException("eventType must be ADD for POST /libraryevents");
        }

        return event;
    }
}
