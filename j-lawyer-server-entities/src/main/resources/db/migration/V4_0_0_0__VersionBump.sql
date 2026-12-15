insert into server_settings(settingKey, settingValue) values('jlawyer.server.database.version','4.0.0.0') ON DUPLICATE KEY UPDATE settingValue     = '4.0.0.0';
commit;
