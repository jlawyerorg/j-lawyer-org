alter table mailbox_setup drop column token_refresh;

insert into server_settings(settingKey, settingValue) values('jlawyer.server.database.version','4.1.0.1') ON DUPLICATE KEY UPDATE settingValue = '4.1.0.1';
commit;
