package org.company.api.controllers.v2;

import java.net.URI;
import java.util.List;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.company.api.CatalogService;
import org.company.api.Models.Project;
import org.company.api.controllers.v2.models.ProjectModel;
import org.company.api.controllers.v2.models.ProjectPayload;
import org.company.api.controllers.v2.models.ProjectUpdatePayload;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController("projectControllerV2")
@RequestMapping("/api/v2/projects")
@Tag(name = "Projects v2", description = "Manage projects using the v2 API representation with name and creation timestamp.")
public class ProjectController {
    private final CatalogService service;
    public ProjectController(CatalogService service) { this.service = service; }

    @GetMapping({"", "/"})
    @Operation(summary = "List projects", description = "Return all projects ordered by ID, including their creation timestamps.")
    List<ProjectModel> list() { return service.projects().stream().map(ProjectModel::from).toList(); }

    @GetMapping("/{key}")
    @Operation(summary = "Get a project", description = "Return the project identified by its five-letter uppercase key.")
    ProjectModel get(@PathVariable String key) { return ProjectModel.from(service.project(key)); }

    @PostMapping({"", "/"})
    @Operation(summary = "Create a project",
            description = "Create a project with a unique key and name, and return its resource location.")
    ResponseEntity<ProjectModel> create(@Valid @RequestBody ProjectPayload request) {
        Project project = service.createProject(request.key(), request.name(), request.description());
        return ResponseEntity.created(URI.create("/api/v2/projects/" + project.key())).body(ProjectModel.from(project));
    }

    @PutMapping("/{key}")
    @Operation(summary = "Update a project",
            description = "Replace the project's name and description while preserving its key and creation timestamp.")
    ProjectModel update(@PathVariable String key, @Valid @RequestBody ProjectUpdatePayload request) {
        return ProjectModel.from(service.updateProject(key, request.name(), request.description()));
    }

    @DeleteMapping("/{key}")
    @Operation(summary = "Delete a project",
            description = "Delete the project identified by its key. Projects with dependent sprints or stories cannot be deleted.")
    ResponseEntity<Void> delete(@PathVariable String key) {
        service.deleteProject(key);
        return ResponseEntity.noContent().build();
    }
}
