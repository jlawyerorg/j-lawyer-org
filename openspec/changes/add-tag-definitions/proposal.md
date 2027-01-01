# Change: Tag definitions as their own entity, with color and sort value

## Why
All active tags look the same, so important ones cannot be told apart at a glance (#69). Their order is alphabetical and
cannot be influenced. Tag definitions are stored as generic value lists in `server_options`, which hold one string per
row and have no place for attributes that only make sense for tags.

## What Changes
- **Own entity:** tag definitions and the values of list tags move from `server_options` to two new tables. The existing
  definitions are migrated and then removed from `server_options`. Generic value lists get no new attributes.
- **Sort value:** every simple tag and every list tag (not its values) has a sort value. On a case, contact or document
  the list tags are shown first, by sort value, then the simple tags, by sort value.
- **Color:** every simple tag and every value of a list tag can have a color from a fixed palette. An active simple tag
  uses it opaque, an inactive one at 20 % opacity. A list tag uses the color of its selected value; without a selected
  value it stays neutral (white, as today). Without a color everything looks as today.
- **Configuration:** simple tags get their own dialog. The dialog for list tags is extended.
- **REST API v7:** existing paths, requests and responses for tags keep working on the new tables.

## Impact
- Affected specs: `tagging`
- **Database migration:** two new tables, existing definitions moved
- **EJB remote interface:** new `TagDefinitionServiceRemote`; `SystemManagementRemote` keeps its signatures but no longer
  serves the option groups of tags
- **REST API v7:** unchanged for callers, new implementation behind the tag operations
- Affected code:
  - `j-lawyer-server-entities`: `TagDefinition`, `TagDefinitionValue`, migration
  - `j-lawyer-server-api`, `j-lawyer-server-ejb`: new service; readers of tag definitions in `ai/tools` (`CaseFiling`,
    `DocumentTools`, `GeneralTools`, `MailTools`) and `imports/DefaultPersistence`
  - `j-lawyer-io`: `ConfigurationEndpointV7`
  - `j-lawyer-client`: startup cache (`SplashThread`, `ClientSettings`), the configuration dialogs, the tag areas of
    cases, documents, contacts and the new case wizard, and about 20 further classes reading the cached definitions
