package org.company.api.controllers.v1.models;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProjectUpdatePayload(@NotBlank @Size(max = 200) String displayName,
                                   @NotBlank String description) {}
