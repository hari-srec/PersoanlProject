package com.bakeflow.auth.api.dto;

/** A role as shown to the signed-in user. */
public record RoleResponse(String code, String name, String scope) {}
