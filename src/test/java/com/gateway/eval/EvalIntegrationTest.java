package com.gateway.eval;

import com.gateway.GatewayApplication;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(
    classes = GatewayApplication.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "spring.datasource.url=jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "gateway.ratelimit.max-requests=100"
    }
)
class EvalIntegrationTest {

    private static HttpServer ollamaServer;

    @DynamicPropertySource
    static void configureOllamaUrl(DynamicPropertyRegistry registry) throws IOException {
        ollamaServer = HttpServer.create(new InetSocketAddress(0), 0);
        int ollamaPort = ollamaServer.getAddress().getPort();
        registry.add("gateway.provider.ollama.base-url", () -> "http://localhost:" + ollamaPort);

        ollamaServer.createContext("/v1/chat/completions", exchange -> {
            byte[] reqBytes = exchange.getRequestBody().readAllBytes();
            String reqBody = new String(reqBytes, StandardCharsets.UTF_8);

            String content = "Paris";
            if (reqBody.contains("2 + 2")) content = "The answer is 4.";
            else if (reqBody.contains("primary colors")) content = "red and blue";
            else if (reqBody.contains("chemical symbol for water")) content = "H2O";
            else if (reqBody.contains("clear daytime sky")) content = "blue";
            else if (reqBody.contains("single digit number")) content = "5";
            else if (reqBody.contains("Say hello")) content = "Hello world!";
            else if (reqBody.contains("planet do humans live on")) content = "Earth";
            else if (reqBody.contains("boiling point of water")) content = "100";
            else if (reqBody.contains("mammal capable of flight")) content = "bat";
            else if (reqBody.contains("capital of Japan")) content = "Tokyo";
            else if (reqBody.contains("5 multiplied by 5")) content = "25";
            else if (reqBody.contains("major oceans")) content = "Pacific and Atlantic";
            else if (reqBody.contains("square root of 9")) content = "3";
            else if (reqBody.contains("day of the week comes after")) content = "Tuesday";
            else if (reqBody.contains("greeting expression")) content = "welcome";
            else if (reqBody.contains("official currency of the United States")) content = "dollar";
            else if (reqBody.contains("starting with the second letter")) content = "banana";
            else if (reqBody.contains("standard week")) content = "7";
            else if (reqBody.contains("freezing point of water")) content = "0";
            else if (reqBody.contains("twelve and eight")) content = "60";
            else if (reqBody.contains("three fruits")) content = "apple, banana, cherry";
            else if (reqBody.contains("ninety-nine divided by nine")) content = "11";
            else if (reqBody.contains("three bullet points")) content = "- First point, Second point, Third point";
            else if (reqBody.contains("reverse spelling")) content = "detsuahxe";

            String jsonResponse = String.format("""
                {
                  "id": "chatcmpl-mock",
                  "object": "chat.completion",
                  "created": 1677652288,
                  "model": "llama3.2",
                  "choices": [
                    {
                      "index": 0,
                      "message": {
                        "role": "assistant",
                        "content": "%s"
                      },
                      "finish_reason": "stop"
                    }
                  ],
                  "usage": {
                    "prompt_tokens": 10,
                    "completion_tokens": 10,
                    "total_tokens": 20
                  }
                }
                """, content);

            byte[] respBytes = jsonResponse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, respBytes.length);
            exchange.getResponseBody().write(respBytes);
            exchange.getResponseBody().close();
        });
        ollamaServer.start();
    }

    @AfterAll
    static void stopOllamaMock() {
        if (ollamaServer != null) {
            ollamaServer.stop(0);
        }
    }

    @LocalServerPort
    private int port;

    @Test
    void runEvalSuiteAgainstLiveApp() {
        System.setProperty("gateway.url", "http://localhost:" + port);
        int exitCode = EvalRunner.runEval(new String[]{"70"});
        assertEquals(0, exitCode, "Eval suite pass rate was below threshold or execution failed");
    }
}
