package com.bakeflow.catalog.api.dto;

/** A referenced object: id and its display text (name or code). */
public record Ref(long id, String name) {}
