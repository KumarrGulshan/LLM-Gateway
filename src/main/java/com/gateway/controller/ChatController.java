package com.gateway.controller;

import com.gateway.client.ProviderRouter;
import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/chat")
public class ChatController {

    private final ProviderRouter providerRouter;

    public ChatController(ProviderRouter providerRouter) {
        this.providerRouter = providerRouter;
    }

    @PostMapping
    public ResponseEntity<ChatResponse> handleChat(@Valid @RequestBody ChatRequest request) {
        ChatResponse response = providerRouter.call(request);
        return ResponseEntity.ok(response);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationExceptions(MethodArgumentNotValidException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", "prompt is required"));
    }
}
