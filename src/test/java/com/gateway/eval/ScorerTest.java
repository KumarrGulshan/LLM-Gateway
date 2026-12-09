package com.gateway.eval;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ScorerTest {

    private final Scorer scorer = new Scorer();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void testContainsPass() {
        EvalCase evalCase = new EvalCase("1", "What is capital of France?", "contains", objectMapper.valueToTree("Paris"));
        ScoreResult result = scorer.score("The capital of France is Paris.", evalCase);
        assertTrue(result.passed());
    }

    @Test
    void testContainsFail() {
        EvalCase evalCase = new EvalCase("1", "What is capital of France?", "contains", objectMapper.valueToTree("Berlin"));
        ScoreResult result = scorer.score("The capital of France is Paris.", evalCase);
        assertFalse(result.passed());
    }

    @Test
    void testContainsAllPass() {
        ArrayNode expected = objectMapper.createArrayNode().add("red").add("blue");
        EvalCase evalCase = new EvalCase("2", "Primary colors", "containsAll", expected);
        ScoreResult result = scorer.score("Colors include red and blue.", evalCase);
        assertTrue(result.passed());
    }

    @Test
    void testContainsAllFail() {
        ArrayNode expected = objectMapper.createArrayNode().add("red").add("green");
        EvalCase evalCase = new EvalCase("2", "Primary colors", "containsAll", expected);
        ScoreResult result = scorer.score("Colors include red and blue.", evalCase);
        assertFalse(result.passed());
    }

    @Test
    void testRegexPass() {
        EvalCase evalCase = new EvalCase("3", "Number", "regex", objectMapper.valueToTree("\\d+"));
        ScoreResult result = scorer.score("The answer is 42.", evalCase);
        assertTrue(result.passed());
    }

    @Test
    void testRegexFail() {
        EvalCase evalCase = new EvalCase("3", "Number", "regex", objectMapper.valueToTree("^\\d+$"));
        ScoreResult result = scorer.score("The answer is 42 words long.", evalCase);
        assertFalse(result.passed());
    }

    @Test
    void testMaxWordsPass() {
        EvalCase evalCase = new EvalCase("4", "Short", "maxWords", objectMapper.valueToTree(5));
        ScoreResult result = scorer.score("One two three", evalCase);
        assertTrue(result.passed());
    }

    @Test
    void testMaxWordsFail() {
        EvalCase evalCase = new EvalCase("4", "Short", "maxWords", objectMapper.valueToTree(2));
        ScoreResult result = scorer.score("One two three four", evalCase);
        assertFalse(result.passed());
    }

    @Test
    void testNegativeContains() {
        EvalCase evalCase = new EvalCase("neg-1", "What is the capital?", "contains", objectMapper.valueToTree("Madrid"));
        ScoreResult result = scorer.score("The capital is Paris.", evalCase);
        assertFalse(result.passed());
    }

    @Test
    void testNegativeContainsAll() {
        ArrayNode expected = objectMapper.createArrayNode().add("apple").add("orange");
        EvalCase evalCase = new EvalCase("neg-2", "List fruits", "containsAll", expected);
        ScoreResult result = scorer.score("I like apples and bananas.", evalCase);
        assertFalse(result.passed());
    }

    @Test
    void testNegativeRegex() {
        EvalCase evalCase = new EvalCase("neg-3", "Give zip code", "regex", objectMapper.valueToTree("^\\d{5}$"));
        ScoreResult result = scorer.score("ABC12", evalCase);
        assertFalse(result.passed());
    }

    @Test
    void testNegativeMaxWords() {
        EvalCase evalCase = new EvalCase("neg-4", "Keep it brief", "maxWords", objectMapper.valueToTree(3));
        ScoreResult result = scorer.score("This response has way too many words in it.", evalCase);
        assertFalse(result.passed());
    }

    @Test
    void testCasesJsonNoExpectedInPrompt() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        java.io.File file = new java.io.File("eval/cases.json");
        assertTrue(file.exists(), "eval/cases.json should exist");
        java.util.List<EvalCase> cases = mapper.readValue(file, new com.fasterxml.jackson.core.type.TypeReference<java.util.List<EvalCase>>() {});
        assertFalse(cases.isEmpty(), "Cases list should not be empty");
        for (EvalCase c : cases) {
            String prompt = c.prompt().toLowerCase();
            com.fasterxml.jackson.databind.JsonNode exp = c.expected();
            if (exp != null && !exp.isNull()) {
                if (exp.isTextual()) {
                    String text = exp.asText().toLowerCase();
                    if (!c.checkType().equalsIgnoreCase("regex")) {
                        assertFalse(prompt.contains(text), "Case " + c.id() + " prompt contains expected value: " + exp.asText());
                    }
                } else if (exp.isArray()) {
                    for (com.fasterxml.jackson.databind.JsonNode node : exp) {
                        String item = node.asText().toLowerCase();
                        assertFalse(prompt.contains(item), "Case " + c.id() + " prompt contains array item: " + item);
                    }
                }
            }
        }
    }
}
