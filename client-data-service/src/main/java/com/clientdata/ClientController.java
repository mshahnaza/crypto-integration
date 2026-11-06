package com.clientdata;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** {@code GET /clients/{id}}: 200 with the profile, 404 if the client is unknown. */
@RestController
class ClientController {

    private final ClientDirectory directory;

    ClientController(ClientDirectory directory) {
        this.directory = directory;
    }

    @GetMapping("/clients/{id}")
    ResponseEntity<ClientProfile> client(@PathVariable String id) {
        return ResponseEntity.of(directory.find(id));
    }
}
