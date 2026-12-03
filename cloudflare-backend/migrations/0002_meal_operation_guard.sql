ALTER TABLE meal_days ADD COLUMN last_operation_id TEXT;
ALTER TABLE meal_day_quotas ADD COLUMN replacement_available INTEGER NOT NULL DEFAULT 0;
ALTER TABLE meal_edit_quotas ADD COLUMN bonus_used INTEGER NOT NULL DEFAULT 0;
