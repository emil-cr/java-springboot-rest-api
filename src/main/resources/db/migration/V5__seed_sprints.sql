INSERT INTO "Sprints" ("Name", "StartDate", "EndDate", "State", "ProjectId")
SELECT sprint.name, sprint.start_date, sprint.start_date + 13,
    CASE WHEN CURRENT_DATE < sprint.start_date THEN 'New'
         WHEN CURRENT_DATE > sprint.start_date + 13 THEN 'Closed' ELSE 'Active' END,
    project."Id"
FROM (VALUES
    ('Guinness', DATE '2026-11-03'), ('Pilsner Urquell', DATE '2026-11-17'),
    ('Heineken', DATE '2026-12-01'), ('Peroni', DATE '2026-12-15'),
    ('Asahi', DATE '2026-12-29'), ('Corona', DATE '2027-01-12'),
    ('Stella Artois', DATE '2027-01-26'), ('Chimay', DATE '2027-02-09'),
    ('Duvel', DATE '2027-02-23'), ('Sierra Nevada Pale Ale', DATE '2027-03-09'),
    ('Leffe Blonde', DATE '2027-03-23')
) AS sprint(name, start_date)
JOIN "Projects" project ON project."Key" = 'DNAPI'
ORDER BY sprint.start_date;
