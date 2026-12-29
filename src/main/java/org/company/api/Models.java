package org.company.api;

import java.time.Instant;
import java.time.LocalDate;

public final class Models {
    private Models() {}

    public record Project(int id, String key, String name, String description, Instant createdAt) {}
    public record Sprint(int id, String name, LocalDate startDate, LocalDate endDate, String state, int projectId) {}
    public record Story(int id, String name, String description, String status, int projectId,
                        Integer sprintId, Integer storyPoints) {}
}
