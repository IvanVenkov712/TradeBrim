package com.tradebrim.execution.config.properties;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.kafka")
public record KafkaProperties(
    @NotNull
    @Valid
    @DefaultValue
    ErrorHandling errorHandling
) {
    public record ErrorHandling(
        @NotNull
        @DefaultValue(".execution.DLT")
        String dltTopicPostfix,

        @NotNull
        @Valid
        @DefaultValue
        Backoff backoff

    ){
        public record Backoff(
            @Positive
            @NotNull
            @DefaultValue("2000")
            int intervalMs,

            @Positive
            @NotNull
            @DefaultValue("3")
            int maxAttempts
        ) {

        }
    }
}
