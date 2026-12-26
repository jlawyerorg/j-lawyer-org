-- Scheduled Ingo prompts (OpenSpec change add-scheduled-ingo-prompts).
--
-- ai_prompt_schedules holds one row per schedule: its owner (whose identity and permissions every
-- run uses), the prompt and assistant configuration it runs, the trigger, the target and the tools
-- it may call without asking. next_run is the only column the poller looks at; it is recalculated
-- on the trigger's grid whenever a run is queued.
--
-- trigger_type: ONCE (run_once_at), DAILY (time_of_day + weekdays, 1=Monday..7=Sunday, comma
-- separated), MONTHLY (day_of_month + time_of_day), INTERVAL (interval_hours, anchored at
-- interval_anchor). time_of_day is HH:mm.
--
-- target_type: NONE, CASE (target_case_id), CASE_FILTER (case_tag_filter, exclude_archived),
-- DOCUMENT (target_document_id), NEW_DOCUMENTS (target_case_id or case_tag_filter, plus an
-- optional document_tag_filter). Tag filters are comma separated tag names. last_success_watermark
-- is the point in time up to which new documents have been processed.
--
-- ai_prompt_schedule_runs is the run queue and the run history at the same time. A row without
-- parent_id is a run of a schedule ("Lauf"): QUEUED when it is due, RUNNING while it is executed,
-- then SUCCESS, FAILED or SKIPPED. Each target a run processes gets a row of its own with the run as
-- parent_id. Server-wide at most one run is RUNNING at any time.
--
-- Deleting a schedule deletes its runs; chats a schedule produced keep their schedule_id, which is
-- deliberately not a foreign key.

CREATE TABLE ai_prompt_schedules (
`id` VARCHAR(50) BINARY NOT NULL,
`owner` VARCHAR(50) BINARY NOT NULL,
`name` VARCHAR(250) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
`prompt_id` VARCHAR(50) BINARY DEFAULT NULL,
`assistant_config_id` VARCHAR(50) BINARY DEFAULT NULL,
`active` TINYINT(1) NOT NULL DEFAULT 1,
`trigger_type` VARCHAR(20) BINARY NOT NULL,
`run_once_at` DATETIME DEFAULT NULL,
`time_of_day` VARCHAR(5) BINARY DEFAULT NULL,
`weekdays` VARCHAR(20) BINARY DEFAULT NULL,
`day_of_month` INT NOT NULL DEFAULT 1,
`interval_hours` INT NOT NULL DEFAULT 0,
`interval_anchor` DATETIME DEFAULT NULL,
`next_run` DATETIME DEFAULT NULL,
`target_type` VARCHAR(20) BINARY NOT NULL,
`target_case_id` VARCHAR(50) BINARY DEFAULT NULL,
`target_document_id` VARCHAR(50) BINARY DEFAULT NULL,
`case_tag_filter` VARCHAR(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL,
`document_tag_filter` VARCHAR(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL,
`exclude_archived` TINYINT(1) NOT NULL DEFAULT 1,
`allowed_tools` TEXT BINARY DEFAULT NULL,
`notify_on_success` TINYINT(1) NOT NULL DEFAULT 0,
`last_success_watermark` DATETIME DEFAULT NULL,
`consecutive_failures` INT NOT NULL DEFAULT 0,
`created` DATETIME DEFAULT NULL,
`last_modified` DATETIME DEFAULT NULL,
CONSTRAINT `pk_ai_prompt_schedules` PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8;

alter table ai_prompt_schedules add index `IDX_AIPROMPTSCHED_OWNER` (owner);
alter table ai_prompt_schedules add index `IDX_AIPROMPTSCHED_NEXTRUN` (active, next_run);
alter table ai_prompt_schedules add index `IDX_AIPROMPTSCHED_CASE` (target_case_id);
alter table ai_prompt_schedules add index `IDX_AIPROMPTSCHED_DOC` (target_document_id);
alter table ai_prompt_schedules add index `IDX_AIPROMPTSCHED_PROMPT` (prompt_id);

CREATE TABLE ai_prompt_schedule_runs (
`id` VARCHAR(50) BINARY NOT NULL,
`schedule_id` VARCHAR(50) BINARY NOT NULL,
`parent_id` VARCHAR(50) BINARY DEFAULT NULL,
`queued` DATETIME DEFAULT NULL,
`started` DATETIME DEFAULT NULL,
`finished` DATETIME DEFAULT NULL,
`status` VARCHAR(20) BINARY NOT NULL,
`target_type` VARCHAR(20) BINARY DEFAULT NULL,
`target_id` VARCHAR(50) BINARY DEFAULT NULL,
`target_label` VARCHAR(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL,
`chat_id` VARCHAR(50) BINARY DEFAULT NULL,
`tool_calls` INT NOT NULL DEFAULT 0,
`error_message` TEXT CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL,
CONSTRAINT `pk_ai_prompt_schedule_runs` PRIMARY KEY (`id`),
CONSTRAINT `fk_aipromptschedruns_schedule` FOREIGN KEY (schedule_id) REFERENCES ai_prompt_schedules(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8;

alter table ai_prompt_schedule_runs add index `IDX_AIPROMPTSCHEDRUNS_SCHED` (schedule_id, queued);
alter table ai_prompt_schedule_runs add index `IDX_AIPROMPTSCHEDRUNS_STATUS` (status, queued);
alter table ai_prompt_schedule_runs add index `IDX_AIPROMPTSCHEDRUNS_PARENT` (parent_id);
alter table ai_prompt_schedule_runs add index `IDX_AIPROMPTSCHEDRUNS_TARGET` (schedule_id, target_id, status);

ALTER TABLE ai_chats ADD COLUMN schedule_id VARCHAR(50) BINARY DEFAULT NULL;

-- prompts flagged scheduled_only run only from schedules; the client hides them from its menus
ALTER TABLE assistant_prompts ADD COLUMN scheduled_only TINYINT(1) NOT NULL DEFAULT 0;

insert into server_settings(settingKey, settingValue) values('jlawyer.server.database.version','3.6.0.68') ON DUPLICATE KEY UPDATE settingValue = '3.6.0.68';
commit;
