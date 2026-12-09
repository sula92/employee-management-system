CREATE INDEX idx_employee_department_id ON employees (department_id);
CREATE INDEX idx_employee_last_name ON employees (lower(last_name));
CREATE INDEX idx_employee_salary ON employees (salary);
