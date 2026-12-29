package org.company.api.controllers.v1.models;

import java.time.LocalDate;
import org.company.api.Models.Sprint;

public record SprintModel(int id, String name, LocalDate startDate, LocalDate endDate, String state, int projectId) {
    public static SprintModel from(Sprint sprint) {
        return new SprintModel(sprint.id(), sprint.name(), sprint.startDate(), sprint.endDate(),
                sprint.state(), sprint.projectId());
    }
}
