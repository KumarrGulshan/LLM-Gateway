# LLM Gateway Design Specification

## Folder Tree
```text
src/
└── main/
    ├── java/
    │   └── com/
    │       └── gateway/
    │           ├── GatewayApplication.java
    │           ├── config/
    │           │   └── GatewayConfig.java
    │           ├── controller/
    │           │   └── ChatController.java
    │           ├── service/
    │           │   ├── ChatService.java
    │           │   ├── FallbackRouterService.java
    │           │   └── AuditService.java
    │           ├── client/
    │           │   ├── LlmProvider.java
    │           │   ├── OpenAiProviderClient.java
    │           │   └── AnthropicProviderClient.java
    │           ├── model/
    │           │   ├── dto/
    │           │   │   ├── ChatRequest.java
    │           │   │   └── ChatResponse.java
    │           │   └── entity/
    │           │       └── AuditLogEntity.java
    │           ├── repository/
    │           │   └── AuditLogRepository.java
    │           └── exception/
    │               └── GatewayException.java
    └── resources/
        └── application.yml
```

## Class & Interface Purposes

- [`GatewayApplication.java`](src/main/java/com/gateway/GatewayApplication.java) - Entry point bootstrapping the Spring Boot 3 application.
- [`GatewayConfig.java`](src/main/java/com/gateway/config/GatewayConfig.java) - Defines bean configurations for WebClient, RestClient, and resilience properties.
- [`ChatController.java`](src/main/java/com/gateway/controller/ChatController.java) - Exposes the single [`ChatController.public ResponseEntity<ChatResponse> handleChat(ChatRequest request)`](src/main/java/com/gateway/controller/ChatController.java:15) endpoint.
- [`ChatService.java`](src/main/java/com/gateway/service/ChatService.java) - Interface orchestrating chat request validation, routing, fallback execution, and auditing.
- [`FallbackRouterService.java`](src/main/java/com/gateway/service/FallbackRouterService.java) - Implements the routing and fallback mechanism between primary and secondary LLM providers.
- [`AuditService.java`](src/main/java/com/gateway/service/AuditService.java) - Asynchronously logs request/response metadata and token usage to MySQL.
- [`LlmProvider.java`](src/main/java/com/gateway/client/LlmProvider.java) - Common interface defining standard methods for all LLM provider integrations.
- [`OpenAiProviderClient.java`](src/main/java/com/gateway/client/OpenAiProviderClient.java) - Adapter implementing [`LlmProvider.public ChatResponse call(ChatRequest request)`](src/main/java/com/gateway/client/LlmProvider.java:10) for OpenAI API.
- [`AnthropicProviderClient.java`](src/main/java/com/gateway/client/AnthropicProviderClient.java) - Adapter implementing [`LlmProvider.public ChatResponse call(ChatRequest request)`](src/main/java/com/gateway/client/LlmProvider.java:10) for Anthropic API.
- [`ChatRequest.java`](src/main/java/com/gateway/model/dto/ChatRequest.java) - Record representing incoming chat prompt payload and configuration parameters.
- [`ChatResponse.java`](src/main/java/com/gateway/model/dto/ChatResponse.java) - Record representing standardized chat output returned to clients.
- [`AuditLogEntity.java`](src/main/java/com/gateway/model/entity/AuditLogEntity.java) - JPA Entity mapping chat audit records to the MySQL database.
- [`AuditLogRepository.java`](src/main/java/com/gateway/repository/AuditLogRepository.java) - Spring Data JPA repository for persisting [`AuditLogEntity.java`](src/main/java/com/gateway/model/entity/AuditLogEntity.java) records.
- [`GatewayException.java`](src/main/java/com/gateway/exception/GatewayException.java) - Custom runtime exception hierarchy for gateway-specific error handling.

## 3 Risks

1. **Latency Amplification on Fallback**: If the primary provider experiences a timeout or rate-limiting error, waiting for its failure threshold before invoking the fallback provider can significantly increase end-to-end response latency for end users.
2. **Provider Payload Normalization Inconsistencies**: Different LLM providers (e.g., OpenAI vs. Anthropic) use vastly different JSON schemas, parameter names (like `max_tokens` vs `max_tokens_to_sample`), and response structures, making a unified abstract [`ChatResponse.java`](src/main/java/com/gateway/model/dto/ChatResponse.java) contract fragile during format updates.
3. **Database Connection Bottleneck under High Concurrency**: Synchronously or asynchronously logging every chat transaction payload and metadata to MySQL [`AuditLogEntity.java`](src/main/java/com/gateway/model/entity/AuditLogEntity.java) under heavy traffic can exhaust connection pools and degrade gateway throughput unless buffered or batched properly.
