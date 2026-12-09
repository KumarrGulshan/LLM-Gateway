package com.gateway.eval;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public class EvalRunner {

    public static void main(String[] args) {
        int exitCode = runEval(args);
        System.exit(exitCode);
    }

    public static int runEval(String[] args) {
        double threshold = 70.0;
        if (args.length > 0) {
            try {
                double val = Double.parseDouble(args[0]);
                if (val <= 1.0 && val >= 0.0) {
                    threshold = val * 100.0;
                } else {
                    threshold = val;
                }
            } catch (NumberFormatException e) {
                System.err.println("Invalid threshold argument, using default 70%");
            }
        }

        String baseUrl = System.getProperty("gateway.url", System.getenv().getOrDefault("GATEWAY_URL", "http://localhost:8080"));

        ObjectMapper objectMapper = new ObjectMapper();
        File casesFile = new File("eval/cases.json");
        if (!casesFile.exists()) {
            System.err.println("eval/cases.json not found!");
            return 1;
        }

        List<EvalCase> cases;
        try {
            cases = objectMapper.readValue(casesFile, new TypeReference<List<EvalCase>>() {});
        } catch (Exception e) {
            System.err.println("Failed to parse eval/cases.json: " + e.getMessage());
            e.printStackTrace();
            return 1;
        }

        Scorer scorer = new Scorer();
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();

        List<ExecutionResult> results = new ArrayList<>();
        int passedCount = 0;
        long totalLatency = 0;
        int mockFailuresCount = 0;

        System.out.println("Running evaluation suite with " + cases.size() + " cases against " + baseUrl + " ...");

        for (EvalCase evalCase : cases) {
            ChatRequest req = new ChatRequest(evalCase.prompt(), null, null, null);
            boolean success = false;
            String responseText = "";
            String provider = "unknown";
            long latency = 0;
            String failReason = "";

            int maxAttempts = 5;
            int attempt = 0;

            while (attempt < maxAttempts && !success) {
                attempt++;
                try {
                    String requestBody = objectMapper.writeValueAsString(req);
                    HttpRequest request = HttpRequest.newBuilder()
                            .uri(URI.create(baseUrl + "/chat"))
                            .header("Content-Type", "application/json")
                            .header("X-User-Id", "eval")
                            .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                            .build();

                    long startTime = System.currentTimeMillis();
                    HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                    latency = System.currentTimeMillis() - startTime;

                    if (response.statusCode() == 429) {
                        String retryAfterHeader = response.headers().firstValue("Retry-After").orElse("1");
                        long retryAfterSec = 1;
                        try {
                            retryAfterSec = Long.parseLong(retryAfterHeader);
                        } catch (NumberFormatException ignored) {}
                        System.out.println("Rate limited (429) on case " + evalCase.id() + ". Waiting " + retryAfterSec + "s...");
                        Thread.sleep(retryAfterSec * 1000);
                        continue;
                    }

                    if (response.statusCode() == 200) {
                        ChatResponse chatResp = objectMapper.readValue(response.body(), ChatResponse.class);
                        responseText = chatResp.content();
                        provider = chatResp.provider() != null ? chatResp.provider() : "unknown";
                        success = true;
                    } else {
                        failReason = "HTTP status " + response.statusCode() + ": " + response.body();
                        success = true;
                    }
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    failReason = "Interrupted";
                    success = true;
                } catch (Exception e) {
                    failReason = "Exception: " + e.getMessage();
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                    }
                }
            }

            ScoreResult scoreResult;
            if (!failReason.isEmpty() && responseText.isEmpty()) {
                scoreResult = new ScoreResult(evalCase.id(), false, failReason);
            } else {
                scoreResult = scorer.score(responseText, evalCase);
            }

            if (provider.equalsIgnoreCase("mock")) {
                scoreResult = new ScoreResult(evalCase.id(), false, "answered by mock (fallback)");
                mockFailuresCount++;
            }

            if (scoreResult.passed()) {
                passedCount++;
            }
            totalLatency += latency;

            results.add(new ExecutionResult(evalCase.id(), scoreResult.passed(), latency, provider, scoreResult.reason()));
        }

        int totalCases = cases.size();
        double passRate = totalCases > 0 ? (double) passedCount / totalCases * 100.0 : 0.0;
        double avgLatency = totalCases > 0 ? (double) totalLatency / totalCases : 0.0;

        StringBuilder sb = new StringBuilder();
        sb.append("# Gateway Evaluation Report\n\n");
        sb.append("| ID | Pass/Fail | Latency (ms) | Provider | Reason |\n");
        sb.append("|---|---|---|---|---|\n");
        for (ExecutionResult r : results) {
            sb.append(String.format("| %s | %s | %d | %s | %s |\n",
                    r.id,
                    r.passed ? "PASS" : "FAIL",
                    r.latency,
                    r.provider,
                    r.reason.replace("|", "\\|")
            ));
        }
        sb.append("\n");
        String summaryLine = String.format("Summary: Pass Rate: %.1f%% (%d/%d), Average Latency: %.1f ms, Mock Failures: %d / %d",
                passRate, passedCount, totalCases, avgLatency, mockFailuresCount, totalCases);
        sb.append(summaryLine).append("\n");

        System.out.println("\n--- Evaluation Results Table ---");
        System.out.println("| ID | Pass/Fail | Latency (ms) | Provider |");
        System.out.println("|---|---|---|---|");
        for (ExecutionResult r : results) {
            System.out.printf("| %s | %s | %d | %s |\n", r.id, r.passed ? "PASS" : "FAIL", r.latency, r.provider);
        }
        System.out.println("\n" + summaryLine);

        try {
            Files.createDirectories(Path.of("eval"));
            Files.writeString(Path.of("eval/results.md"), sb.toString());
            System.out.println("Report written to eval/results.md");
        } catch (Exception e) {
            System.err.println("Failed to write eval/results.md: " + e.getMessage());
        }

        if (passRate < threshold) {
            System.err.printf("Evaluation failed! Pass rate %.1f%% is below threshold %.1f%%\n", passRate, threshold);
            return 1;
        } else {
            System.out.printf("Evaluation passed! Pass rate %.1f%% meets threshold %.1f%%\n", passRate, threshold);
            return 0;
        }
    }

    private static class ExecutionResult {
        String id;
        boolean passed;
        long latency;
        String provider;
        String reason;

        ExecutionResult(String id, boolean passed, long latency, String provider, String reason) {
            this.id = id;
            this.passed = passed;
            this.latency = latency;
            this.provider = provider;
            this.reason = reason;
        }
    }
}
