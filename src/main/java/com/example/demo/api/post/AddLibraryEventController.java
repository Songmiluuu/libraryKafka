package com.example.demo.api.post;

import com.example.demo.domain.LibraryEvent;
import com.example.demo.service.add.AddLibraryEventService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AddLibraryEventController {
    private final AddLibraryEventService addLibraryEventService;

    public AddLibraryEventController(AddLibraryEventService addLibraryEventService) {
        this.addLibraryEventService = addLibraryEventService;
    }

    @PostMapping("/v1/library-events")
    public ResponseEntity<LibraryEvent> addLibraryEvent(@Valid @RequestBody LibraryEvent event) {
        return ResponseEntity.ok(addLibraryEventService.validateAddEvent(event));
    }
}
