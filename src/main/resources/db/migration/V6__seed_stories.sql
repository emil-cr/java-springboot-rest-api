INSERT INTO stories (name, description, status, project_id, sprint_id, story_points)
SELECT format('%s: Improve sprint planning #%s', project."Key", item.position),
    'As a team member, I want to track sprint progress so that progress stays visible.',
    CASE WHEN sprint."EndDate" < CURRENT_DATE THEN 'Closed'
         WHEN sprint."StartDate" <= CURRENT_DATE THEN 'Development'
         WHEN item.position % 2 = 0 THEN 'In preparation' ELSE 'New' END,
    sprint."ProjectId", sprint."Id", item.points
FROM "Sprints" sprint
JOIN "Projects" project ON project."Id" = sprint."ProjectId"
CROSS JOIN (VALUES (1, 20), (2, 13), (3, 8), (4, 5), (5, 3), (6, 1)) AS item(position, points);
