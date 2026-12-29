package org.company.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import jakarta.validation.constraints.*;
import com.fasterxml.jackson.annotation.JsonProperty;

public final class Models {
    private Models() {}

    public record Project(int id, String key, String name, String description, Instant createdAt) {
        public ProjectV1 v1() { return new ProjectV1(id, key, name, description); }
    }
    public record ProjectV1(int id, String key, String displayName, String description) {}
    public record ProjectCreateV1(@NotBlank @Size(max = 200) String displayName,
                                 @NotBlank String description, @NotNull @Pattern(regexp = "[A-Z]{5}") String key) {}
    public record ProjectUpdateV1(@NotBlank @Size(max = 200) String displayName, @NotBlank String description) {}
    public record ProjectCreateV2(@NotBlank @Size(max = 200) String name,
                                 @NotBlank String description, @NotNull @Pattern(regexp = "[A-Z]{5}") String key) {}
    public record ProjectUpdateV2(@NotBlank @Size(max = 200) String name, @NotBlank String description) {}
    public record Sprint(int id, String name, LocalDate startDate, LocalDate endDate, String state, int projectId) {}
    public record SprintRequest(@NotBlank @Size(max = 200) String name,
                                @NotNull LocalDate startDate, @NotNull LocalDate endDate) {
        @AssertTrue(message = "End date must be on or after start date.")
        @JsonProperty(access = JsonProperty.Access.READ_ONLY)
        public boolean isDatesValid() { return startDate == null || endDate == null || !endDate.isBefore(startDate); }
    }
    public record Story(int id, String name, String description, String status, int projectId,
                        Integer sprintId, Integer storyPoints) {}
    public record StoryRequest(@NotBlank @Size(max = 200) String name, @NotNull String description, Integer storyPoints) {
        @AssertTrue(message = "Story points must be 1, 2, 3, 5, 8, 13, or 20.")
        @JsonProperty(access = JsonProperty.Access.READ_ONLY)
        public boolean isPointsValid() { return storyPoints == null || Set.of(1, 2, 3, 5, 8, 13, 20).contains(storyPoints); }
    }
    public record StatusRequest(@NotBlank String status) {}
    public record AssignmentRequest(@JsonProperty(required = true) @Positive Integer sprintId) {}
}
