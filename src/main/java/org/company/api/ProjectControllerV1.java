package org.company.api;

import java.net.URI;
import java.util.List;
import jakarta.validation.Valid;
import org.company.api.Models.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/projects")
public class ProjectControllerV1 {
    private final CatalogService service;
    public ProjectControllerV1(CatalogService service) { this.service = service; }

    @GetMapping({"", "/"})
    List<ProjectV1> list() { return service.projects().stream().map(Project::v1).toList(); }
    @GetMapping("/{key}")
    ProjectV1 get(@PathVariable String key) { return service.project(key).v1(); }
    @PostMapping({"", "/"})
    ResponseEntity<ProjectV1> create(@Valid @RequestBody ProjectCreateV1 request) {
        Project project = service.createProject(request.key(), request.displayName(), request.description());
        return ResponseEntity.created(URI.create("/api/v1/projects/" + project.key())).body(project.v1());
    }
    @PutMapping("/{key}")
    ProjectV1 update(@PathVariable String key, @Valid @RequestBody ProjectUpdateV1 request) {
        return service.updateProject(key, request.displayName(), request.description()).v1();
    }
    @DeleteMapping("/{key}")
    ResponseEntity<Void> delete(@PathVariable String key) {
        service.deleteProject(key);
        return ResponseEntity.noContent().build();
    }
}
