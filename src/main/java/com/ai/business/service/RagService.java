package com.ai.business.service;

import com.ai.business.model.Hit;
import com.ai.business.model.QueryResponse;
import com.openai.client.OpenAIClient;
import com.openai.models.chat.completions.ChatCompletion;
import com.openai.models.chat.completions.ChatCompletionCreateParams;
import com.openai.models.chat.completions.ChatCompletionSystemMessageParam;
import com.openai.models.chat.completions.ChatCompletionUserMessageParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class RagService
{
    private final EmbeddingService embeddingService;
    private final FaissClient faissClient;
    private final OpenAIClient client;
    private final String model;
    private final int topK;
    private final int maxAgeMinutes;

    public RagService (EmbeddingService embeddingService, FaissClient faissClient,
                       OpenAIClient client,
                       @Value("${spring.ai.openai-sdk.chat.options.model:gpt-4o}") String model,
                       @Value("${spring.ai.openai-sdk.rag.top-k:3}") int topK,
                       @Value("${spring.ai.openai-sdk.rag.max-age-minutes:15}") int maxAgeMinutes)
    {
        this.embeddingService = embeddingService;
        this.faissClient = faissClient;
        this.client = client;
        this.model = model;
        this.topK = topK;
        this.maxAgeMinutes = maxAgeMinutes;
    }

    public QueryResponse query(String question)
    {
        List<Double> queryEmbedding = embeddingService.embed(question);
        Double minTimestamp = null;
        if (maxAgeMinutes > 0) {
            minTimestamp = (double) ((System.currentTimeMillis() / 1000) - (maxAgeMinutes * 60));
        }
        List<Hit> results = faissClient.search(queryEmbedding, topK, minTimestamp);

        String context = results.stream()
                .map(hit -> String.valueOf(hit.getMetadata().get("text")))
                .collect(Collectors.joining("\n\n"));

        String userContent =
                "Context:\n" + context +
                        "\n\nQuestion: " + question +
                        "\n\nAnswer using only the context. If unsure, say 'I don't know'.";

        ChatCompletionCreateParams params = ChatCompletionCreateParams.builder()
                .model(model)
                .addMessage(ChatCompletionSystemMessageParam.builder()
                        .content("You are a helpful assistant.")
                        .build())
                .addMessage(ChatCompletionUserMessageParam.builder()
                        .content(userContent)
                        .build())
                .build();

        ChatCompletion response = client.chat().completions().create(params);
        String answer = response.choices().get(0).message().content().orElse("");

        List<Map<String, Object>> sources = results.stream()
                .map(hit -> Map.of(
                        "id", hit.getId(),
                        "distance", hit.getDistance(),
                        "metadata", hit.getMetadata()
                ))
                .collect(Collectors.toList());
        QueryResponse queryResponse = new QueryResponse(answer, sources);
        return queryResponse;
    }
}
