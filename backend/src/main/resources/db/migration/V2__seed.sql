INSERT INTO users (name, email, password_hash, role, active)
VALUES
    (
        'Timesheet Admin',
        'admin@example.test',
        '$2a$10$Hue9z/2wFZLhoU0knxEKLOMvew/bWPymgm8.jSN4PlDrVxUwI4dMa',
        'ADMIN',
        TRUE
    ),
    (
        'Demo User One',
        'user1@example.test',
        '$2a$10$WiS3gXqxIOvZjK5Tu4iiWOTRafy8swOOdUjGLp5P5GznGHh/nH436',
        'USER',
        TRUE
    ),
    (
        'Demo User Two',
        'user2@example.test',
        '$2a$10$WiS3gXqxIOvZjK5Tu4iiWOTRafy8swOOdUjGLp5P5GznGHh/nH436',
        'USER',
        TRUE
    );

INSERT INTO projects (code, name, active)
VALUES
    ('TIMESHEET-APP', 'Timesheet Application', TRUE),
    ('INTERNAL-OPS', 'Internal Operations', TRUE),
    ('CLIENT-ALPHA', 'Client Alpha', TRUE),
    ('CLIENT-BETA', 'Client Beta', TRUE);
