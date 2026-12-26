ALTER TABLE contacts ADD `deductible` BIT(1) NOT NULL DEFAULT 0;
ALTER TABLE contacts ADD `deductible_amount` DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE contacts ADD `traffic_deductible` BIT(1) NOT NULL DEFAULT 0;
ALTER TABLE contacts ADD `traffic_deductible_amount` DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE contacts ADD `motor_deductible` BIT(1) NOT NULL DEFAULT 0;
ALTER TABLE contacts ADD `motor_deductible_amount` DECIMAL(12,2) NOT NULL DEFAULT 0.00;

insert into server_settings(settingKey, settingValue) values('jlawyer.server.database.version','3.6.0.72') ON DUPLICATE KEY UPDATE settingValue = '3.6.0.72';
commit;
