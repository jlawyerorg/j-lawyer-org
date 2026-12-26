-- Zinssatz eines Zinsrückstands im Forderungskonto.
--
-- Eine Position vom Typ "Zinsrückstand" führt bereits ausgerechnete Zinsen als festen Betrag. Der
-- Mahnbescheidsantrag nimmt sie nicht als eigenen Anspruch, sondern als "ausgerechnete Zinsen" zu
-- ihrem Hauptanspruch (EDA Satz C19): Betrag, Zeitraum und Zinssatz. Betrag und Zeitraum führt die
-- Position schon (principal_amount, claim_from, claim_to); es fehlte der Zinssatz, der dem
-- ausgerechneten Betrag zugrunde liegt.
--
-- Bisher ging ein Zinsrückstand als "sonstiger Anspruch" in die Datei und zählte zur Summe der
-- Hauptforderungen. Die Spalte ist optional - Pflicht wird sie erst in der Prüfung des Mahnantrags,
-- und nur für Positionen vom Typ Zinsrückstand.

alter table claimcomponents add column `arrears_interest_rate` DECIMAL(6,3) DEFAULT NULL;

insert into server_settings(settingKey, settingValue) values('jlawyer.server.database.version','3.6.0.66') ON DUPLICATE KEY UPDATE settingValue = '3.6.0.66';
commit;
