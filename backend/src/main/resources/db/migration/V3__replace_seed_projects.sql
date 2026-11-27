UPDATE projects
SET active = FALSE
WHERE code IN ('TIMESHEET-APP', 'INTERNAL-OPS', 'CLIENT-ALPHA', 'CLIENT-BETA');

INSERT INTO projects (code, name, active)
VALUES
    ('PRODUCT-OPERATION', 'Product Operation', TRUE),
    ('ADMINISTRATION', 'Administration', TRUE),
    ('DATA-ANALYTICS', 'Data Analytics', TRUE),
    ('ENGINEERING', 'Engineering', TRUE);
