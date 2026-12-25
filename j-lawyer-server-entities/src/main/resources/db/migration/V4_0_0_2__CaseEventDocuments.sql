-- Verknuepfungen zwischen Kalendereintraegen und Dokumenten derselben Akte (n:m).
--
-- Die Verknuepfung ist nur ein Verweis: wird ein Dokument endgueltig geloescht oder ein
-- Kalendereintrag entfernt, faellt nur die Verknuepfung weg, nie die andere Seite. Liegt ein
-- Dokument im Papierkorb, bleibt die Verknuepfung erhalten und wird lediglich ausgeblendet.

CREATE TABLE case_event_documents (
`id` VARCHAR(50) BINARY NOT NULL,
`event_id` VARCHAR(50) BINARY NOT NULL,
`document_id` VARCHAR(50) BINARY NOT NULL,
`linked_by` VARCHAR(50) BINARY DEFAULT NULL,
`linked_date` DATETIME DEFAULT NULL,
CONSTRAINT `pk_case_event_documents` PRIMARY KEY (`id`),
CONSTRAINT `fk_eventdoc_event` FOREIGN KEY (event_id) REFERENCES case_events(id) ON DELETE CASCADE,
CONSTRAINT `fk_eventdoc_document` FOREIGN KEY (document_id) REFERENCES case_documents(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8;

alter table case_event_documents add unique index `UQ_EVENTDOCS_EVENT_DOCUMENT` (event_id, document_id);
alter table case_event_documents add index `IDX_EVENTDOCS_DOCUMENT` (document_id);

insert into server_settings(settingKey, settingValue) values('jlawyer.server.database.version','4.0.0.2') ON DUPLICATE KEY UPDATE settingValue = '4.0.0.2';
commit;
