package org.company.api.controllers.v1.models;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Positive;

public record StoryAssignmentPayload(@JsonProperty(required = true) @Positive Integer sprintId) {}
