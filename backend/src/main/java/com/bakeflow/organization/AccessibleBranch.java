package com.bakeflow.organization;

/** A branch the current caller may use (drives {@code GET /branches} and the header branch switcher). */
public record AccessibleBranch(long id, String code, String name, boolean active) {}
