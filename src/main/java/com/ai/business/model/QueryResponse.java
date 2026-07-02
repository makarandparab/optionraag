package com.ai.business.model;

import java.util.List;
import java.util.Map;

public class QueryResponse
{
    private String answer;
    private List<Map<String, Object>> sources;

    public QueryResponse()
    {}

    public QueryResponse(String answer, List<Map<String, Object>> sources)
    {
        this.answer = answer;
        this.sources = sources;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public List<Map<String, Object>> getSources() {
        return sources;
    }

    public void setSources(List<Map<String, Object>> sources) {
        this.sources = sources;
    }
}
