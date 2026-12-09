# LLM Gateway

An enterprise-grade LLM Gateway built with Spring Boot 3 that provides centralized management, request routing, failover/fallback handling, response caching, rate limiting, token usage tracking, cost estimation, database auditing, and an automated evaluation test runner.

---

## Project Summary

The **LLM Gateway** acts as a single proxy interface between client applications and large language model (LLM) providers. Key features include:
- **Unified Chat API**: Standardized request and response formats (`[`ChatRequest.java`](src/main/java/com/gateway/model/dto/ChatRequest.java:5)`, `[`ChatResponse.java`](src/main/java/com/gateway/model/dto/ChatResponse.java:3)`) abstracting underlying provider APIs.
- **Provider Routing & Failover**: [`ProviderRouter.java`](src/main/java/com/gateway/client/ProviderRouter.java:14) iterates through configured LLM providers (`[`OllamaProvider.java`](src/main/java/com/gateway/client/OllamaProvider.java:18)`, `[`MockLlmProvider.java`](src/main/java/com/gateway/client/MockLlmProvider.java:10)`, `[`FlakyMockLlmProvider.java`](src/main/java/com/gateway/client/FlakyMockLlmProvider.java:14)`) in order of priority, gracefully failing over if a primary provider fails.
- **In-Memory Caching**: High-performance response caching powered by Caffeine (`[`ResponseCache.java`](src/main/java/com/gateway/cache/ResponseCache.java:13)`) to reduce latency and save tokens.
- **Rate Limiting**: Sliding-window rate limiter (`[`RateLimiter.java`](src/main/java/com/gateway/ratelimit/RateLimiter.java:14)`) enforcing requests-per-minute quotas per user header (`X-User-Id`).
- **Usage Auditing & Cost Calculation**: Calculates estimated cost (`[`PricingService.java`](src/main/java/com/gateway/service/PricingService.java:8)`) and persists audit records (`[`UsageRecord.java`](src/main/java/com/gateway/model/entity/UsageRecord.java:10)`) to MySQL via Spring Data JPA (`[`UsageRecordRepository.java`](src/main/java/com/gateway/repository/UsageRecordRepository.java:8)`).
- **Evaluation Suite**: Automated test runner (`[`EvalRunner.java`](src/main/java/com/gateway/eval/EvalRunner.java:19)`) and assertions scorer (`[`Scorer.java`](src/main/java/com/gateway/eval/Scorer.java:6)`) evaluating gateway outputs against structured test cases (`eval/cases.json`).

---

## Request Flow Diagram

```text
Client Request (POST /chat)
       │
       ▼
[`ChatController.handleChat()`](src/main/java/com/gateway/controller/ChatController.java:54)
       │
       ├──► [`RateLimiter.check()`](src/main/java/com/gateway/ratelimit/RateLimiter.java:35) ──(Exceeded)──► HTTP 429 Too Many Requests
       │
       ├──► [`ResponseCache.get()`](src/main/java/com/gateway/cache/ResponseCache.java:27) ──(Hit)──► Return Cached Response (Cost = 0)
       │
       └──► (Miss)
             │
             ▼
     [`ProviderRouter.call()`](src/main/java/com/gateway/client/ProviderRouter.java:26)
             │
             ├──► Try Primary Provider ([`OllamaProvider.call()`](src/main/java/com/gateway/client/OllamaProvider.java:46))
             │      └── (Failure/Exception) ──► Catch & Fallback
             │
             ├──► Try Secondary Provider ([`MockLlmProvider.call()`](src/main/java/com/gateway/client/MockLlmProvider.java:13))
             │      └── Success ──► Return [`ChatResponse`](src/main/java/com/gateway/model/dto/ChatResponse.java:3)
             │
             ▼
     [`ResponseCache.put()`](src/main/java/com/gateway/cache/ResponseCache.java:31) (if non-mock)
             │
             ▼
     [`PricingService.calculateCost()`](src/main/java/com/gateway/service/PricingService.java:22)
             │
             ▼
     [`UsageRecordRepository.save()`](src/main/java/com/gateway/repository/UsageRecordRepository.java:8) (Audit MySQL)
             │
             ▼
     HTTP 200 OK ([`ChatResponse`](src/main/java/com/gateway/model/dto/ChatResponse.java:3))
```

---

## File-by-File Breakdown

### Core & Configuration
- [`GatewayApplication.java`](src/main/java/com/gateway/GatewayApplication.java:1)
  - **What it does**: Bootstraps the Spring Boot 3 application.
  - **How**: Annotated with [`@SpringBootApplication`](src/main/java/com/gateway/GatewayApplication.java:9), it launches the embedded Tomcat server and defines a UTC [`Clock`](src/main/java/com/gateway/GatewayApplication.java:15) bean for time-dependent components like rate limiting.
- [`application.yml`](src/main/resources/application.yml:1)
  - **What it does**: Configuration file for server port, MySQL datasource, JPA settings, cache properties, rate limiters, pricing models, and Ollama provider options.
  - **How**: Read by Spring Boot `@Value` and `@ConfigurationProperties` annotations across services and components.

### Caching
- [`ResponseCache.java`](src/main/java/com/gateway/cache/ResponseCache.java:13)
  - **What it does**: In-memory response cache preventing redundant LLM calls.
  - **How**: Wraps a Caffeine cache configured with maximum size (`max-size`) and expiration time (`expire-minutes`) from [`application.yml`](src/main/resources/application.yml:1). Caches responses unless generated by mock providers.

### LLM Clients & Routing
- [`LlmProvider.java`](src/main/java/com/gateway/client/LlmProvider.java:6)
  - **What it does**: Common interface for all LLM provider integrations.
  - **How**: Declares methods [`call(ChatRequest request)`](src/main/java/com/gateway/client/LlmProvider.java:7) and [`getProviderName()`](src/main/java/com/gateway/client/LlmProvider.java:8).
- [`MockLlmProvider.java`](src/main/java/com/gateway/client/MockLlmProvider.java:10)
  - **What it does**: Fallback mock LLM provider for testing and offline development.
  - **How**: Implements [`LlmProvider`](src/main/java/com/gateway/client/LlmProvider.java:6) with `@Order(2)`, returning a deterministic mock reply and token count.
- [`FlakyMockLlmProvider.java`](src/main/java/com/gateway/client/FlakyMockLlmProvider.java:14)
  - **What it does**: Simulates intermittent failures for testing resilience and fallback routing.
  - **How**: Conditionally throws an exception based on a failure supplier function (defaulting to 50% random failure rate) when active under the `demo` profile.
- [`OllamaProvider.java`](src/main/java/com/gateway/client/OllamaProvider.java:18)
  - **What it does**: Integrates with local or remote Ollama LLM instances via OpenAI-compatible API (`/v1/chat/completions`).
  - **How**: Uses Spring `RestClient` with configured timeouts to send `OllamaRequest` payloads and map responses to standard [`ChatResponse`](src/main/java/com/gateway/model/dto/ChatResponse.java:3).
- [`ProviderRouter.java`](src/main/java/com/gateway/client/ProviderRouter.java:14)
  - **What it does**: Implements fallback routing across multiple configured LLM providers.
  - **How**: Implements [`LlmProvider`](src/main/java/com/gateway/client/LlmProvider.java:6) by iterating through sorted provider beans, attempting calls in order, catching exceptions, and failing over to the next provider.

### Controllers & Endpoints
- [`ChatController.java`](src/main/java/com/gateway/controller/ChatController.java:29)
  - **What it does**: Exposes the main `/chat` REST endpoint.
  - **How**: Validates requests (`[`ChatRequest.java`](src/main/java/com/gateway/model/dto/ChatRequest.java:5)`), checks rate limits via [`RateLimiter`](src/main/java/com/gateway/ratelimit/RateLimiter.java:14), queries [`ResponseCache`](src/main/java/com/gateway/cache/ResponseCache.java:13), invokes [`ProviderRouter`](src/main/java/com/gateway/client/ProviderRouter.java:14), calculates cost (`[`PricingService`](src/main/java/com/gateway/service/PricingService.java:8)`), logs usage (`[`UsageRecordRepository`](src/main/java/com/gateway/repository/UsageRecordRepository.java:8)`), and returns [`ChatResponse`](src/main/java/com/gateway/model/dto/ChatResponse.java:3).
- [`UsageController.java`](src/main/java/com/gateway/controller/UsageController.java:13)
  - **What it does**: Exposes the `/usage/summary` REST endpoint.
  - **How**: Queries all stored usage records from [`UsageRecordRepository`](src/main/java/com/gateway/repository/UsageRecordRepository.java:8) and aggregates total requests, cache hit rates, token savings, total cost, and average latencies into an [`UsageSummaryResponse`](src/main/java/com/gateway/model/dto/UsageSummaryResponse.java:3).

### Rate Limiting
- [`RateLimiter.java`](src/main/java/com/gateway/ratelimit/RateLimiter.java:14)
  - **What it does**: Enforces sliding-window rate limits per user ID.
  - **How**: Maintains per-user request counts in a concurrent map grouped by time windows, returning a [`RateLimitResult`](src/main/java/com/gateway/ratelimit/RateLimitResult.java:3) indicating whether the request is allowed and retry-after seconds.
- [`RateLimitResult.java`](src/main/java/com/gateway/ratelimit/RateLimitResult.java:3)
  - **What it does**: DTO holding rate limit check outcomes (`allowed` and `retryAfterSeconds`).
  - **How**: Immutable class returned by [`RateLimiter.check()`](src/main/java/com/gateway/ratelimit/RateLimiter.java:35).

### Models & DTOs
- [`ChatRequest.java`](src/main/java/com/gateway/model/dto/ChatRequest.java:5)
  - **What it does**: DTO representing incoming chat prompt payloads and generation parameters.
  - **How**: Record with Jakarta validation annotations (`@NotBlank` on prompt).
- [`ChatResponse.java`](src/main/java/com/gateway/model/dto/ChatResponse.java:3)
  - **What it does**: DTO representing standardized chat outputs returned to clients.
  - **How**: Immutable record containing response ID, provider name, model name, content text, and token counts.
- [`UsageSummaryResponse.java`](src/main/java/com/gateway/model/dto/UsageSummaryResponse.java:3)
  - **What it does**: DTO summarizing gateway usage metrics.
  - **How**: Record holding total requests, cache hit rate, token counts, costs, and latencies.
- [`UsageRecord.java`](src/main/java/com/gateway/model/entity/UsageRecord.java:10)
  - **What it does**: JPA Entity mapping audit logs to MySQL table `usage_records`.
  - **How**: Stores timestamp, user ID, provider, model, token metrics, latency, cache hit status, and calculated cost.

### Persistence & Services
- [`UsageRecordRepository.java`](src/main/java/com/gateway/repository/UsageRecordRepository.java:8)
  - **What it does**: Spring Data JPA repository for persisting and querying [`UsageRecord`](src/main/java/com/gateway/model/entity/UsageRecord.java:10).
  - **How**: Extends `JpaRepository<UsageRecord, Long>`.
- [`PricingService.java`](src/main/java/com/gateway/service/PricingService.java:8)
  - **What it does**: Calculates estimated monetary costs for LLM completions based on token consumption.
  - **How**: Bound via `@ConfigurationProperties` to model pricing rates in [`application.yml`](src/main/resources/application.yml:1).

### Evaluation Suite
- [`EvalCase.java`](src/main/java/com/gateway/eval/EvalCase.java:5)
  - **What it does**: Record representing an individual evaluation test case loaded from `eval/cases.json`.
  - **How**: Holds test ID, prompt, check type (`contains`, `containsAll`, `regex`, `maxWords`), and expected evaluation criteria.
- [`EvalRunner.java`](src/main/java/com/gateway/eval/EvalRunner.java:19)
  - **What it does**: Executable main class running automated evaluation test suites against the gateway.
  - **How**: Sends requests to `/chat`, evaluates responses using [`Scorer`](src/main/java/com/gateway/eval/Scorer.java:6), computes pass rates and latency statistics, and outputs a Markdown report to `eval/results.md`.
- [`Scorer.java`](src/main/java/com/gateway/eval/Scorer.java:6)
  - **What it does**: Evaluates LLM response content against test case expectations.
  - **How**: Implements rule checks (`contains`, `containsAll`, `regex`, `maxWords`) returning a [`ScoreResult`](src/main/java/com/gateway/eval/ScoreResult.java:3).
- [`ScoreResult.java`](src/main/java/com/gateway/eval/ScoreResult.java:3)
  - **What it does**: Record representing the score outcome of an evaluation test case.
  - **How**: Holds test ID, pass/fail boolean flag, and descriptive reason.

---

## How to Run This Gateway

### Prerequisites
- Java 21+
- Maven 3.8+
- MySQL Server (or configured datasource)

### 1. Configure Environment Variables
Set the database password environment variable required by [`application.yml`](src/main/resources/application.yml:10):
```bash
export DB_PASSWORD=your_mysql_password
```

### 2. Build the Project
Compile and package the application using Maven:
```bash
mvn clean install
```

### 3. Run the Gateway Application
Start the Spring Boot server:
```bash
mvn spring-boot:run
```
The gateway will start on port `8080`.

### 4. Test API Endpoints

#### Send a Chat Request
```bash
curl -X POST http://localhost:8080/chat \
  -H "Content-Type: application/json" \
  -H "X-User-Id: user-123" \
  -d '{
    "prompt": "Hello, explain quantum computing in brief.",
    "model": "llama3.2",
    "temperature": 0.7
  }'
```

#### Get Usage Summary
```bash
curl -X GET http://localhost:8080/usage/summary
```

### 5. Verify the Gateway
Run `./scripts/check.sh` to verify the gateway.

### 6. Run Automated Tests and Evaluations
Run unit and integration tests:
```bash
mvn test
```

Run the evaluation runner suite against a running gateway:
```bash
mvn exec:java -Dexec.mainClass="com.gateway.eval.EvalRunner"
```
Evaluation reports are generated at `eval/results.md`.
