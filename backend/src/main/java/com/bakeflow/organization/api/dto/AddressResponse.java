package com.bakeflow.organization.api.dto;

import org.jspecify.annotations.Nullable;

public record AddressResponse(String line1, @Nullable String line2, String city, String pincode) {}
