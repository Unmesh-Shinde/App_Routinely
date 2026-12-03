ALTER TABLE meal_day_quotas ADD COLUMN meal_additions INTEGER NOT NULL DEFAULT 0;
ALTER TABLE meal_day_quotas ADD COLUMN replacement_additions INTEGER NOT NULL DEFAULT 0;
