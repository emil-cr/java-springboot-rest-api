package org.company.api.controllers.v1.models;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ProjectPayload(@NotBlank @Size(max = 200) String displayName,
                             @NotBlank String description,
                             @NotNull @Pattern(regexp = "[A-Z]{5}") String key) {}
