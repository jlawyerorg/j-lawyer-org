## 1. Entity and migration
- [ ] 1.1 Entities `TagDefinition` and `TagDefinitionValue`
- [ ] 1.2 Migration `V4_0_0_3__TagDefinitions.sql`, tried on a copy of a database with simple tags, list tags, duplicates and name collisions

## 2. Service
- [ ] 2.1 Tests: name rules and collisions, default sort value, rename and delete with and without assigned tags, roles
- [ ] 2.2 `TaggingService` with remote (JavaDoc) and local interface
- [ ] 2.3 Switch the server-side readers (`ai/tools`, `imports`), results unchanged
- [ ] 2.4 `SystemManagement` rejects new options in tag groups

## 3. REST API
- [ ] 3.1 Tests: every tag operation returns the same as before; renaming keeps color and sort value
- [ ] 3.2 Translate the tag operations of v7 to the new service
- [ ] 3.3 Tests for v8: display order, colors, name rules, unknown IDs, assigned tags only changed on request
- [ ] 3.4 Operations below `/v8/configuration/tags` with their annotations for the generated API description

## 4. Desktop client: data and order
- [ ] 4.1 Tests: list tags before simple tags, by sort value, then name; tags without a definition last
- [ ] 4.2 Startup cache and all readers use the new definitions
- [ ] 4.3 Order in the tag areas and tag menus

## 5. Desktop client: color
- [ ] 5.1 Tests: contrast for every palette color, appearance with and without color, disabled tags
- [ ] 5.2 Color selection that can be cancelled
- [ ] 5.3 Colored simple and list tags

## 6. Desktop client: configuration
- [ ] 6.1 Dialog for simple tags (`.java` and `.form`)
- [ ] 6.2 Sort value and value colors in `MultiValueTagConfigurationDialog` (`.java` and `.form`)

## 7. Web client
- [ ] 7.1 Shared service for tag definitions from v8, replacing the v7 reads
- [ ] 7.2 Order and colors in the label editor, the case, document and bulk save views
- [ ] 7.3 Color and sort value in the settings for simple tags and list tags

## 8. Verification
- [ ] 8.1 Automated: build and tests of the affected modules, production build of `j-lawyer-web`
- [ ] 8.2 Manual (maintainer): after the update on an existing database all tags are there, in the same order and look
- [ ] 8.3 Manual (maintainer): change sort values for cases, documents and contacts
- [ ] 8.4 Manual (maintainer): colors of simple tags and list tag values, including no selected value and multiple selection
- [ ] 8.5 Manual (maintainer): create, rename and delete in both dialogs, with and without the assigned tags
- [ ] 8.6 Manual (maintainer): web client: order and colors on a case, document (single and bulk) and contact, in the light and dark theme; change color and sort value in the settings
- [ ] 8.7 Manual (maintainer): tag rules, tag filters, desktop tag tabs and Ingo use the migrated tags
- [ ] 8.8 Manual (maintainer): the changed `.form` files open in the NetBeans GUI builder
- [ ] 8.9 Manual (maintainer): desktop tag subscriptions set before the update are still active, in the desktop and web client
