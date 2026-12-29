package com.lifepilot.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v1 -> v2
 * - tasks: due_at (epoch ms) + due_has_time become due_date (epoch day, local) + due_minute,
 *   so a due date no longer shifts when the time zone changes. Adds reminder, repeat and
 *   postponed columns. SQLite cannot change columns in place, so the table is rebuilt and
 *   every row is copied.
 * - New tables: subtasks, tags, task_tags.
 *
 * The CREATE statements are copied from the exported schema (schemas/.../2.json); Room checks
 * the result against it when the database opens.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `tasks_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`title` TEXT NOT NULL, `description` TEXT NOT NULL, `category_id` INTEGER, " +
                "`priority` TEXT NOT NULL, `status` TEXT NOT NULL, `created_at` INTEGER NOT NULL, " +
                "`updated_at` INTEGER NOT NULL, `due_date` INTEGER, `due_minute` INTEGER, " +
                "`estimated_minutes` INTEGER, `completed_at` INTEGER, `reminder_minutes` INTEGER, " +
                "`recurrence_frequency` TEXT, `recurrence_interval` INTEGER NOT NULL DEFAULT 1, " +
                "`recurrence_days` INTEGER NOT NULL DEFAULT 0, `recurrence_month_day` INTEGER, " +
                "`postponed_count` INTEGER NOT NULL DEFAULT 0, " +
                "FOREIGN KEY(`category_id`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
        )
        db.execSQL(
            """
            INSERT INTO tasks_new (id, title, description, category_id, priority, status, created_at,
                updated_at, due_date, due_minute, estimated_minutes, completed_at)
            SELECT id, title, description, category_id, priority, status, created_at, updated_at,
                CASE WHEN due_at IS NULL THEN NULL
                     ELSE CAST(julianday(date(due_at / 1000, 'unixepoch', 'localtime')) - 2440587.5 AS INTEGER)
                END,
                CASE WHEN due_at IS NULL OR due_has_time = 0 THEN NULL
                     ELSE CAST(strftime('%H', due_at / 1000, 'unixepoch', 'localtime') AS INTEGER) * 60 +
                          CAST(strftime('%M', due_at / 1000, 'unixepoch', 'localtime') AS INTEGER)
                END,
                estimated_minutes, completed_at
            FROM tasks
            """.trimIndent(),
        )
        db.execSQL("DROP TABLE tasks")
        db.execSQL("ALTER TABLE tasks_new RENAME TO tasks")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_category_id` ON `tasks` (`category_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_status` ON `tasks` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_due_date` ON `tasks` (`due_date`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `subtasks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`task_id` INTEGER NOT NULL, `title` TEXT NOT NULL, `is_done` INTEGER NOT NULL, " +
                "`position` INTEGER NOT NULL, FOREIGN KEY(`task_id`) REFERENCES `tasks`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_subtasks_task_id` ON `subtasks` (`task_id`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `tags` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `task_tags` (`task_id` INTEGER NOT NULL, `tag_id` INTEGER NOT NULL, " +
                "PRIMARY KEY(`task_id`, `tag_id`), " +
                "FOREIGN KEY(`task_id`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`tag_id`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_task_tags_tag_id` ON `task_tags` (`tag_id`)")
    }
}

/**
 * v2 -> v3: reminder state on tasks. Both columns are nullable, so adding them keeps every row
 * as it was; existing tasks simply have no snooze and no reminder shown yet.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `tasks` ADD COLUMN `snoozed_until` INTEGER")
        db.execSQL("ALTER TABLE `tasks` ADD COLUMN `last_reminder_at` INTEGER")
    }
}

/**
 * v3 -> v4: goals, milestones, habits, habit check-ins and focus sessions; tasks get an optional
 * goal link. New tables only, plus one nullable column, so every existing row stays as it was.
 * CREATE statements match the exported schema (schemas/.../4.json).
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                "`description` TEXT NOT NULL, `target_date` INTEGER, `color_argb` INTEGER, `status` TEXT NOT NULL, " +
                "`created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `completed_at` INTEGER)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_goals_status` ON `goals` (`status`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `milestones` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `goal_id` INTEGER NOT NULL, " +
                "`title` TEXT NOT NULL, `target_date` INTEGER, `is_done` INTEGER NOT NULL, `position` INTEGER NOT NULL, " +
                "FOREIGN KEY(`goal_id`) REFERENCES `goals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_milestones_goal_id` ON `milestones` (`goal_id`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `habits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                "`frequency` TEXT NOT NULL, `days` INTEGER NOT NULL DEFAULT 0, `times_per_week` INTEGER NOT NULL DEFAULT 1, " +
                "`reminder_minute` INTEGER, `color_argb` INTEGER, `created_at` INTEGER NOT NULL, " +
                "`archived` INTEGER NOT NULL DEFAULT 0, `last_reminder_at` INTEGER)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `habit_checks` (`habit_id` INTEGER NOT NULL, `date` INTEGER NOT NULL, " +
                "PRIMARY KEY(`habit_id`, `date`), FOREIGN KEY(`habit_id`) REFERENCES `habits`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `focus_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL, " +
                "`task_id` INTEGER, `started_at` INTEGER NOT NULL, `planned_minutes` INTEGER NOT NULL, `ended_at` INTEGER, " +
                "`completed` INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(`task_id`) REFERENCES `tasks`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE SET NULL )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_focus_sessions_task_id` ON `focus_sessions` (`task_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_focus_sessions_started_at` ON `focus_sessions` (`started_at`)")
        // SQLite allows a REFERENCES clause on an added column when its default is NULL.
        db.execSQL("ALTER TABLE `tasks` ADD COLUMN `goal_id` INTEGER REFERENCES `goals`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_goal_id` ON `tasks` (`goal_id`)")
    }
}

/** Phase 5: projects (with milestones) and notes; tasks can belong to a project. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `projects` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                "`description` TEXT NOT NULL, `start_date` INTEGER, `deadline` INTEGER, `status` TEXT NOT NULL, " +
                "`color_argb` INTEGER, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `completed_at` INTEGER)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_projects_status` ON `projects` (`status`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `project_milestones` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`project_id` INTEGER NOT NULL, `title` TEXT NOT NULL, `target_date` INTEGER, `is_done` INTEGER NOT NULL, " +
                "`position` INTEGER NOT NULL, FOREIGN KEY(`project_id`) REFERENCES `projects`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_project_milestones_project_id` ON `project_milestones` (`project_id`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `notes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                "`body` TEXT NOT NULL, `category_id` INTEGER, `task_id` INTEGER, `project_id` INTEGER, " +
                "`pinned` INTEGER NOT NULL DEFAULT 0, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, " +
                "FOREIGN KEY(`category_id`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , " +
                "FOREIGN KEY(`task_id`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , " +
                "FOREIGN KEY(`project_id`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_category_id` ON `notes` (`category_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_task_id` ON `notes` (`task_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_project_id` ON `notes` (`project_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_updated_at` ON `notes` (`updated_at`)")
        db.execSQL("ALTER TABLE `tasks` ADD COLUMN `project_id` INTEGER REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_project_id` ON `tasks` (`project_id`)")
    }
}

/** Phase 6: what the assistant remembers, and chat history. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `memories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `text` TEXT NOT NULL, " +
                "`created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memories_updated_at` ON `memories` (`updated_at`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `conversations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                "`created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_conversations_updated_at` ON `conversations` (`updated_at`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`conversation_id` INTEGER NOT NULL, `role` TEXT NOT NULL, `text` TEXT NOT NULL, `created_at` INTEGER NOT NULL, " +
                "`action_label` TEXT, FOREIGN KEY(`conversation_id`) REFERENCES `conversations`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_conversation_id` ON `messages` (`conversation_id`)")
    }
}

/**
 * v6 -> v7: money (Phase 7). New tables only: money_categories, money_entries, savings_goals,
 * savings_deposits. Nothing existing changes.
 */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `money_categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                "`type` TEXT NOT NULL, `monthly_budget` INTEGER, `position` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_categories_type` ON `money_categories` (`type`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `money_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, " +
                "`amount` INTEGER NOT NULL, `category_id` INTEGER, `note` TEXT NOT NULL, `date` INTEGER NOT NULL, " +
                "`created_at` INTEGER NOT NULL, FOREIGN KEY(`category_id`) REFERENCES `money_categories`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE SET NULL )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_entries_category_id` ON `money_entries` (`category_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_entries_date` ON `money_entries` (`date`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `savings_goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                "`target` INTEGER NOT NULL, `deadline` INTEGER, `created_at` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `savings_deposits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `goal_id` INTEGER NOT NULL, " +
                "`amount` INTEGER NOT NULL, `date` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, " +
                "FOREIGN KEY(`goal_id`) REFERENCES `savings_goals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_deposits_goal_id` ON `savings_deposits` (`goal_id`)")
    }
}

/**
 * v7 -> v8: lifestyle (Phase 7): water_intake, exercise_sessions, sleep_logs, medications,
 * medication_doses. New tables only; nothing existing changes.
 */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        listOf(
            "CREATE TABLE IF NOT EXISTS `water_intake` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` INTEGER NOT NULL, `amount_ml` INTEGER NOT NULL, `created_at` INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_water_intake_date` ON `water_intake` (`date`)",
            "CREATE TABLE IF NOT EXISTS `exercise_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` INTEGER NOT NULL, `kind` TEXT NOT NULL, `minutes` INTEGER NOT NULL, `note` TEXT NOT NULL, `created_at` INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_exercise_sessions_date` ON `exercise_sessions` (`date`)",
            "CREATE TABLE IF NOT EXISTS `sleep_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` INTEGER NOT NULL, `bedtime_minute` INTEGER NOT NULL, `wake_minute` INTEGER NOT NULL, `created_at` INTEGER NOT NULL)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_sleep_logs_date` ON `sleep_logs` (`date`)",
            "CREATE TABLE IF NOT EXISTS `medications` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `dose` TEXT NOT NULL, `times` TEXT NOT NULL, `active` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `last_reminder_at` INTEGER)",
            "CREATE TABLE IF NOT EXISTS `medication_doses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `medication_id` INTEGER NOT NULL, `date` INTEGER NOT NULL, `minute` INTEGER NOT NULL, `taken_at` INTEGER NOT NULL, FOREIGN KEY(`medication_id`) REFERENCES `medications`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_medication_doses_medication_id_date_minute` ON `medication_doses` (`medication_id`, `date`, `minute`)",
            "CREATE INDEX IF NOT EXISTS `index_medication_doses_date` ON `medication_doses` (`date`)",
        ).forEach(db::execSQL)
    }
}

/** v8 -> v9: documents (Phase 9): documents and document_chunks. New tables only. */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        listOf(
            "CREATE TABLE IF NOT EXISTS `documents` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `kind` TEXT NOT NULL, `size_bytes` INTEGER NOT NULL, `page_count` INTEGER, `char_count` INTEGER NOT NULL, `added_at` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `document_chunks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `document_id` INTEGER NOT NULL, `position` INTEGER NOT NULL, `text` TEXT NOT NULL, `page` INTEGER, FOREIGN KEY(`document_id`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_document_chunks_document_id_position` ON `document_chunks` (`document_id`, `position`)",
        ).forEach(db::execSQL)
    }
}

/** v9 -> v10: messages remember if they were spoken (voice history, Phase 10). Older ones count as typed. */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `messages` ADD COLUMN `by_voice` INTEGER NOT NULL DEFAULT 0")
    }
}

val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10)
