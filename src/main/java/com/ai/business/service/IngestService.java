package com.ai.business.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

@Service
public class IngestService
{
    private final EmbeddingService embeddingService;
    private final FaissClient faissClient;

    private final ObjectMapper objectMapper = new ObjectMapper();

    // tune these if you like
    private final int chunkSizeChars = 1000;
    private final int chunkOverlapChars = 200;

    public IngestService(EmbeddingService embeddingService, FaissClient faissClient)
    {
        this.embeddingService = embeddingService;
        this.faissClient = faissClient;
    }

    public void ingestDirectory(Path dir) throws IOException
    {
        // Validate directory existence
        if (dir == null || !Files.isDirectory(dir)) {
            throw new IllegalArgumentException("Ingestion directory does not exist or is not a directory: " + dir);
        }

        // Clear all existing data from vector database for a fresh ingest
        faissClient.clearAll();

        // Walk through directory and process JSON files
        try (var stream = Files.walk(dir)) {
            stream.filter(p -> p.toString().endsWith(".json"))
                  .forEach(this::processJsonFile);
        }
    }

    private void processJsonFile(Path file)
    {
        try
        {
            String json = Files.readString(file);
            String mergedText = extractText(json);// 1) pull relevant text from JSON
            System.out.println(":::::::: Printing the semantic Text - Start ::::::::");
            System.out.println(mergedText);
            System.out.println(":::::::: Printing the semantic Text - End ::::::::");
            List<String> chunks = chunkSemanticText(mergedText);     // 2) split into chunks using line-aware semantic chunker

            long lastModified = Files.getLastModifiedTime(file).toMillis() / 1000;
            long now = System.currentTimeMillis() / 1000;

            int idx = 0;
            for (String chunk : chunks) {
                List<Double> embedding = embeddingService.embed(chunk);
                faissClient.add(
                        embedding,
                        Map.of(
                                "file", file.getFileName().toString(),
                                "chunkIndex", idx++,
                                "text", chunk,
                                "timestamp", now,
                                "fileLastModified", lastModified
                        )
                );
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Extracts text from JSON.
     * Strategy:
     *  - If there is a "records" field and it is textual, use that.
     *  - If it is an option chain JSON, convert it using specialized option chain parser (with Nifty snapshot).
     *  - Else, use the generic fallback path-to-sentence recursive parser.
     */
    String extractText(String json) throws IOException
    {
        JsonNode root = objectMapper.readTree(json);

        // If there's a specific field you care about (e.g. "records") and it's textual, keep the fallback or format it
        if (root.has("records") && root.get("records").isTextual()) {
            return root.get("records").asText();
        }

        if (isOptionChainJson(root)) {
            return convertOptionChainToSemanticText(root);
        }

        return convertGenericJsonToSemanticText(root);
    }

    boolean isOptionChainJson(JsonNode root) {
        if (root == null) return false;
        return (root.has("body") && root.get("body").has("overallData") && root.get("body").has("oiData"))
                || root.has("niftyValue") || root.has("spotStrikePrice");
    }

    private String generateOptionChainSnapshot(JsonNode root) {
        try {
            JsonNode body = root.get("body");
            if (body == null) return "";

            JsonNode overallData = body.get("overallData");
            JsonNode oiData = body.get("oiData");
            if (overallData == null || oiData == null) return "";

            double spot = overallData.has("spotPrice") ? overallData.get("spotPrice").asDouble() : 0.0;
            double pcrTotal = overallData.has("totalPCR") ? overallData.get("totalPCR").asDouble() : 0.0;

            double maxCallOi = 0;
            double maxPutOi = 0;
            String maxCallStrike = null;
            String maxPutStrike = null;

            List<String> strikeDetails = new ArrayList<>();

            // Sort strikes numerically if possible
            List<String> strikesList = new ArrayList<>();
            Iterator<String> fieldNames = oiData.fieldNames();
            while (fieldNames.hasNext()) {
                strikesList.add(fieldNames.next());
            }
            strikesList.sort((a, b) -> {
                try {
                    return Double.compare(Double.parseDouble(a), Double.parseDouble(b));
                } catch (NumberFormatException e) {
                    return a.compareTo(b);
                }
            });

            for (String strike : strikesList) {
                JsonNode values = oiData.get(strike);
                double callOi = values.has("callOi") ? values.get("callOi").asDouble() : 0.0;
                double putOi = values.has("putOi") ? values.get("putOi").asDouble() : 0.0;
                double pcr = values.has("pcr") ? values.get("pcr").asDouble() : 0.0;

                // Track resistance/support
                if (callOi > maxCallOi) {
                    maxCallOi = callOi;
                    maxCallStrike = strike;
                }
                if (putOi > maxPutOi) {
                    maxPutOi = putOi;
                    maxPutStrike = strike;
                }

                // Build strike-level sentence
                strikeDetails.add(String.format("Strike %s: Call OI %,.0f, Put OI %,.0f, PCR %.2f.", strike, callOi, putOi, pcr));
            }

            // Sentiment logic
            String sentiment;
            if (pcrTotal > 1.3) {
                sentiment = "Bearish";
            } else if (pcrTotal < 0.65) {
                sentiment = "Bullish";
            } else {
                sentiment = "neutral";
            }

            StringBuilder sb = new StringBuilder();
            //sb.append("Nifty Options Snapshot\n");
            //sb.append("Market Overview:\n");
            //sb.append(String.format("The current Nifty spot price is %.2f.\n\n", spot));
            //sb.append("Key Levels:\n");
            //sb.append(String.format("- Strong resistance is at strike %s due to highest call open interest of %,.0f.\n", maxCallStrike, maxCallOi));
            //sb.append(String.format("- Strong support is at strike %s due to highest put open interest of %,.0f.\n\n", maxPutStrike, maxPutOi));
            sb.append("Market Sentiment:\n");
            sb.append(String.format("The overall put-call ratio (PCR) is %.2f, indicating a %s market.\n\n", pcrTotal, sentiment));
            //sb.append("Strike-wise Details:\n");
            //sb.append(String.join(" ", strikeDetails)).append("\n\n");
            //sb.append("Conclusion:\n");
            //sb.append(String.format("Expected market range is %s to %s.\n", maxPutStrike, maxCallStrike));

            return sb.toString();
        } catch (Exception e) {
            System.err.println("Error generating option chain snapshot: " + e.getMessage());
            return "";
        }
    }

    private String convertOptionChainToSemanticText(JsonNode root) {
        List<String> sentences = new ArrayList<>();

        // Add Snapshot first
        String snapshot = generateOptionChainSnapshot(root);
        if (!snapshot.isEmpty()) {
            sentences.add(snapshot);
            //sentences.add("---");
        }

        JsonNode body = root.get("body");
        if (body != null) {
            JsonNode overall = body.get("overallData");
            if (overall != null) {
                double totalPCR = overall.has("totalPCR") ? overall.get("totalPCR").asDouble() : 0.0;
                double spotPrice = overall.has("spotPrice") ? overall.get("spotPrice").asDouble() : 0.0;
                //sentences.add(String.format("The overall Put/Call Ratio (PCR) is %.2f.", totalPCR));
                //sentences.add(String.format("The underlying index spot price is %.2f.", spotPrice));

                if (overall.has("strikePriceList") && overall.get("strikePriceList").isArray()) {
                    List<String> strikes = new ArrayList<>();
                    overall.get("strikePriceList").forEach(s -> strikes.add(s.asText()));
                    //sentences.add("The list of active strike prices is: " + String.join(", ", strikes) + ".");
                }
            }
        }

        // Root fields
        /*
        if (root.has("niftyValue")) {
            sentences.add("The Nifty index value and overall PCR is " + root.get("niftyValue").asText() + ".");
        }
        if (root.has("niftyData")) {
            sentences.add("The Nifty index spot data is " + root.get("niftyData").asText() + ".");
        }
        */

        if (root.has("spotStrikePrice")) {
            sentences.add("The spot strike price is " + root.get("spotStrikePrice").asText() + ".");
        }
        if (root.has("maxPainStrike")) {
            sentences.add("The Max Pain strike price is " + root.get("maxPainStrike").asText() + ".");
        }

        // Strike-by-strike detail sentences
        if (body != null && body.has("oiData")) {
            JsonNode oiData = body.get("oiData");

            // Sort strikes numerically
            List<String> strikesList = new ArrayList<>();
            Iterator<String> fieldNames = oiData.fieldNames();
            while (fieldNames.hasNext()) {
                strikesList.add(fieldNames.next());
            }
            strikesList.sort((a, b) -> {
                try {
                    return Double.compare(Double.parseDouble(a), Double.parseDouble(b));
                } catch (NumberFormatException e) {
                    return a.compareTo(b);
                }
            });

            for (String strike : strikesList) {
                JsonNode data = oiData.get(strike);
                double putOi = data.has("putOi") ? data.get("putOi").asDouble() : 0.0;
                double putOiChange = data.has("putOiChange") ? data.get("putOiChange").asDouble() : 0.0;
                double putOiChangeP = data.has("putOiChangeP") ? data.get("putOiChangeP").asDouble() : 0.0;
                double callOi = data.has("callOi") ? data.get("callOi").asDouble() : 0.0;
                double callOiChange = data.has("callOiChange") ? data.get("callOiChange").asDouble() : 0.0;
                double callOiChangeP = data.has("callOiChangeP") ? data.get("callOiChangeP").asDouble() : 0.0;
                double pcr = data.has("pcr") ? data.get("pcr").asDouble() : 0.0;

                long putVol = 0;
                long callVol = 0;
                if (data.has("putInfo")) {
                    JsonNode putInfo = data.get("putInfo");
                    double price = putInfo.has("current_price") ? putInfo.get("current_price").asDouble() : 0.0;
                    double dayChg = putInfo.has("day_change_percent") ? putInfo.get("day_change_percent").asDouble() : 0.0;
                    putVol = putInfo.has("volume") ? putInfo.get("volume").asLong() : 0;
                    double iv = putInfo.has("implied_volatility") ? putInfo.get("implied_volatility").asDouble() : 0.0;

                    /* sentences.add(String.format("For strike price %s Put option (PE): premium (price) is %.2f (daily change: %.2f%%), " +
                                    "trading volume is %,d, and Implied Volatility (IV) is %.2f%%.",
                            strike, price, dayChg, vol, iv)); */
                }

                if (data.has("callInfo")) {
                    JsonNode callInfo = data.get("callInfo");
                    double price = callInfo.has("current_price") ? callInfo.get("current_price").asDouble() : 0.0;
                    double dayChg = callInfo.has("day_change_percent") ? callInfo.get("day_change_percent").asDouble() : 0.0;
                    callVol = callInfo.has("volume") ? callInfo.get("volume").asLong() : 0;
                    double iv = callInfo.has("implied_volatility") ? callInfo.get("implied_volatility").asDouble() : 0.0;

                    /* sentences.add(String.format("For strike price %s Call option (CE): premium (price) is %.2f (daily change: %.2f%%), " +
                                    "trading volume is %,d, and Implied Volatility (IV) is %.2f%%.",
                            strike, price, dayChg, vol, iv)); */
                }


                /*
                sentences.add(String.format("At strike price %s: Put Open Interest (OI) is %,.1f (change of %,.1f / %.2f%%), " +
                                "Call Open Interest (OI) is %,.1f (change of %,.1f / %.2f%%), and Put/Call Ratio (PCR) is %.2f.",
                        strike, putOi, putOiChange, putOiChangeP, callOi, callOiChange, callOiChangeP, pcr));
                 */

                sentences.add(String.format("At strike price %s: PCR is %.2f. | CALL OI Percent is %.2f%% | PUT OI Percent is %.2f%% | Call Volume is %,d | Put Volume is %,d ", strike, pcr, callOiChangeP, putOiChangeP, callVol, putVol ));

            }
        }

        return String.join("\n", sentences);
    }

    private String convertGenericJsonToSemanticText(JsonNode root) {
        List<String> sentences = new ArrayList<>();
        generateSemanticText(root, "", sentences);
        return String.join("\n", sentences);
    }

    private void generateSemanticText(JsonNode node, String path, List<String> result) {
        if (node.isObject()) {
            node.fields().forEachRemaining(entry -> {
                String subPath = path.isEmpty() ? entry.getKey() : path + "." + entry.getKey();
                generateSemanticText(entry.getValue(), subPath, result);
            });
        } else if (node.isArray()) {
            boolean allPrimitives = true;
            for (JsonNode element : node) {
                if (element.isContainerNode()) {
                    allPrimitives = false;
                    break;
                }
            }
            if (allPrimitives && node.size() > 0) {
                List<String> values = new ArrayList<>();
                node.forEach(val -> values.add(val.asText()));
                result.add("The value of " + formatPath(path) + " is [" + String.join(", ", values) + "].");
            } else {
                for (int i = 0; i < node.size(); i++) {
                    String subPath = path + "[" + i + "]";
                    generateSemanticText(node.get(i), subPath, result);
                }
            }
        } else if (!node.isNull()) {
            result.add("The value of " + formatPath(path) + " is " + node.asText() + ".");
        }
    }

    private String formatPath(String path) {
        if (path == null || path.isEmpty()) return "";
        String[] parts = path.split("\\.");
        List<String> formattedParts = new ArrayList<>();
        for (String part : parts) {
            String deCamel = part.replaceAll("(?<!(^|[A-Z]))(?=[A-Z])|(?<!^)(?=[A-Z][a-z])", " ");
            formattedParts.add(deCamel.toLowerCase());
        }
        return path + " (" + String.join(" ", formattedParts) + ")";
    }

    /**
     * Line-aware chunking with overlap.
     * Groups complete lines (sentences) together up to chunkSizeChars,
     * maintaining a rolling line overlap of at most chunkOverlapChars.
     */
    List<String> chunkSemanticText(String text) {
        List<String> chunks = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return chunks;
        }
        String[] lines = text.split("\n");
        StringBuilder currentChunk = new StringBuilder();
        List<String> windowLines = new ArrayList<>();
        
        for (String line : lines) {
            line = line.trim();
            if (line.isEmpty()) continue;
            
            // If adding this line exceeds chunkSizeChars and we already have some lines in currentChunk
            if (currentChunk.length() + line.length() + 1 > chunkSizeChars && currentChunk.length() > 0) {
                chunks.add(currentChunk.toString().trim());
                
                // Keep some overlap lines from the end of windowLines
                List<String> overlapList = new ArrayList<>();
                int currentOverlapLength = 0;
                for (int i = windowLines.size() - 1; i >= 0; i--) {
                    String overlapLine = windowLines.get(i);
                    if (currentOverlapLength + overlapLine.length() + 1 > chunkOverlapChars) {
                        break;
                    }
                    overlapList.add(0, overlapLine);
                    currentOverlapLength += overlapLine.length() + 1;
                }
                
                windowLines = new ArrayList<>(overlapList);
                currentChunk = new StringBuilder();
                for (String overlapLine : windowLines) {
                    if (currentChunk.length() > 0) currentChunk.append("\n");
                    currentChunk.append(overlapLine);
                }
            }
            
            if (currentChunk.length() > 0) currentChunk.append("\n");
            currentChunk.append(line);
            windowLines.add(line);
        }
        
        if (currentChunk.length() > 0) {
            chunks.add(currentChunk.toString().trim());
        }
        
        return chunks;
    }
}
