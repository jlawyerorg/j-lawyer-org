-- Angaben zum Verbraucherdarlehen im Forderungskonto.
--
-- Beruht ein Anspruch auf einem Vertrag nach §§ 491 bis 508 BGB, verlangt der Mahnbescheidsantrag
-- das Datum des Vertragsschlusses und den anzugebenden effektiven Jahreszins (§ 690 Abs. 1 Nr. 3
-- ZPO, im EDA-Format Satz C27 "Verbraucherkredit-Angaben"). Übersteigt der effektive Jahreszins den
-- bei Vertragsschluss geltenden Basiszinssatz um mehr als zwölf Prozentpunkte, findet das
-- Mahnverfahren nicht statt (§ 688 Abs. 2 Nr. 1 ZPO).
--
-- Das Häkchen "Verbraucherdarlehen" gab es schon (consumer_loan); die beiden Angaben dazu fehlten,
-- weshalb der Satz C27 nie geschrieben wurde. Beide Spalten sind optional - Pflicht werden sie erst
-- in der Prüfung des Mahnantrags, und nur bei gesetztem Häkchen.

alter table claimledgers add column `consumer_loan_contract_date` DATE DEFAULT NULL;
alter table claimledgers add column `consumer_loan_effective_rate` DECIMAL(6,3) DEFAULT NULL;

insert into server_settings(settingKey, settingValue) values('jlawyer.server.database.version','3.6.0.65') ON DUPLICATE KEY UPDATE settingValue = '3.6.0.65';
commit;
