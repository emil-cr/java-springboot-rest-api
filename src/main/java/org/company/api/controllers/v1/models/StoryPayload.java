package org.company.api.controllers.v1.models;

import java.util.Set;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StoryPayload(@NotBlank @Size(max = 200) String name, @NotNull String description, Integer storyPoints) {
    @AssertTrue(message = "Story points must be 1, 2, 3, 5, 8, 13, or 20.")
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public boolean isPointsValid() { return storyPoints == null || Set.of(1, 2, 3, 5, 8, 13, 20).contains(storyPoints); }
}
