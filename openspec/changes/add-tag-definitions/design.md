## Context
Today a simple tag is one row in the option group `archiveFile.tags`, `document.tags` or `address.tags`. A list tag is a
whole option group `{prefix}.tags.mv.{name}` with one row per value, so the list tag itself has no row at all. Renaming
removes and recreates rows.

Assigned tags (`case_tags`, `document_tags`, `contact_tags`) refer to definitions by name and may outlive them.

## Goals / Non-Goals
- Goals: one place for everything that describes a tag; color; a sort order the firm can define.
- Non-Goals:
  - foreign keys from assigned tags to definitions; assignments stay name-based
  - sort values for the values of a list tag; they stay alphabetical
  - colors in tag menus, tag filters and text-only tag lists
  - coloring rows of the document list by tag, as suggested in a comment on #69
  - showing tags that are not set in the web client as toggles; it offers them in a selection, as today

## Decisions

### Tables
```sql
CREATE TABLE tag_definitions (
`id` VARCHAR(250) BINARY NOT NULL,
`entity_type` VARCHAR(20) BINARY NOT NULL,      -- case, document, address
`name` VARCHAR(250) BINARY NOT NULL,
`list_tag` BIT(1) NOT NULL DEFAULT 0,
`sort_value` INTEGER NOT NULL DEFAULT 0,
`color` INTEGER DEFAULT NULL,                   -- simple tags only
CONSTRAINT `pk_tag_definitions` PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8;

CREATE TABLE tag_definition_values (
`id` VARCHAR(250) BINARY NOT NULL,
`definition_id` VARCHAR(250) BINARY NOT NULL,
`value` VARCHAR(250) BINARY NOT NULL,
`color` INTEGER DEFAULT NULL,
CONSTRAINT `pk_tag_definition_values` PRIMARY KEY (`id`),
CONSTRAINT `fk_tagdefvalue_definition` FOREIGN KEY (definition_id) REFERENCES tag_definitions(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8;
```
plus an index on `tag_definitions(entity_type)`, as `V4_1_0_0__TagDefinitions.sql`.

- One table for simple and list tags, because their names must be unique together and both have a sort value.
- No unique index: the service checks names. Inconsistent existing data must not keep the server from starting.
- ID columns have the width of `server_options.id`, so that IDs can be kept.

### Migration of existing definitions
- Simple tags and values keep their ID, so that IDs held by REST clients stay valid.
- Duplicate rows are merged. A simple tag with the same name as a list tag is dropped; it is not shown today either.
- Sort values are assigned in steps of 10 in alphabetical order, separately for list tags and simple tags. This is
  today's order, so nothing moves after the update.
- The migrated rows are deleted from `server_options`. Keeping them would leave two sources that drift apart.

### Service
`TaggingService` with remote and local interface: read all definitions of an entity type, create, update (name,
color), move up or down, delete, and the same except moving for values. Renaming and deleting take a flag for the assigned tags and run in
one transaction; today these are several separate calls.
- Roles stay as they are: `createOptionGroupRole` to create and change, `deleteOptionGroupRole` to delete, `adminRole`
  to also change the assigned tags.
- Renaming an assigned simple tag keeps writing the case history and firing the tag events, as `renameTag` does today.
  Assigned list tags are changed in bulk without both, also as today.
- The configuration import creates simple tags with the role it requires today (`sysAdminRole`). A name that exists in
  any spelling or kind counts as existing, so that one row cannot roll back the whole import.
- `SystemManagement` rejects creating options in the tag groups, so that nothing is written to the old place. Reading
  these groups there returns nothing.
  - Alternative: let `SystemManagement` translate the old group names. Fewer callers to change, but the old model would
    live on inside the new one.

### REST API v7
`/optiongroups/list`, `/optiongroups/{group}`, `/options/create|update|delete` and `/tags/multivalue/...` are used by the
web client and by external clients. For the tag groups they are translated to the new service, with unchanged requests
and responses. Renaming through them keeps color and sort value.

### REST API v8
Below `/v8/configuration/tags/{entityType}` with `entityType` `case`, `document` or `address`, as in v7:

| Operation | Purpose |
|---|---|
| `GET /` | all definitions in display order, each with `id`, `name`, `listTag`, `color` and `values` (`id`, `value`, `color`) |
| `POST /` | create a tag, placed after all tags of its kind |
| `PUT /{id}` | change name and color |
| `POST /{id}/move?direction=up\|down` | move a tag one position among the tags of its kind, returns all definitions in the new order |
| `DELETE /{id}` | delete a tag |
| `POST /{id}/values`, `PUT /{id}/values/{valueId}`, `DELETE /{id}/values/{valueId}` | the same for values |

- Changing and deleting take `updateAssigned=true|false` for the assigned tags, default `false`.
- Colors are exchanged as `#rrggbb`, `null` for none. Every color is accepted, because the text color is computed.
- Reading is open to every authenticated user; the other operations use the roles of the service.
- Names are validated by the service, so v7, v8 and the desktop client follow the same rules.

### Order
- Tag areas on cases, contacts and documents, including the multiple selection and the new case wizard: list tags by
  sort value, then simple tags by sort value. Equal sort values are ordered by name.
- Assigned tags without a definition come last, by name.
- A new tag gets the highest sort value of its kind plus 10, so it appears at the end.
- The sort value is internal. The configuration dialogs (desktop and web) list the tags in display order and have up and
  down buttons; neither they nor REST v8 show or accept a sort value.
- Moving swaps a tag with its neighbour of the same kind and renumbers that kind in steps of 10. This is done by the server
  on the current state, so a client with an outdated list moves one tag by one position and does not overwrite the order.
  It also works for tags with equal sort values.
- Tag menus (desktop, document list) use the same order as the tag areas. Tag filters and text-only tag lists stay
  alphabetical, because they are searched by name.

### Color
- Stored as RGB value like `case_documents.highlight1`, `NULL` for none.
- The palette is the one for document highlights without white: an active white tag could not be told from an inactive one.
- Text, check mark and arrow are black or white, whichever has the better contrast; that is at least 4.5:1 on any color.
- The color selection can be cancelled; the existing picker cannot tell cancelling from resetting.
- Disabled tags (archived cases, read-only views) keep their current look.

### Configuration in the desktop client
Simple tags get a new dialog with name, color and up/down buttons. `OptionGroupConfigurationDialog` stays unchanged for value
lists. `MultiValueTagConfigurationDialog` gets up/down buttons for the tags and the color for their values.

### Web client
- Definitions come from REST v8 instead of v7, through one shared service instead of the separate copies in
  `cases.service` and `contacts.service`. Other uses of the tag names (desktop subscriptions) switch to it as well.
- List labels are always shown, colored by their selected value and neutral without one. Simple labels are shown only
  when set, in their opaque color, and keep the remove button. The selection for adding a label follows the same order.
- Order and text color follow the same rules as in the desktop client, also in the dark theme.
- As today, the settings change assigned list tags along with the definition, and leave assigned simple tags alone.
- The settings for simple tags and list tags get colors and up/down buttons. The palette is the same; it is kept in the web
  client as a constant like the other colors there.
- Desktop tag lists of the web client stay text without color, as in the desktop client.
- `j-lawyer-web` has no unit tests today. This change does not introduce a test framework (new dependencies); the web
  part is covered by the production build and manual steps, order and colors on the server by tests.

## Risks / Trade-offs
- Many readers of the old option groups → all are switched in this change; a search for the constants proves it, and the
  constants stay only for the REST v7 translation.
- Rules for order and text color exist in Java and TypeScript → v8 returns the definitions in display order, so only the
  text color is computed twice.
- Plugins or scripts reading the tag groups through EJB get empty lists → mention in the release notes.
- Large change for one pull request → separate commits for entity and migration, service and readers, REST, desktop client,
  web client.

## Migration Plan
Flyway migrates at server start. Going back to an older server version needs a database backup from before the update.
