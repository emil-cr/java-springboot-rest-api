package org.company.api.controllers.v1;

import java.net.URI;
import java.util.List;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.company.api.CatalogService;
import org.company.api.Models.Story;
import org.company.api.controllers.v1.models.StoryAssignmentPayload;
import org.company.api.controllers.v1.models.StoryModel;
import org.company.api.controllers.v1.models.StoryPayload;
import org.company.api.controllers.v1.models.StoryStatusPayload;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/projects/{key}")
@Tag(name = "Stories v1", description = "Manage project stories, workflow status, and sprint assignments using the v1 API.")
public class StoryController {
    private final CatalogService service;
    public StoryController(CatalogService service) { this.service = service; }

    @GetMapping({"/stories", "/stories/"})
    @Operation(summary = "List stories", description = "Return the project's stories ordered by ID.")
    List<StoryModel> list(@PathVariable String key) {
        return service.stories(key).stream().map(StoryModel::from).toList();
    }

    @GetMapping("/sprints/{sprint-id}/stories")
    @Operation(summary = "List sprint stories",
            description = "Return stories assigned to the specified sprint within the project, ordered by ID.")
    List<StoryModel> sprintStories(@PathVariable String key, @PathVariable("sprint-id") int sprintId) {
        return service.sprintStories(key, sprintId).stream().map(StoryModel::from).toList();
    }

    @GetMapping("/stories/{id}")
    @Operation(summary = "Get a story", description = "Return the story identified by its ID within the specified project.")
    StoryModel get(@PathVariable String key, @PathVariable int id) { return StoryModel.from(service.story(key, id)); }

    @PostMapping({"/stories", "/stories/"})
    @Operation(summary = "Create a story",
            description = "Create a story in the New status, prefix its name with the project key, and return its resource location.")
    ResponseEntity<StoryModel> create(@PathVariable String key, @Valid @RequestBody StoryPayload request) {
        Story story = service.createStory(key, request.name(), request.description(), request.storyPoints());
        return ResponseEntity.created(URI.create("/api/v1/projects/" + key + "/stories/" + story.id()))
                .body(StoryModel.from(story));
    }

    @PutMapping("/stories/{id}")
    @Operation(summary = "Update a story",
            description = "Replace the story's name, description, and points while preserving its status and sprint assignment.")
    StoryModel update(@PathVariable String key, @PathVariable int id, @Valid @RequestBody StoryPayload request) {
        return StoryModel.from(service.updateStory(key, id, request.name(), request.description(), request.storyPoints()));
    }

    @PatchMapping("/stories/{id}/status")
    @Operation(summary = "Change story status",
            description = "Advance the story by one step: New, In preparation, Ready, Development, Test, Completed.")
    StoryModel status(@PathVariable String key, @PathVariable int id, @Valid @RequestBody StoryStatusPayload request) {
        return StoryModel.from(service.changeStatus(key, id, request.status()));
    }

    @PatchMapping("/stories/{id}/sprint")
    @Operation(summary = "Assign or unassign a sprint",
            description = "Assign a sprint from the same project, or explicitly set sprintId to null to unassign. "
                    + "Unassign before moving to another sprint. Closed sprint assignments cannot change.")
    StoryModel assign(@PathVariable String key, @PathVariable int id, @Valid @RequestBody StoryAssignmentPayload request) {
        return StoryModel.from(service.assignSprint(key, id, request.sprintId()));
    }

    @DeleteMapping("/stories/{id}")
    @Operation(summary = "Delete a story", description = "Delete the story identified by its ID within the specified project.")
    ResponseEntity<Void> delete(@PathVariable String key, @PathVariable int id) {
        service.deleteStory(key, id);
        return ResponseEntity.noContent().build();
    }
}
