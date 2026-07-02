package com.ai.business.controller;

import com.ai.business.model.IngestRequest;
import com.ai.business.model.QueryRequest;
import com.ai.business.model.QueryResponse;
import com.ai.business.service.IngestService;
import com.ai.business.service.RagService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.nio.file.Path;
import java.nio.file.Paths;

@RestController
@RequestMapping("/api/v1")
public class RagController
{
    private final IngestService ingestService;
    private final RagService ragService;

    public RagController(IngestService ingestService, RagService ragService)
    {
        this.ingestService = ingestService;
        this.ragService = ragService;
    }

    /**
     * Ingest JSON files from directory path
     * POST /api/v1/ingest
     * Body: {"path": "./data/json"}
     */
    @PostMapping(value="/ingest", consumes = "application/json")
    public ResponseEntity<String> ingest(@RequestBody IngestRequest request)
    {
        try
        {
            // Normalize Windows path if needed
            String rawPath = request.getPath();
            if (rawPath == null || rawPath.isBlank()) {
                return ResponseEntity.badRequest().body("Path must be provided");
            }
            // Convert escaped backslashes to single backslash
            String normalizedPath = rawPath.replace("\\\\", "\\");
            Path ingestPath = Paths.get(normalizedPath);
            ingestService.ingestDirectory(ingestPath);
            return ResponseEntity.ok("Ingestion completed successfully");
        }
        catch (IllegalArgumentException e)
        {
            return ResponseEntity.badRequest().body("Invalid directory: " + e.getMessage());
        }
        catch (Exception e)
        {
            return ResponseEntity.internalServerError()
                    .body("Ingestion failed: " + e.getMessage());
        }
    }

    /**
     * RAG Query endpoint
     * POST /api/v1/query
     * Body: {"question": "What is RAG?"}
     * Returns: {"answer": "...", "sources": [...]}
     */
    @PostMapping("/query")
    public ResponseEntity<QueryResponse> query(@RequestBody QueryRequest request) {
        try {
            QueryResponse response = ragService.query(request.getQuestion());
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(new QueryResponse("Query failed: " + e.getMessage(), null));
        }
    }

    /**
     * Health check
     */
    @GetMapping("/health")
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("RAG Service is running");
    }
}


