package org.company.api.controllers.v1;

import java.net.URI;
import java.util.List;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.company.api.CatalogService;
import org.company.api.Models.Sprint;
import org.company.api.controllers.v1.models.SprintModel;
import org.company.api.controllers.v1.models.SprintPayload;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/projects/{project-key}/sprints")
@Tag(name = "Sprints v1", description = "Manage project sprints and their lifecycle using the v1 API.")
public class SprintController {
    private final CatalogService service;
    public SprintController(CatalogService service) { this.service = service; }

    @GetMapping({"", "/"})
    @Operation(summary = "List sprints", description = "Return the project's sprints ordered by ID.")
    List<SprintModel> list(@PathVariable("project-key") String key) {
        return service.sprints(key).stream().map(SprintModel::from).toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a sprint", description = "Return the sprint identified by its ID within the specified project.")
    SprintModel get(@PathVariable("project-key") String key, @PathVariable int id) { return SprintModel.from(service.sprint(key, id)); }

    @PostMapping({"", "/"})
    @Operation(summary = "Create a sprint",
            description = "Create a sprint in the New state with a name unique within the project and return its resource location.")
    ResponseEntity<SprintModel> create(@PathVariable("project-key") String key, @Valid @RequestBody SprintPayload request) {
        Sprint sprint = service.createSprint(key, request.name(), request.startDate(), request.endDate());
        return ResponseEntity.created(URI.create("/api/v1/projects/" + key + "/sprints/" + sprint.id()))
                .body(SprintModel.from(sprint));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a sprint",
            description = "Replace the sprint's name and dates while preserving its state and project.")
    SprintModel update(@PathVariable("project-key") String key, @PathVariable int id, @Valid @RequestBody SprintPayload request) {
        return SprintModel.from(service.updateSprint(key, id, request.name(), request.startDate(), request.endDate()));
    }

    @PatchMapping("/{id}/activate")
    @Operation(summary = "Activate a sprint",
            description = "Activate a New sprint if the project has no other Active sprint.")
    SprintModel activate(@PathVariable("project-key") String key, @PathVariable int id) {
        return SprintModel.from(service.changeSprintState(key, id, true));
    }

    @PatchMapping("/{id}/close")
    @Operation(summary = "Close a sprint",
            description = "Close an Active sprint only when all its stories are Completed.")
    SprintModel close(@PathVariable("project-key") String key, @PathVariable int id) {
        return SprintModel.from(service.changeSprintState(key, id, false));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a sprint",
            description = "Delete the sprint within the specified project. Sprints with dependent stories cannot be deleted.")
    ResponseEntity<Void> delete(@PathVariable("project-key") String key, @PathVariable int id) {
        service.deleteSprint(key, id);
        return ResponseEntity.noContent().build();
    }
}
