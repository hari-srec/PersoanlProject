package com.bakeflow.catalog.api.dto;

public record ImageResponse(long id, String url, String contentType, int width, int height, int displayOrder) {}
