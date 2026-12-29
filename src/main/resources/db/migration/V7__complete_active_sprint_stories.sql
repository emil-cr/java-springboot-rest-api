UPDATE stories story SET status = 'Completed'
FROM "Sprints" sprint
WHERE story.sprint_id = sprint."Id" AND story.project_id = sprint."ProjectId"
    AND sprint."State" = 'Active' AND story.status <> 'Completed';
