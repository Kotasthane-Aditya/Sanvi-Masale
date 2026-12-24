package com.sanvimasale.store.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @NotBlank String name,
        @NotBlank String version,
        @NotBlank String environment,
        @Valid Cors cors) {

    public record Cors(@NotEmpty List<String> allowedOrigins) { }
}
