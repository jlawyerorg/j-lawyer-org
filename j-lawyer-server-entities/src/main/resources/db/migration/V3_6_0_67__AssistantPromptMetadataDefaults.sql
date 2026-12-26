-- Per-prompt flags: the one prompt that runs when a user asks for an AI suggestion of a document
-- title / of document keywords. At most one prompt carries each flag (enforced by the server).
ALTER TABLE assistant_prompts ADD COLUMN default_doc_title TINYINT(1) NOT NULL DEFAULT 0;
ALTER TABLE assistant_prompts ADD COLUMN default_doc_keywords TINYINT(1) NOT NULL DEFAULT 0;

-- shipped defaults, using the default model of the assistant; administrators may change the text
INSERT INTO assistant_prompts (id, prompt_name, request_type, prompt_text, model_ref, configuration, system_prompt, sub_menu, default_doc_title, default_doc_keywords)
VALUES (
    UUID(),
    'Dokumentbezeichnung vorschlagen',
    'chat',
    CONCAT('Formuliere eine kurze, aussagekraeftige Bezeichnung fuer das folgende Dokument einer Anwaltskanzlei (hoechstens 10 Woerter), z. B. "Klageerwiderung der Beklagten vom 12.03.2026" oder "Rechnung Kfz-Werkstatt Schmidt".', CHAR(10),
           'Nenne Art des Dokuments, Absender bzw. Verfasser und - falls erkennbar - das Datum. Antworte ausschliesslich mit der Bezeichnung in einer einzigen Zeile, ohne Anfuehrungszeichen, Erlaeuterungen oder Praefix.'),
    NULL,
    NULL,
    'Du bist ein Assistent fuer die Dokumentenverwaltung einer Anwaltskanzlei und verschlagwortest bzw. benennst eingehende Dokumente. Antworte immer auf Deutsch. Halte dich strikt an das verlangte Ausgabeformat: keine Einleitung, keine Begruendung, keine Rueckfragen, kein Markdown. Erfinde keine Angaben, die sich nicht aus dem Dokument, dem Dateinamen oder den vorhandenen Metadaten ergeben.',
    'Dokument-Metadaten',
    1,
    0
);

INSERT INTO assistant_prompts (id, prompt_name, request_type, prompt_text, model_ref, configuration, system_prompt, sub_menu, default_doc_title, default_doc_keywords)
VALUES (
    UUID(),
    'Schlagworte vorschlagen',
    'chat',
    CONCAT('Ermittle 3 bis 8 praegnante Schlagworte fuer das folgende Dokument einer Anwaltskanzlei, z. B. Dokumentart, Rechtsgebiet, beteiligte Parteien und zentrale Themen. Beruecksichtige vorhandene Schlagworte und wiederhole sie nicht.', CHAR(10),
           'Antworte ausschliesslich mit den Schlagworten, kommagetrennt in einer einzigen Zeile, ohne Erlaeuterungen.'),
    NULL,
    NULL,
    'Du bist ein Assistent fuer die Dokumentenverwaltung einer Anwaltskanzlei und verschlagwortest bzw. benennst eingehende Dokumente. Antworte immer auf Deutsch. Halte dich strikt an das verlangte Ausgabeformat: keine Einleitung, keine Begruendung, keine Rueckfragen, kein Markdown. Erfinde keine Angaben, die sich nicht aus dem Dokument, dem Dateinamen oder den vorhandenen Metadaten ergeben.',
    'Dokument-Metadaten',
    0,
    1
);

insert into server_settings(settingKey, settingValue) values('jlawyer.server.database.version','3.6.0.67') ON DUPLICATE KEY UPDATE settingValue = '3.6.0.67';
commit;
