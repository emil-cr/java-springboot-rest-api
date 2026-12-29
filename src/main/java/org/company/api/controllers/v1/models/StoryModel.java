package org.company.api.controllers.v1.models;

import org.company.api.Models.Story;

public record StoryModel(int id, String name, String description, String status, int projectId,
                         Integer sprintId, Integer storyPoints) {
    public static StoryModel from(Story story) {
        return new StoryModel(story.id(), story.name(), story.description(), story.status(),
                story.projectId(), story.sprintId(), story.storyPoints());
    }
}
