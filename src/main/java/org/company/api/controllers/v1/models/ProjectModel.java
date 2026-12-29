package org.company.api.controllers.v1.models;

import org.company.api.Models.Project;

public record ProjectModel(int id, String key, String displayName, String description) {
    public static ProjectModel from(Project project) {
        return new ProjectModel(project.id(), project.key(), project.name(), project.description());
    }
}
