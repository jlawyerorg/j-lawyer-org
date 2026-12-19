ALTER TABLE mailbox_setup ADD `reply_to` VARCHAR(500) DEFAULT NULL;

insert into server_settings(settingKey, settingValue) values('jlawyer.server.database.version','4.0.0.1') ON DUPLICATE KEY UPDATE settingValue = '4.0.0.1';
commit;
