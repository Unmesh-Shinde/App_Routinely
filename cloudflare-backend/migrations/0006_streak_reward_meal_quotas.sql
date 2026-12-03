CREATE TABLE IF NOT EXISTS meal_edit_bonus_quotas (
	user_id TEXT NOT NULL,
	meal_id TEXT NOT NULL,
	used INTEGER NOT NULL DEFAULT 0 CHECK (used BETWEEN 0 AND 1),
	updated_at INTEGER NOT NULL,
	PRIMARY KEY (user_id, meal_id)
);

CREATE TABLE IF NOT EXISTS meal_replacement_bonus_quotas (
	user_id TEXT NOT NULL,
	meal_date TEXT NOT NULL,
	category TEXT NOT NULL,
	used INTEGER NOT NULL DEFAULT 0 CHECK (used BETWEEN 0 AND 1),
	updated_at INTEGER NOT NULL,
	PRIMARY KEY (user_id, meal_date, category)
);
