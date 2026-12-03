CREATE TABLE IF NOT EXISTS meal_template_catalog_state (
	user_id TEXT PRIMARY KEY,
	initialized_at INTEGER NOT NULL,
	ranges_initialized INTEGER NOT NULL DEFAULT 0
);
