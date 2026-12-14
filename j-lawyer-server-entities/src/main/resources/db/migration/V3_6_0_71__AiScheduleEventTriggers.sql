-- Event triggers for scheduled prompts (new e-mail, new beA message, new scan): optional restriction
-- to mailboxes (ids) or beA postboxes (SAFE ids), comma separated; empty = all accessible ones.
alter table ai_prompt_schedules add column `source_filter` VARCHAR(2000) DEFAULT NULL;

insert into server_settings(settingKey, settingValue) values('jlawyer.server.database.version','3.6.0.71') ON DUPLICATE KEY UPDATE settingValue = '3.6.0.71';
commit;
