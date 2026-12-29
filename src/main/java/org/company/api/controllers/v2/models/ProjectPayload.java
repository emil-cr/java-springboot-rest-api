package org.company.api.controllers.v2.models;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(name = "ProjectPayloadV2")
public record ProjectPayload(@NotBlank @Size(max = 200) String name,
                             @NotBlank String description,
                             @NotNull @Pattern(regexp = "[A-Z]{5}") String key) {}
