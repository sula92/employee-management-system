INSERT INTO employees (first_name, last_name, email, department_id, created_at, updated_at, version)
VALUES
    ('Alice', 'Demo', 'alice@example.com', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    ('Bob', 'Demo', 'bob@example.com', 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0),
    ('Charlie', 'Demo', 'charlie@example.com', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0);
