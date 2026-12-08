package com.gateway.controller;

import com.gateway.cache.ResponseCache;
import com.gateway.client.ProviderRouter;
import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/chat")
public class ChatController {

    private static final Logger logger = LoggerFactory.getLogger(ChatController.class);

    private final ProviderRouter providerRouter;
    private final ResponseCache responseCache;

    public ChatController(ProviderRouter providerRouter, ResponseCache responseCache) {
        this.providerRouter = providerRouter;
        this.responseCache = responseCache;
    }

    @PostMapping
    public ResponseEntity<ChatResponse> handleChat(@Valid @RequestBody ChatRequest request) {
        String cacheKey = request.prompt().trim().toLowerCase();
        Optional<ChatResponse> cachedResponse = responseCache.get(cacheKey);
        if (cachedResponse.isPresent()) {
            logger.info("Cache HIT");
            return ResponseEntity.ok(cachedResponse.get());
        }

        logger.info("Cache MISS");
        ChatResponse response = providerRouter.call(request);
        responseCache.put(cacheKey, response);
        return ResponseEntity.ok(response);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationExceptions(MethodArgumentNotValidException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", "prompt is required"));
    }
}
