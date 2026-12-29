package org.company.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.company.api.Models.*;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CatalogService {
    private static final String PROJECTS = """
            SELECT "Id", "Key", "Name", "Description", created_at FROM "Projects"
            """;
    private static final String SPRINTS = """
            SELECT "Id", "Name", "StartDate", "EndDate", "State", "ProjectId" FROM "Sprints"
            """;
    private static final String STORIES = "SELECT id, name, description, status, project_id, sprint_id, story_points FROM stories";
    private static final List<String> STATUSES = List.of("New", "In preparation", "Ready", "Development", "Test", "Completed");
    private static final RowMapper<Project> PROJECT = (rs, row) -> new Project(rs.getInt("Id"), rs.getString("Key"),
            rs.getString("Name"), rs.getString("Description"), rs.getTimestamp("created_at").toInstant());
    private static final RowMapper<Sprint> SPRINT = (rs, row) -> new Sprint(rs.getInt("Id"), rs.getString("Name"),
            rs.getObject("StartDate", java.time.LocalDate.class), rs.getObject("EndDate", java.time.LocalDate.class),
            rs.getString("State"), rs.getInt("ProjectId"));
    private static final RowMapper<Story> STORY = (rs, row) -> new Story(rs.getInt("id"), rs.getString("name"),
            rs.getString("description"), rs.getString("status"), rs.getInt("project_id"),
            rs.getObject("sprint_id", Integer.class), rs.getObject("story_points", Integer.class));
    private final JdbcClient db;
    private final SprintMessaging messaging;

    public CatalogService(JdbcClient db, SprintMessaging messaging) {
        this.db = db;
        this.messaging = messaging;
    }

    public List<Project> projects() {
        return db.sql(PROJECTS + " ORDER BY \"Id\"").query(PROJECT).list();
    }

    public Project project(String key) {
        return db.sql(PROJECTS + " WHERE \"Key\" = ?").param(key).query(PROJECT).optional()
                .orElseThrow(() -> ApiException.notFound("Project"));
    }

    private Project lockProject(String key) {
        return db.sql(PROJECTS + " WHERE \"Key\" = ? FOR UPDATE").param(key).query(PROJECT).optional()
                .orElseThrow(() -> ApiException.notFound("Project"));
    }

    public Project createProject(String key, String name, String description) {
        int id = db.sql("""
                INSERT INTO "Projects" ("Key", "Name", "Description") VALUES (?, ?, ?) RETURNING "Id"
                """).params(key, name, description).query(Integer.class).single();
        return db.sql(PROJECTS + " WHERE \"Id\" = ?").param(id).query(PROJECT).single();
    }

    public Project updateProject(String key, String name, String description) {
        lockProject(key);
        db.sql("""
                UPDATE "Projects" SET "Name" = ?, "Description" = ? WHERE "Key" = ?
                """).params(name, description, key).update();
        return project(key);
    }

    public void deleteProject(String key) {
        lockProject(key);
        db.sql("DELETE FROM \"Projects\" WHERE \"Key\" = ?").param(key).update();
    }

    public List<Sprint> sprints(String key) {
        return db.sql(SPRINTS + " WHERE \"ProjectId\" = ? ORDER BY \"Id\"").param(project(key).id()).query(SPRINT).list();
    }

    public Sprint sprint(String key, int id) {
        return sprint(project(key).id(), id);
    }

    private Sprint sprint(int projectId, int id) {
        return db.sql(SPRINTS + " WHERE \"ProjectId\" = ? AND \"Id\" = ?").params(projectId, id)
                .query(SPRINT).optional().orElseThrow(() -> ApiException.notFound("Sprint"));
    }

    public Sprint createSprint(String key, String name, LocalDate startDate, LocalDate endDate) {
        int projectId = lockProject(key).id();
        int id = db.sql("""
                INSERT INTO "Sprints" ("Name", "StartDate", "EndDate", "State", "ProjectId")
                VALUES (?, ?, ?, 'New', ?) RETURNING "Id"
                """).params(name, startDate, endDate, projectId).query(Integer.class).single();
        return sprint(projectId, id);
    }

    public Sprint updateSprint(String key, int id, String name, LocalDate startDate, LocalDate endDate) {
        int projectId = lockProject(key).id();
        sprint(projectId, id);
        db.sql("""
                UPDATE "Sprints" SET "Name" = ?, "StartDate" = ?, "EndDate" = ? WHERE "ProjectId" = ? AND "Id" = ?
                """).params(name, startDate, endDate, projectId, id).update();
        return sprint(projectId, id);
    }

    public Sprint changeSprintState(String key, int id, boolean activate) {
        int projectId = lockProject(key).id();
        Sprint sprint = sprint(projectId, id);
        String expected = activate ? "New" : "Active";
        String target = activate ? "Active" : "Closed";
        if (!expected.equals(sprint.state())) {
            throw ApiException.conflict("Only a " + expected + " sprint can be " + (activate ? "activated." : "closed."));
        }
        if (activate && db.sql("""
                SELECT EXISTS (SELECT 1 FROM "Sprints" WHERE "ProjectId" = ? AND "State" = 'Active')
                """).param(projectId).query(Boolean.class).single()) {
            throw ApiException.conflict("This project already has an Active sprint.");
        }
        if (!activate && db.sql("""
                SELECT EXISTS (SELECT 1 FROM stories WHERE project_id = ? AND sprint_id = ? AND status <> 'Completed')
                """).params(projectId, id).query(Boolean.class).single()) {
            throw ApiException.conflict("All stories in the sprint must be Completed before it can be closed.");
        }
        messaging.publish(id, projectId, expected, target);
        db.sql("""
                UPDATE "Sprints" SET "State" = ? WHERE "ProjectId" = ? AND "Id" = ?
                """).params(target, projectId, id).update();
        return sprint(projectId, id);
    }

    public void deleteSprint(String key, int id) {
        int projectId = lockProject(key).id();
        sprint(projectId, id);
        db.sql("DELETE FROM \"Sprints\" WHERE \"ProjectId\" = ? AND \"Id\" = ?").params(projectId, id).update();
    }

    public List<Story> stories(String key) {
        return db.sql(STORIES + " WHERE project_id = ? ORDER BY id").param(project(key).id()).query(STORY).list();
    }

    public List<Story> sprintStories(String key, int sprintId) {
        Sprint sprint = sprint(key, sprintId);
        return db.sql(STORIES + " WHERE project_id = ? AND sprint_id = ? ORDER BY id")
                .params(sprint.projectId(), sprintId).query(STORY).list();
    }

    public Story story(String key, int id) {
        return story(project(key).id(), id);
    }

    private Story story(int projectId, int id) {
        return db.sql(STORIES + " WHERE project_id = ? AND id = ?").params(projectId, id).query(STORY).optional()
                .orElseThrow(() -> ApiException.notFound("Story"));
    }

    private String prefixName(String key, String name) {
        String prefix = key + ": ";
        String prefixed = name.startsWith(prefix) ? name : prefix + name;
        if (prefixed.length() > 200) {
            throw ApiException.invalid("The story name must be at most 200 characters including the project key prefix.");
        }
        return prefixed;
    }

    public Story createStory(String key, String name, String description, Integer storyPoints) {
        String prefixedName = prefixName(key, name);
        int projectId = lockProject(key).id();
        int id = db.sql("""
                INSERT INTO stories (name, description, project_id, story_points) VALUES (:name, :description, :project, :points)
                RETURNING id
                """).param("name", prefixedName).param("description", description).param("project", projectId)
                .param("points", storyPoints, java.sql.Types.INTEGER).query(Integer.class).single();
        return story(projectId, id);
    }

    public Story updateStory(String key, int id, String name, String description, Integer storyPoints) {
        String prefixedName = prefixName(key, name);
        int projectId = lockProject(key).id();
        story(projectId, id);
        db.sql("""
                UPDATE stories SET name = :name, description = :description, story_points = :points
                WHERE project_id = :project AND id = :id
                """).param("name", prefixedName).param("description", description)
                .param("points", storyPoints, java.sql.Types.INTEGER).param("project", projectId).param("id", id).update();
        return story(projectId, id);
    }

    public Story changeStatus(String key, int id, String target) {
        int projectId = lockProject(key).id();
        Story story = story(projectId, id);
        int current = STATUSES.indexOf(story.status());
        if (current < 0 || current == STATUSES.size() - 1 || !STATUSES.get(current + 1).equals(target)) {
            throw ApiException.conflict("Cannot change story status from '" + story.status() + "' to '" + target + "'.");
        }
        int updated = db.sql("UPDATE stories SET status = ? WHERE project_id = ? AND id = ? AND status = ?")
                .params(target, projectId, id, story.status()).update();
        if (updated != 1) {
            throw ApiException.conflict("The story's status changed concurrently.");
        }
        return story(projectId, id);
    }

    public Story assignSprint(String key, int id, Integer sprintId) {
        int projectId = lockProject(key).id();
        Story story = db.sql(STORIES + " WHERE project_id = ? AND id = ? FOR UPDATE")
                .params(projectId, id).query(STORY).optional().orElseThrow(() -> ApiException.notFound("Story"));
        if (Objects.equals(story.sprintId(), sprintId)) {
            return story;
        }
        if (story.sprintId() != null && sprintId != null) {
            throw ApiException.conflict("Unassign the story before assigning it to another sprint.");
        }
        int affectedId = story.sprintId() == null ? sprintId : story.sprintId();
        Sprint sprint = db.sql(SPRINTS + " WHERE \"ProjectId\" = ? AND \"Id\" = ?").params(projectId, affectedId)
                .query(SPRINT).optional().orElseThrow(() -> ApiException.invalid("The sprint must belong to the story's project."));
        if ("Closed".equals(sprint.state())) {
            throw ApiException.conflict("Stories cannot be assigned to or unassigned from a closed sprint.");
        }
        db.sql("UPDATE stories SET sprint_id = :sprint WHERE project_id = :project AND id = :id")
                .param("sprint", sprintId, java.sql.Types.INTEGER).param("project", projectId).param("id", id).update();
        return story(projectId, id);
    }

    public void deleteStory(String key, int id) {
        int projectId = lockProject(key).id();
        if (db.sql("DELETE FROM stories WHERE project_id = ? AND id = ?").params(projectId, id).update() != 1) {
            throw ApiException.notFound("Story");
        }
    }
}
