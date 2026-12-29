package org.company.api.controllers.v2.models;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "ProjectUpdatePayloadV2")
public record ProjectUpdatePayload(@NotBlank @Size(max = 200) String name,
                                   @NotBlank String description) {}
