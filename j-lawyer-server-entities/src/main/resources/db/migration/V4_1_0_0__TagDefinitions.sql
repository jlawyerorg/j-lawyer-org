-- Etikettendefinitionen als eigene Entitaet mit Farbe und Sortierwert.
--
-- Bisher lagen sie als Wertelisten in server_options: einfache Etiketten als Zeilen der Gruppen
-- archiveFile.tags, document.tags und address.tags, Listenetiketten als je eine Gruppe
-- {prefix}.tags.mv.{Name} mit einer Zeile je Wert. Vergebene Etiketten verweisen weiterhin ueber
-- den Namen auf die Definition und bleiben unveraendert.

CREATE TABLE tag_definitions (
`id` VARCHAR(250) BINARY NOT NULL,
`entity_type` VARCHAR(20) BINARY NOT NULL,
`name` VARCHAR(250) BINARY NOT NULL,
`list_tag` BIT(1) NOT NULL DEFAULT 0,
`sort_value` INTEGER NOT NULL DEFAULT 0,
`color` INTEGER DEFAULT NULL,
CONSTRAINT `pk_tag_definitions` PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8;

alter table tag_definitions add index `IDX_TAGDEF_ENTITY_TYPE` (entity_type);

CREATE TABLE tag_definition_values (
`id` VARCHAR(250) BINARY NOT NULL,
`definition_id` VARCHAR(250) BINARY NOT NULL,
`value` VARCHAR(250) BINARY NOT NULL,
`color` INTEGER DEFAULT NULL,
CONSTRAINT `pk_tag_definition_values` PRIMARY KEY (`id`),
CONSTRAINT `fk_tagdefvalue_definition` FOREIGN KEY (definition_id) REFERENCES tag_definitions(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8;

-- Listenetiketten: eine Definition je Gruppe
insert into tag_definitions (id, entity_type, name, list_tag)
select concat('tagdef-', md5(min(optionGroup))), 'case', substring(optionGroup, char_length('archiveFile.tags.mv.') + 1), 1
from server_options where optionGroup like 'archiveFile.tags.mv._%' and value <> ''
group by substring(optionGroup, char_length('archiveFile.tags.mv.') + 1);

insert into tag_definitions (id, entity_type, name, list_tag)
select concat('tagdef-', md5(min(optionGroup))), 'document', substring(optionGroup, char_length('document.tags.mv.') + 1), 1
from server_options where optionGroup like 'document.tags.mv._%' and value <> ''
group by substring(optionGroup, char_length('document.tags.mv.') + 1);

insert into tag_definitions (id, entity_type, name, list_tag)
select concat('tagdef-', md5(min(optionGroup))), 'address', substring(optionGroup, char_length('address.tags.mv.') + 1), 1
from server_options where optionGroup like 'address.tags.mv._%' and value <> ''
group by substring(optionGroup, char_length('address.tags.mv.') + 1);

-- Werte der Listenetiketten behalten ihre ID, doppelte werden zusammengefasst
insert into tag_definition_values (id, definition_id, value)
select min(o.id), d.id, o.value
from server_options o join tag_definitions d on d.list_tag = 1 and (
   (d.entity_type = 'case' and o.optionGroup = concat('archiveFile.tags.mv.', d.name))
or (d.entity_type = 'document' and o.optionGroup = concat('document.tags.mv.', d.name))
or (d.entity_type = 'address' and o.optionGroup = concat('address.tags.mv.', d.name)))
where o.value <> ''
group by d.id, o.value;

-- einfache Etiketten behalten ihre ID. Ein Listenetikett gleichen Namens hat Vorrang, das einfache
-- Etikett wurde auch bisher nicht angezeigt.
insert into tag_definitions (id, entity_type, name, list_tag)
select min(o.id), m.entity_type, o.value, 0
from server_options o join (
   select 'archiveFile.tags' as option_group, 'case' as entity_type
   union all select 'document.tags', 'document'
   union all select 'address.tags', 'address') m on o.optionGroup = m.option_group
left join tag_definitions l on l.entity_type = m.entity_type and l.name = o.value
where o.value <> '' and l.id is null
group by m.entity_type, o.value;

-- bisherige alphabetische Reihenfolge ohne Gross-/Kleinschreibung, getrennt nach Art
update tag_definitions t join (
   select a.id, count(*) * 10 as sort_value
   from tag_definitions a join tag_definitions b on b.entity_type = a.entity_type and b.list_tag = a.list_tag
      and (lower(b.name) < lower(a.name) or (lower(b.name) = lower(a.name) and b.name <= a.name))
   group by a.id) r on r.id = t.id
set t.sort_value = r.sort_value;

delete from server_options where optionGroup in ('archiveFile.tags', 'document.tags', 'address.tags')
or optionGroup like 'archiveFile.tags.mv.%' or optionGroup like 'document.tags.mv.%' or optionGroup like 'address.tags.mv.%';

insert into server_settings(settingKey, settingValue) values('jlawyer.server.database.version','4.1.0.0') ON DUPLICATE KEY UPDATE settingValue = '4.1.0.0';
commit;
