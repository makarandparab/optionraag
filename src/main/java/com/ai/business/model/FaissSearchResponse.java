package com.ai.business.model;

import java.util.List;

public class FaissSearchResponse
{
    private List<Hit> results;

    public FaissSearchResponse() {
    }

    public FaissSearchResponse(List<Hit> results) {
        this.results = results;
    }

    public List<Hit> getResults() {
        return results;
    }

    public void setResults(List<Hit> results) {
        this.results = results;
    }
}
