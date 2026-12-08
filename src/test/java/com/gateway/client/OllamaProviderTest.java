package com.gateway.client;

import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

@SpringBootTest
class OllamaProviderTest {

    @Autowired(required = false)
    private OllamaProvider springOllamaProvider;

    private MockRestServiceServer mockServer;
    private OllamaProvider ollamaProvider;

    @Test
    void testOllamaProviderBeanExists() {
        assertNotNull(springOllamaProvider, "OllamaProvider bean should exist in Spring context");
    }

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(builder).build();
        RestClient restClient = builder.baseUrl("http://localhost:11434").build();
        ollamaProvider = new OllamaProvider(restClient, "llama3.2");
    }

    @Test
    void testTimeoutTriggersException() throws Exception {
        com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress(0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] response = "{}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.getResponseBody().close();
        });
        server.start();

        try {
            int port = server.getAddress().getPort();
            RestClient.Builder builder = RestClient.builder();
            OllamaProvider slowProvider = new OllamaProvider(
                    builder,
                    "http://localhost:" + port,
                    "llama3.2",
                    java.time.Duration.ofSeconds(2),
                    java.time.Duration.ofMillis(20)
            );

            ChatRequest request = new ChatRequest("Hello Ollama", "llama3.2", 0.7, 100);
            Exception exception = assertThrows(Exception.class, () -> {
                slowProvider.call(request);
            });

            assertNotNull(exception);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void testCallMapsResponseCorrectly() {
        String jsonResponse = """
                {
                  "id": "chatcmpl-test-123",
                  "object": "chat.completion",
                  "created": 1677652288,
                  "model": "llama3.2",
                  "choices": [
                    {
                      "index": 0,
                      "message": {
                        "role": "assistant",
                        "content": "Hello from Ollama stub!"
                      },
                      "finish_reason": "stop"
                    }
                  ],
                  "usage": {
                    "prompt_tokens": 10,
                    "completion_tokens": 15,
                    "total_tokens": 25
                  }
                }
                """;

        mockServer.expect(requestTo("http://localhost:11434/v1/chat/completions"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andRespond(withSuccess(jsonResponse, MediaType.APPLICATION_JSON));

        ChatRequest request = new ChatRequest("Hello Ollama", "llama3.2", 0.7, 100);
        ChatResponse response = ollamaProvider.call(request);

        assertNotNull(response);
        assertEquals("chatcmpl-test-123", response.id());
        assertEquals("ollama", response.provider());
        assertEquals("llama3.2", response.model());
        assertEquals("Hello from Ollama stub!", response.content());
        assertEquals(10, response.promptTokens());
        assertEquals(15, response.completionTokens());
        assertEquals(25, response.totalTokens());
        assertEquals("ollama", ollamaProvider.getProviderName());

        mockServer.verify();
    }
}
