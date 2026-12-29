package org.company.api;

import java.time.Instant;
import java.time.LocalDate;
import jakarta.validation.constraints.*;

public final class Models {
    private Models() {}

    public record Project(int id, String key, String name, String description, Instant createdAt) {}
    public record ProjectCreateV2(@NotBlank @Size(max = 200) String name,
                                 @NotBlank String description, @NotNull @Pattern(regexp = "[A-Z]{5}") String key) {}
    public record ProjectUpdateV2(@NotBlank @Size(max = 200) String name, @NotBlank String description) {}
    public record Sprint(int id, String name, LocalDate startDate, LocalDate endDate, String state, int projectId) {}
    public record Story(int id, String name, String description, String status, int projectId,
                        Integer sprintId, Integer storyPoints) {}
}
