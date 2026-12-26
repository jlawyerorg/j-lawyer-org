-- Erklärung zum Mahnbescheidsantrag: der Antragsteller ist nicht zum Vorsteuerabzug berechtigt
-- (Satz C10, Feld VORSTM).
--
-- Ohne diese Erklärung geht das Mahngericht von einem vorsteuerabzugsberechtigten Antragsteller
-- aus. Es setzt die Vergütung des Prozessbevollmächtigten dann ohne Umsatzsteuer fest und moniert
-- eine vorgerichtliche Geschäftsgebühr (Nr. 2300 VV RVG), die mit Umsatzsteuer geltend gemacht
-- wird, als überhöht (Fehlerschlüssel 593).
--
-- Die Spalte ist bewusst nullable: NULL heißt "noch nicht erklärt". Dann wird aus dem Adressbuch
-- vorbelegt - nicht vorsteuerabzugsberechtigt, wenn keiner der Antragsteller dort als
-- vorsteuerabzugsberechtigt markiert ist.

alter table dunning_cases add column `applicant_without_input_tax` TINYINT(1) NULL;

insert into server_settings(settingKey, settingValue) values('jlawyer.server.database.version','3.6.0.74') ON DUPLICATE KEY UPDATE settingValue = '3.6.0.74';
commit;
