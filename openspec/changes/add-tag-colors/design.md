## Context
Tag definitions are rows in `server_options` (`AppOptionGroupBean`: `id`, `optionGroup`, `value`). A simple tag is one
row in `archiveFile.tags`, `document.tags` or `address.tags`. A list tag is a whole option group
`{prefix}.tags.mv.{name}` with one row per value; the tag itself has no row of its own.

Renaming is implemented as "remove row, create row" in both dialogs and in REST v7, so anything stored on the row is
lost unless it is copied.

## Goals / Non-Goals
- Goals: tell tags apart by color wherever they are switched on and off in the desktop client.
- Non-Goals:
  - colors in text-only displays (tag lines on the desktop, tag filters, tag columns in search results)
  - coloring rows of the document list by tag, as suggested in a comment on #69; document highlights exist for that
  - showing or editing colors in the web client, and colors in REST responses (possible follow-up)
  - disabled tags (archived cases, read-only views) keep their current appearance

## Decisions
- **Simple tags: color per tag. List tags: color per value.** For a list tag such as "Priorität", the value carries the
  meaning ("Hoch" red, "Niedrig" blue), and the database row to store it on already exists.
  - Alternative: one color per list tag. It would match the wording of #69 more literally, also for the inactive state,
    but "Hoch" and "Niedrig" would look the same. It would also need a place to store it, since a list tag has no row.
- **Storage: nullable column on the existing row.**
  ```sql
  ALTER TABLE server_options ADD `color` INTEGER DEFAULT NULL;
  ```
  plus the usual update of `jlawyer.server.database.version`, as `V4_0_0_3__TagColors.sql`. The value is the RGB value
  as in `case_documents.highlight1`; `NULL` means "no color". Existing rows are not changed.
  - Alternative: separate option groups holding "name=color". Needs no migration, but would show up in
    `GET /v7/configuration/optiongroups/list` and would have to be kept in step with every rename and delete.
- **New remote method** `setOptionGroupColor(String id, Integer color)` on `SystemManagementRemote` and `Local`, `null`
  removes the color. It requires `writeOptionGroupRole` ("Wertelisten bearbeiten"), which can already be granted in the
  user administration but is not checked anywhere on the server so far.
  - Alternative: remove and recreate the row as for a rename. Not atomic across two calls, a failure in between would
    lose the tag definition.
- **Contrast.** For any background, the better of black and white reaches at least 4.5:1, so the text color is computed
  rather than listed per color. On the 20 % tint the text is black: today's dark grey would drop to 3.6:1 for some colors.
- **Palette without white.** An active white tag could not be told from an inactive one.
- **Picker.** `HighlightPicker` returns `null` both for "reset" and for closing the dialog without a choice. For tags,
  closing must not remove the color, so the picker has to report whether a choice was made.
- **Option group dialog.** `OptionGroupConfigurationDialog` is used for about 20 kinds of option groups. The color
  entry appears only for the three tag groups.
- **Partially assigned tags** in a multi-document selection keep bold italic text. Colored ones use black text on the
  tint instead of green, which would be hard to read.

## Risks / Trade-offs
- A rename path that does not copy the color loses it → every path (two dialogs, three REST operations) gets a test or
  a manual step.
- `AppOptionGroupBean` is serialized between client and server → `serialVersionUID` is fixed and stays unchanged.
- Color alone does not reach color-blind users → icon and bold text of active tags stay.

## Migration Plan
Flyway adds the column at server start, existing data is not converted. Going back to an older server version needs
a database backup from before the update; whether the older server accepts the newer migration has not been tested.

## Resolved Questions
- List tags get a color per value, not per tag (maintainer, 2027-01-01). Without a selected value a list tag keeps
  today's neutral look: white background, light grey border, dark grey text. A selected value without a color keeps
  today's blue.
