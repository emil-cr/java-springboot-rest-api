package org.company.api.controllers.v1.models;

import jakarta.validation.constraints.NotBlank;

public record StoryStatusPayload(@NotBlank String status) {}
