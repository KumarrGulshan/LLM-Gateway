package com.gateway.eval;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.regex.Pattern;

public class Scorer {

    public ScoreResult score(String responseText, EvalCase evalCase) {
        if (responseText == null) {
            responseText = "";
        }
        String checkType = evalCase.checkType();
        if (checkType == null) {
            return new ScoreResult(evalCase.id(), false, "Missing checkType");
        }

        switch (checkType.toLowerCase()) {
            case "contains": {
                String expected = getExpectedString(evalCase.expected());
                if (expected == null) {
                    return new ScoreResult(evalCase.id(), false, "Missing expected string for contains");
                }
                boolean matches = responseText.toLowerCase().contains(expected.toLowerCase());
                if (matches) {
                    return new ScoreResult(evalCase.id(), true, "Response contains '" + expected + "'");
                } else {
                    return new ScoreResult(evalCase.id(), false, "Response does not contain '" + expected + "'");
                }
            }
            case "containsall": {
                if (evalCase.expected() == null || !evalCase.expected().isArray()) {
                    return new ScoreResult(evalCase.id(), false, "Expected must be an array for containsAll");
                }
                String lowerResponse = responseText.toLowerCase();
                for (JsonNode node : evalCase.expected()) {
                    String item = node.asText();
                    if (!lowerResponse.contains(item.toLowerCase())) {
                        return new ScoreResult(evalCase.id(), false, "Response missing required item '" + item + "'");
                    }
                }
                return new ScoreResult(evalCase.id(), true, "Response contains all required items");
            }
            case "regex": {
                String patternStr = getExpectedString(evalCase.expected());
                if (patternStr == null) {
                    return new ScoreResult(evalCase.id(), false, "Missing expected regex pattern");
                }
                try {
                    boolean matches = Pattern.compile(patternStr, Pattern.DOTALL).matcher(responseText).find();
                    if (matches) {
                        return new ScoreResult(evalCase.id(), true, "Response matches regex '" + patternStr + "'");
                    } else {
                        return new ScoreResult(evalCase.id(), false, "Response does not match regex '" + patternStr + "'");
                    }
                } catch (Exception e) {
                    return new ScoreResult(evalCase.id(), false, "Invalid regex pattern: " + e.getMessage());
                }
            }
            case "maxwords": {
                int maxWords = getExpectedInt(evalCase.expected());
                String trimmed = responseText.trim();
                int wordCount = trimmed.isEmpty() ? 0 : trimmed.split("\\s+").length;
                if (wordCount <= maxWords) {
                    return new ScoreResult(evalCase.id(), true, "Word count " + wordCount + " <= " + maxWords);
                } else {
                    return new ScoreResult(evalCase.id(), false, "Word count " + wordCount + " exceeds max " + maxWords);
                }
            }
            default:
                return new ScoreResult(evalCase.id(), false, "Unknown checkType: " + checkType);
        }
    }

    private String getExpectedString(JsonNode expected) {
        if (expected == null || expected.isNull()) return null;
        if (expected.isTextual()) return expected.asText();
        return expected.toString();
    }

    private int getExpectedInt(JsonNode expected) {
        if (expected == null || expected.isNull()) return Integer.MAX_VALUE;
        if (expected.isInt() || expected.isLong()) return expected.asInt();
        try {
            return Integer.parseInt(expected.asText().trim());
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }
}
