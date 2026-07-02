package com.ai.business.service;

import com.ai.business.model.Hit;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.*;

@Service
public class FaissClient {

    private final RestTemplate rest;
    private final String faissUrl;
    private final ObjectMapper objectMapper;

    public FaissClient(@Value("${faiss.serviceUrl:http://localhost:8082}") String faissUrl,
                       ObjectMapper objectMapper) {
        this.rest = new RestTemplate();
        this.faissUrl = faissUrl;
        this.objectMapper = objectMapper;
    }

    /** Add a vector (must be 1536‑dimensional) */
    public void add(List<Double> vector, Map<String, Object> metadata) {
        // Log vector size for debugging
        System.out.println("Faiss add: vector size = " + vector.size());

        // Convert Double list to Float list as the FAISS service expects float values
        List<Float> floatVector = vector.stream()
                .map(Double::floatValue)
                .toList();

        Map<String, Object> body = new HashMap<>();
        body.put("vector", floatVector);
        body.put("metadata", metadata);

        // Ensure JSON content type
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        try {
            rest.postForEntity(faissUrl + "/add", request, Void.class);
        } catch (HttpClientErrorException e) {
            // Log status and response body for debugging
            System.err.println("FAISS add request failed: " + e.getStatusCode()
                    + " " + e.getResponseBodyAsString());
            throw e; // propagate so the controller can return a proper error
        }
    }

    /** Delete a file's chunks from the vector database */
    public void deleteFile(String filename) {
        Map<String, Object> body = Map.of("file", filename);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        try {
            rest.postForEntity(faissUrl + "/delete", request, Void.class);
        } catch (HttpClientErrorException e) {
            System.err.println("FAISS delete request failed: " + e.getStatusCode()
                    + " " + e.getResponseBodyAsString());
            throw e;
        }
    }

    /** Clear all data from the vector database */
    public void clearAll() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Void> request = new HttpEntity<>(headers);

        try {
            rest.postForEntity(faissUrl + "/clear", request, Void.class);
        } catch (HttpClientErrorException e) {
            System.err.println("FAISS clear request failed: " + e.getStatusCode()
                    + " " + e.getResponseBodyAsString());
            throw e;
        }
    }

    /** Search for nearest neighbours */
    public List<Hit> search(List<Double> queryVector, int k) {
        return search(queryVector, k, null);
    }

    /** Search for nearest neighbours with optional minimum timestamp filter */
    public List<Hit> search(List<Double> queryVector, int k, Double minTimestamp) {
        // Convert to float vector (same format as add)
        List<Float> floatVector = queryVector.stream()
                .map(Double::floatValue)
                .toList();

        Map<String, Object> body = new HashMap<>();
        body.put("vector", floatVector);
        body.put("top_k", k);
        if (minTimestamp != null) {
            body.put("min_timestamp", minTimestamp);
        }

        try {
            // POST and expect raw JSON string
            ResponseEntity<String> response = rest.postForEntity(faissUrl + "/search", body, String.class);

            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new RuntimeException("FAISS search failed with status " + response.getStatusCode());
            }

            String responseBody = response.getBody();
            if (responseBody == null || responseBody.isBlank()) {
                return List.of();
            }

            // Verify we got JSON, not an HTML error page
            if (!responseBody.trim().startsWith("{")) {
                throw new RuntimeException(
                        "FAISS search returned non‑JSON response (likely HTML error): " + responseBody);
            }

            // Parse JSON into a Map and extract the “results” array
            Map<?, ?> map = objectMapper.readValue(responseBody, Map.class);
            Object resultsObj = map.get("results");
            if (resultsObj == null) {
                return List.of();
            }
            return objectMapper.convertValue(
                    resultsObj,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, Hit.class)
            );
        } catch (HttpClientErrorException e) {
            System.err.println("FAISS search request failed: " + e.getStatusCode()
                    + " " + e.getResponseBodyAsString());
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("FAISS search failed", e);
        }
    }
}