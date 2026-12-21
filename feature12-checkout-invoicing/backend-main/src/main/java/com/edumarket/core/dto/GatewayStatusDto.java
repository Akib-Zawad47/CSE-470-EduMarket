package com.edumarket.core.dto;

import java.util.List;

public record GatewayStatusDto(
        boolean connected,
        String provider,
        String mode,
        String endpoint,
        long latencyMs,
        List<String> supportedMethods,
        String message
) {}
