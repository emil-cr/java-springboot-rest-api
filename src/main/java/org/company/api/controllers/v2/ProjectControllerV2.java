package org.company.api.controllers.v2;

import java.net.URI;
import java.util.List;
import jakarta.validation.Valid;
import org.company.api.CatalogService;
import org.company.api.Models.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v2/projects")
public class ProjectControllerV2 {
    private final CatalogService service;
    public ProjectControllerV2(CatalogService service) { this.service = service; }

    @GetMapping({"", "/"})
    List<Project> list() { return service.projects(); }
    @GetMapping("/{key}")
    Project get(@PathVariable String key) { return service.project(key); }
    @PostMapping({"", "/"})
    ResponseEntity<Project> create(@Valid @RequestBody ProjectCreateV2 request) {
        Project project = service.createProject(request.key(), request.name(), request.description());
        return ResponseEntity.created(URI.create("/api/v2/projects/" + project.key())).body(project);
    }
    @PutMapping("/{key}")
    Project update(@PathVariable String key, @Valid @RequestBody ProjectUpdateV2 request) {
        return service.updateProject(key, request.name(), request.description());
    }
    @DeleteMapping("/{key}")
    ResponseEntity<Void> delete(@PathVariable String key) {
        service.deleteProject(key);
        return ResponseEntity.noContent().build();
    }
}
