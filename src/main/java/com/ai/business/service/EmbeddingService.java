package com.ai.business.service;

import com.openai.client.OpenAIClient;
import com.openai.errors.OpenAIInvalidDataException;
import com.openai.models.embeddings.CreateEmbeddingResponse;
import com.openai.models.embeddings.EmbeddingCreateParams;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class EmbeddingService {

    @Autowired
    private OpenAIClient client;

    @Value("${spring.ai.openai-sdk.embedding.options.model}")
    private String model;

    // Holds the most recent embedding (used only internally)
    private List<Double> data = new ArrayList<>();

    public List<Double> embed(String text) {
        EmbeddingCreateParams params = EmbeddingCreateParams.builder()
                .input(text)
                .model(model)
                .build();

        try {
            CreateEmbeddingResponse response = client.embeddings().create(params);
            System.out.println("Embedding response received, size: " + response.data().size());

            data = response.data().get(0).embedding().stream()
                    .map(Float::doubleValue)
                    .toList();

            // The model we selected returns exactly 1536 dimensions
            if (data.size() != 1536) {
                throw new IllegalStateException("Unexpected embedding size: " + data.size());
            }

            return data;
        } catch (OpenAIInvalidDataException e) {
            // Print the error message and stack trace for debugging
            System.err.println("OpenAI request failed: " + e.getMessage());
            e.printStackTrace();
            throw e;
        } catch (Exception e) {
            System.err.println("Embedding generation failed: " + e.getMessage());
            throw new RuntimeException("Embedding generation failed", e);
        }
    }
}