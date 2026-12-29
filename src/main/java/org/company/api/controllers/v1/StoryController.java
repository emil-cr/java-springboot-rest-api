package org.company.api.controllers.v1;

import java.net.URI;
import java.util.List;
import jakarta.validation.Valid;
import org.company.api.CatalogService;
import org.company.api.Models.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/projects/{key}")
public class StoryController {
    private final CatalogService service;
    public StoryController(CatalogService service) { this.service = service; }

    @GetMapping({"/stories", "/stories/"})
    List<Story> list(@PathVariable String key) { return service.stories(key); }
    @GetMapping("/sprints/{sprintId}/stories")
    List<Story> sprintStories(@PathVariable String key, @PathVariable int sprintId) {
        return service.sprintStories(key, sprintId);
    }
    @GetMapping("/stories/{id}")
    Story get(@PathVariable String key, @PathVariable int id) { return service.story(key, id); }
    @PostMapping({"/stories", "/stories/"})
    ResponseEntity<Story> create(@PathVariable String key, @Valid @RequestBody StoryRequest request) {
        Story story = service.createStory(key, request);
        return ResponseEntity.created(URI.create("/api/v1/projects/" + key + "/stories/" + story.id())).body(story);
    }
    @PutMapping("/stories/{id}")
    Story update(@PathVariable String key, @PathVariable int id, @Valid @RequestBody StoryRequest request) {
        return service.updateStory(key, id, request);
    }
    @PatchMapping("/stories/{id}/status")
    Story status(@PathVariable String key, @PathVariable int id, @Valid @RequestBody StatusRequest request) {
        return service.changeStatus(key, id, request.status());
    }
    @PatchMapping("/stories/{id}/sprint")
    Story assign(@PathVariable String key, @PathVariable int id, @Valid @RequestBody AssignmentRequest request) {
        return service.assignSprint(key, id, request.sprintId());
    }
    @DeleteMapping("/stories/{id}")
    ResponseEntity<Void> delete(@PathVariable String key, @PathVariable int id) {
        service.deleteStory(key, id);
        return ResponseEntity.noContent().build();
    }
}
