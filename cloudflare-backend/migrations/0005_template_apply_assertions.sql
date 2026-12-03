CREATE TABLE IF NOT EXISTS meal_template_apply_assertions (
	operation_id TEXT PRIMARY KEY,
	valid INTEGER NOT NULL CHECK (valid = 1)
);
