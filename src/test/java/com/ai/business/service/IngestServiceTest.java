package com.ai.business.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class IngestServiceTest {

    private final IngestService ingestService = new IngestService(null, null);
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void testIsOptionChainJson() throws Exception {
        String optionChainJson = "{" +
                "  \"body\": {" +
                "    \"overallData\": { \"totalPCR\": 0.7 }," +
                "    \"oiData\": { \"23100\": { \"callOi\": 5000 } }" +
                "  }" +
                "}";
        JsonNode optionChainNode = objectMapper.readTree(optionChainJson);
        assertTrue(ingestService.isOptionChainJson(optionChainNode));

        String regularJson = "{ \"name\": \"test\", \"value\": 100 }";
        JsonNode regularNode = objectMapper.readTree(regularJson);
        assertFalse(ingestService.isOptionChainJson(regularNode));
    }

    @Test
    void testExtractTextOptionChain() throws Exception {
        String optionChainJson = "{\n" +
                "  \"body\": {\n" +
                "    \"overallData\": {\n" +
                "      \"totalPCR\": 0.70,\n" +
                "      \"spotPrice\": 23366.70,\n" +
                "      \"strikePriceList\": [23100, 23200]\n" +
                "    },\n" +
                "    \"oiData\": {\n" +
                "      \"23100\": {\n" +
                "        \"putOi\": 58208.0,\n" +
                "        \"putOiChange\": 8835.0,\n" +
                "        \"putOiChangeP\": 17.89,\n" +
                "        \"callOi\": 5041.0,\n" +
                "        \"callOiChange\": 166.0,\n" +
                "        \"callOiChangeP\": 3.41,\n" +
                "        \"pcr\": 11.55,\n" +
                "        \"putInfo\": {\n" +
                "          \"current_price\": 31.10,\n" +
                "          \"day_change_percent\": -17.94,\n" +
                "          \"volume\": 2774994,\n" +
                "          \"implied_volatility\": 13.12\n" +
                "        },\n" +
                "        \"callInfo\": {\n" +
                "          \"current_price\": 335.05,\n" +
                "          \"day_change_percent\": -19.59,\n" +
                "          \"volume\": 96071,\n" +
                "          \"implied_volatility\": 14.90\n" +
                "        }\n" +
                "      }\n" +
                "    }\n" +
                "  }\n" +
                "}";

        String extracted = ingestService.extractText(optionChainJson);

        // Verify key snapshot components
        assertTrue(extracted.contains("Nifty Options Snapshot"));
        assertTrue(extracted.contains("Market Overview:"));
        assertTrue(extracted.contains("The current Nifty spot price is 23366.70."));
        assertTrue(extracted.contains("Strong resistance is at strike 23100 due to highest call open interest of 5,041."));
        assertTrue(extracted.contains("Strong support is at strike 23100 due to highest put open interest of 58,208."));
        assertTrue(extracted.contains("The overall put-call ratio (PCR) is 0.70, indicating a neutral market."));
        assertTrue(extracted.contains("Strike 23100: Call OI 5,041, Put OI 58,208, PCR 11.55."));
        assertTrue(extracted.contains("Expected market range is 23100 to 23100."));

        // Verify strike-by-strike metric sentences
        assertTrue(extracted.contains("At strike price 23100: Put Open Interest (OI) is 58,208.0 (change of 8,835.0 / 17.89%)"));
        assertTrue(extracted.contains("For strike price 23100 Put option (PE): premium (price) is 31.10 (daily change: -17.94%)"));
        assertTrue(extracted.contains("For strike price 23100 Call option (CE): premium (price) is 335.05 (daily change: -19.59%)"));
    }

    @Test
    void testExtractTextGeneric() throws Exception {
        String genericJson = "{\n" +
                "  \"tickerName\": \"AAPL\",\n" +
                "  \"metrics\": {\n" +
                "    \"impliedVolatility\": 0.25\n" +
                "  }\n" +
                "}";

        String extracted = ingestService.extractText(genericJson);

        // Verify dot-notation and camelCase conversion
        assertTrue(extracted.contains("The value of tickerName (ticker name) is AAPL."));
        assertTrue(extracted.contains("The value of metrics.impliedVolatility (metrics implied volatility) is 0.25."));
    }

    @Test
    void testExtractTextRecords() throws Exception {
        String recordsJson = "{\n" +
                "  \"records\": \"This is direct records text data\"\n" +
                "}";

        String extracted = ingestService.extractText(recordsJson);
        assertEquals("This is direct records text data", extracted);
    }

    @Test
    void testChunkSemanticText() {
        String longText = "Sentence one of length twenty-five.\n" +
                "Sentence two is also a reasonably long line in the file.\n" +
                "Sentence three is here.\n" +
                "Sentence four is the last one.";

        // Should split lines and group them within limits without breaking lines in half
        List<String> chunks = ingestService.chunkSemanticText(longText);

        assertFalse(chunks.isEmpty());
        for (String chunk : chunks) {
            String[] chunkLines = chunk.split("\n");
            for (String line : chunkLines) {
                assertTrue(
                    line.equals("Sentence one of length twenty-five.") ||
                    line.equals("Sentence two is also a reasonably long line in the file.") ||
                    line.equals("Sentence three is here.") ||
                    line.equals("Sentence four is the last one."),
                    "Line was cut in half: " + line
                );
            }
        }
    }
}
