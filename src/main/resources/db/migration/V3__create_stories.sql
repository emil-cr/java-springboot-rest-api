CREATE TABLE stories (
    id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name varchar(200) NOT NULL,
    description text NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'New',
    project_id integer NOT NULL,
    sprint_id integer,
    story_points integer,
    CONSTRAINT stories_valid_status CHECK (status IN ('New', 'In preparation', 'Ready', 'Development', 'Test', 'Completed', 'Closed')),
    CONSTRAINT stories_valid_points CHECK (story_points IN (1, 2, 3, 5, 8, 13, 20)),
    CONSTRAINT fk_stories_project FOREIGN KEY (project_id) REFERENCES "Projects" ("Id") ON DELETE RESTRICT,
    CONSTRAINT fk_stories_sprint FOREIGN KEY (sprint_id, project_id) REFERENCES "Sprints" ("Id", "ProjectId") ON DELETE RESTRICT
);
CREATE INDEX "IX_stories_project_id" ON stories (project_id);
CREATE INDEX "IX_stories_sprint_id_project_id" ON stories (sprint_id, project_id);
