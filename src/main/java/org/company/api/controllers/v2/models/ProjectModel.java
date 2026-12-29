package org.company.api.controllers.v2.models;

import java.time.Instant;
import io.swagger.v3.oas.annotations.media.Schema;
import org.company.api.Models.Project;

@Schema(name = "ProjectModelV2")
public record ProjectModel(int id, String key, String name, String description, Instant createdAt) {
    public static ProjectModel from(Project project) {
        return new ProjectModel(project.id(), project.key(), project.name(), project.description(), project.createdAt());
    }
}
