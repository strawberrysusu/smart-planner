package com.planner.auth;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice(assignableTypes = { GoogleAuthController.class, VocaAuthController.class })
class AuthStatusAdvice {
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<MessageResponse> error(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(new MessageResponse(error.getReason()));
    }
}
