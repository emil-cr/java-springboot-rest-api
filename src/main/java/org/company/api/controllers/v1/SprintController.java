package org.company.api.controllers.v1;

import java.net.URI;
import java.util.List;
import jakarta.validation.Valid;
import org.company.api.CatalogService;
import org.company.api.Models.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/projects/{key}/sprints")
public class SprintController {
    private final CatalogService service;
    public SprintController(CatalogService service) { this.service = service; }

    @GetMapping({"", "/"})
    List<Sprint> list(@PathVariable String key) { return service.sprints(key); }
    @GetMapping("/{id}")
    Sprint get(@PathVariable String key, @PathVariable int id) { return service.sprint(key, id); }
    @PostMapping({"", "/"})
    ResponseEntity<Sprint> create(@PathVariable String key, @Valid @RequestBody SprintRequest request) {
        Sprint sprint = service.createSprint(key, request);
        return ResponseEntity.created(URI.create("/api/v1/projects/" + key + "/sprints/" + sprint.id())).body(sprint);
    }
    @PutMapping("/{id}")
    Sprint update(@PathVariable String key, @PathVariable int id, @Valid @RequestBody SprintRequest request) {
        return service.updateSprint(key, id, request);
    }
    @PatchMapping("/{id}/activate")
    Sprint activate(@PathVariable String key, @PathVariable int id) { return service.changeSprintState(key, id, true); }
    @PatchMapping("/{id}/close")
    Sprint close(@PathVariable String key, @PathVariable int id) { return service.changeSprintState(key, id, false); }
    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable String key, @PathVariable int id) {
        service.deleteSprint(key, id);
        return ResponseEntity.noContent().build();
    }
}
