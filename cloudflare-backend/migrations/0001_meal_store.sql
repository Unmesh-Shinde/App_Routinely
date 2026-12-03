CREATE TABLE IF NOT EXISTS meal_days (
	user_id TEXT NOT NULL,
	meal_date TEXT NOT NULL,
	revision INTEGER NOT NULL DEFAULT 0,
	meals_json TEXT NOT NULL DEFAULT '[]',
	updated_at INTEGER NOT NULL,
	PRIMARY KEY (user_id, meal_date)
);

CREATE TABLE IF NOT EXISTS meal_templates (
	user_id TEXT NOT NULL,
	template_id TEXT NOT NULL,
	template_json TEXT NOT NULL,
	updated_at INTEGER NOT NULL,
	PRIMARY KEY (user_id, template_id)
);

CREATE TABLE IF NOT EXISTS applied_meal_template_ranges (
	user_id TEXT NOT NULL,
	range_id TEXT NOT NULL,
	template_id TEXT NOT NULL,
	start_date TEXT NOT NULL,
	end_date TEXT NOT NULL,
	range_json TEXT NOT NULL,
	PRIMARY KEY (user_id, range_id)
);

CREATE INDEX IF NOT EXISTS applied_meal_template_ranges_user_dates
	ON applied_meal_template_ranges (user_id, start_date, end_date);

CREATE TABLE IF NOT EXISTS meal_day_quotas (
	user_id TEXT NOT NULL,
	meal_date TEXT NOT NULL,
	category TEXT NOT NULL,
	manual_total INTEGER NOT NULL DEFAULT 0,
	add_estimates INTEGER NOT NULL DEFAULT 0,
	edit_estimates INTEGER NOT NULL DEFAULT 0,
	replacement_estimates INTEGER NOT NULL DEFAULT 0,
	updated_at INTEGER NOT NULL,
	PRIMARY KEY (user_id, meal_date, category)
);

CREATE TABLE IF NOT EXISTS meal_edit_quotas (
	user_id TEXT NOT NULL,
	meal_id TEXT NOT NULL,
	used INTEGER NOT NULL DEFAULT 0,
	updated_at INTEGER NOT NULL,
	PRIMARY KEY (user_id, meal_id)
);

CREATE TABLE IF NOT EXISTS meal_operations (
	user_id TEXT NOT NULL,
	operation_id TEXT NOT NULL,
	action TEXT NOT NULL,
	meal_date TEXT NOT NULL,
	status TEXT NOT NULL,
	error_code TEXT,
	result_json TEXT,
	created_at INTEGER NOT NULL,
	PRIMARY KEY (user_id, operation_id)
);

CREATE INDEX IF NOT EXISTS meal_operations_user_date
	ON meal_operations (user_id, meal_date, created_at);

CREATE TABLE IF NOT EXISTS meal_streak_activity (
	user_id TEXT NOT NULL,
	meal_date TEXT NOT NULL,
	primary_logged INTEGER NOT NULL DEFAULT 0,
	edited INTEGER NOT NULL DEFAULT 0,
	deleted INTEGER NOT NULL DEFAULT 0,
	updated_at INTEGER NOT NULL,
	PRIMARY KEY (user_id, meal_date)
);

CREATE TABLE IF NOT EXISTS meal_streak_rewards (
	user_id TEXT NOT NULL,
	reward_type TEXT NOT NULL,
	start_date TEXT NOT NULL,
	end_date TEXT NOT NULL,
	PRIMARY KEY (user_id, reward_type, start_date)
);
