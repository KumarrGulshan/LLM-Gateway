package com.gateway.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@ConfigurationProperties(prefix = "gateway.pricing")
public class PricingService {

    private Map<String, ModelPrice> models = Map.of();

    public Map<String, ModelPrice> getModels() {
        return models;
    }

    public void setModels(Map<String, ModelPrice> models) {
        this.models = models;
    }

    public double calculateCost(String model, long promptTokens, long completionTokens) {
        if (model == null) {
            return 0.0;
        }
        String lowerModel = model.toLowerCase();
        if (lowerModel.contains("mock") || lowerModel.contains("ollama")) {
            return 0.0;
        }

        ModelPrice price = models.get(lowerModel);
        if (price == null) {
            price = models.entrySet().stream()
                    .filter(e -> e.getKey().equalsIgnoreCase(model))
                    .map(Map.Entry::getValue)
                    .findFirst()
                    .orElse(null);
        }

        if (price == null) {
            return 0.0;
        }

        double promptCost = (promptTokens / 1000.0) * price.getPrompt();
        double completionCost = (completionTokens / 1000.0) * price.getCompletion();
        return promptCost + completionCost;
    }

    public static class ModelPrice {
        private double prompt;
        private double completion;

        public double getPrompt() {
            return prompt;
        }

        public void setPrompt(double prompt) {
            this.prompt = prompt;
        }

        public double getCompletion() {
            return completion;
        }

        public void setCompletion(double completion) {
            this.completion = completion;
        }
    }
}
