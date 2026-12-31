package com.nearconnect.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "nearconnect")
public record AppProperties(
        Jwt jwt,
        Google google,
        Firebase firebase,
        Discovery discovery,
        Safety safety
) {
    public record Jwt(
            String secret,
            long accessTokenMinutes,
            long refreshTokenDays
    ) {
    }

    public record Google(
            List<String> clientIds
    ) {
    }

    public record Firebase(
            String credentialsPath
    ) {
    }

    public record Discovery(
            long tokenTtlMinutes,
            long tokenGraceMinutes
    ) {
    }

    public record Safety(
            int maxRequestsPerHour
    ) {
    }
}
