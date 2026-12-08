package com.gateway.controller;

import com.gateway.client.LlmProvider;
import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/chat")
public class ChatController {

    private final LlmProvider llmProvider;

    public ChatController(LlmProvider llmProvider) {
        this.llmProvider = llmProvider;
    }

    @PostMapping
    public ResponseEntity<ChatResponse> handleChat(@RequestBody ChatRequest request) {
        ChatResponse response = llmProvider.call(request);
        return ResponseEntity.ok(response);
    }
}
