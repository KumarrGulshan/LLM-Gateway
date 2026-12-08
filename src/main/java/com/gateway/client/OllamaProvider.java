package com.gateway.client;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;

@Component
@Order(1)
public class OllamaProvider implements LlmProvider {

    private final RestClient restClient;
    private final String defaultModel;

    @Autowired
    public OllamaProvider(
            RestClient.Builder restClientBuilder,
            @Value("${gateway.provider.ollama.base-url:http://localhost:11434}") String baseUrl,
            @Value("${gateway.provider.ollama.model:llama3.2}") String defaultModel,
            @Value("${gateway.provider.ollama.connect-timeout:2s}") Duration connectTimeout,
            @Value("${gateway.provider.ollama.read-timeout:30s}") Duration readTimeout) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeout);
        requestFactory.setReadTimeout(readTimeout);
        this.restClient = restClientBuilder
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
        this.defaultModel = defaultModel;
    }

    public OllamaProvider(RestClient restClient, String defaultModel) {
        this.restClient = restClient;
        this.defaultModel = defaultModel;
    }

    @Override
    public ChatResponse call(ChatRequest request) {
        String prompt = request != null && request.prompt() != null ? request.prompt() : "";
        String modelToUse = request != null && request.model() != null && !request.model().isBlank()
                ? request.model()
                : defaultModel;

        OllamaRequest ollamaRequest = new OllamaRequest(
                modelToUse,
                List.of(new OllamaRequest.Message("user", prompt))
        );

        OllamaResponse response = restClient.post()
                .uri("/v1/chat/completions")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(ollamaRequest)
                .retrieve()
                .body(OllamaResponse.class);

        if (response == null) {
            throw new RuntimeException("Received null response from Ollama");
        }

        String content = "";
        if (response.choices() != null && !response.choices().isEmpty()
                && response.choices().get(0).message() != null) {
            content = response.choices().get(0).message().content();
        }

        long promptTokens = 0;
        long completionTokens = 0;
        long totalTokens = 0;
        if (response.usage() != null) {
            promptTokens = response.usage().promptTokens();
            completionTokens = response.usage().completionTokens();
            totalTokens = response.usage().totalTokens();
        }

        String responseModel = response.model() != null ? response.model() : modelToUse;
        String responseId = response.id() != null ? response.id() : "ollama-" + System.currentTimeMillis();

        return new ChatResponse(
                responseId,
                getProviderName(),
                responseModel,
                content,
                promptTokens,
                completionTokens,
                totalTokens
        );
    }

    @Override
    public String getProviderName() {
        return "ollama";
    }

    public record OllamaRequest(
            String model,
            List<Message> messages
    ) {
        public record Message(
                String role,
                String content
        ) {}
    }

    public record OllamaResponse(
            String id,
            String model,
            List<Choice> choices,
            Usage usage
    ) {
        public record Choice(
                int index,
                ResponseMessage message,
                @JsonProperty("finish_reason") String finishReason
        ) {}

        public record ResponseMessage(
                String role,
                String content
        ) {}

        public record Usage(
                @JsonProperty("prompt_tokens") long promptTokens,
                @JsonProperty("completion_tokens") long completionTokens,
                @JsonProperty("total_tokens") long totalTokens
        ) {}
    }
}
