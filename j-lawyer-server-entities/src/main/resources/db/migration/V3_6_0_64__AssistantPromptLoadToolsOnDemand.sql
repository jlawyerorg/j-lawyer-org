-- Per-prompt option for chats: send only the core AI tools and let the model load further tool
-- groups on demand (load_tools). Off by default, as not every model handles it reliably.
ALTER TABLE assistant_prompts ADD COLUMN load_tools_on_demand TINYINT(1) NOT NULL DEFAULT 0;

insert into server_settings(settingKey, settingValue) values('jlawyer.server.database.version','3.6.0.64') ON DUPLICATE KEY UPDATE settingValue = '3.6.0.64';
commit;
