-- The bulk export of invoice documents (Finanzen -> Rechnungsdokumente exportieren) searches invoices
-- by creation date. Without an index every search scans the whole invoices table.

alter table invoices add index `IDX_INVOICES_CREATED` (created);

insert into server_settings(settingKey, settingValue) values('jlawyer.server.database.version','3.6.0.63') ON DUPLICATE KEY UPDATE settingValue = '3.6.0.63';
commit;
