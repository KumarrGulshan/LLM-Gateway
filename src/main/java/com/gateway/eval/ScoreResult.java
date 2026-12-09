package com.gateway.eval;

public record ScoreResult(
    String id,
    boolean passed,
    String reason
) {}
