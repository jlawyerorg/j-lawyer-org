-- Herkunft eines Titels aus einem gerichtlichen Mahnverfahren.
--
-- Erlässt das Mahngericht den Vollstreckungsbescheid, kann der Titel aus der Mahnsache vorbelegt
-- angelegt werden: Gericht, Aktenzeichen, Erlass- und Zustelldatum kennt die Mahnsache schon. Die
-- Spalte hält fest, aus welcher Mahnsache ein Titel stammt - so wird er je Verfahren nur einmal
-- angelegt, und ein zweiter Aufruf öffnet den vorhandenen Titel, statt ihn zu verdoppeln.
--
-- Wird die Mahnsache gelöscht, bleibt der Titel bestehen; nur die Verknüpfung entfällt.

alter table enforcement_titles add column `dunning_case_id` VARCHAR(50) BINARY DEFAULT NULL;
alter table enforcement_titles add constraint `fk_title_dunningcase` FOREIGN KEY (dunning_case_id) REFERENCES dunning_cases(id) ON DELETE SET NULL;

insert into server_settings(settingKey, settingValue) values('jlawyer.server.database.version','3.6.0.69') ON DUPLICATE KEY UPDATE settingValue = '3.6.0.69';
commit;
