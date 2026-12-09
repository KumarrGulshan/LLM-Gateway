package com.gateway.eval;

import com.fasterxml.jackson.databind.JsonNode;

public record EvalCase(
    String id,
    String prompt,
    String checkType,
    JsonNode expected
) {}
