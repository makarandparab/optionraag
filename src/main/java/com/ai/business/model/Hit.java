package com.ai.business.model;

import java.util.Map;

public class Hit
{
    private Integer id;
    private Double distance;
    private Map<String, Object> metadata;

    public Hit()
    {}

    public Hit(Integer id, Double distance, Map<String, Object> metadata) {
        this.id = id;
        this.distance = distance;
        this.metadata = metadata;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Double getDistance() {
        return distance;
    }

    public void setDistance(Double distance) {
        this.distance = distance;
    }

    public Map<String, Object> getMetadata() {
        return metadata;
    }

    public void setMetadata(Map<String, Object> metadata) {
        this.metadata = metadata;
    }
}
