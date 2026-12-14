## ADDED Requirements

### Requirement: Scheduled Prompt Offers in Context Menus
The desktop client SHALL show a submenu "Zeitgesteuerte Prompts" in the Ingo context menus of a
case and in the context menu of a single selected document, for users with the AI agent role.
Existing schedules of all users that target a single case and have a recurring trigger SHALL serve
as templates for cases. Recurring schedules for new documents SHALL also serve as templates for
cases, whether they watch a single case or cases selected by tags; the case menu SHALL list them
after the case templates under the heading "für neue Dokumente in dieser Akte:". Schedules that
target a single document and have a recurring trigger SHALL serve as templates for documents. Schedules with a one-time trigger, schedules with other target
types and schedules whose prompt no longer exists SHALL NOT be offered. The submenu SHALL also
contain the entry that opens the detailed schedule configuration.

#### Scenario: Case menu lists case templates
- **WHEN** a user with the AI agent role opens the submenu for a case
- **THEN** every recurring schedule that targets a single case SHALL be offered as a template
- **AND** every recurring schedule for new documents SHALL be offered in a separate group for new documents in the case
- **AND** schedules that target single documents or cases selected by tags SHALL NOT be offered

#### Scenario: Document menu lists document templates
- **WHEN** a user with the AI agent role opens the submenu for a single document
- **THEN** every recurring schedule that targets a single document SHALL be offered as a template

#### Scenario: User without AI agent role
- **WHEN** a user without the AI agent role opens the case or document context menu
- **THEN** the submenu SHALL NOT be shown

### Requirement: Offer Grouping by Prompt and Trigger
Template schedules with the same target type, prompt, assistant configuration and trigger SHALL
form a single offer, regardless of name, owner, concrete target and interval start. For new
documents, the document tag filter SHALL also be part of the grouping, compared independently of
order and spacing, and SHALL be appended to the label, e.g. "(Etiketten: Posteingang)". Weekday
selections SHALL be compared independently of their order. Selecting all seven weekdays SHALL be
treated as selecting no restriction. Each offer SHALL be shown as a checkbox labelled with the
prompt name and a human-readable description of the trigger, e.g. "Fristenprüfung, täglich 07:00
Mo–Fr".

#### Scenario: Same prompt and trigger in several cases
- **WHEN** schedules with the same prompt and "daily 07:00 Mon–Fri" exist for several cases
- **THEN** the submenu SHALL show exactly one entry for them

### Requirement: Enabling and Disabling an Offer
Ticking an offer SHALL create a schedule for the case or document, owned by the current user. The
schedule SHALL be a copy of the most recently modified template of the offer: prompt, assistant
configuration, trigger, allowed tools and notification setting. It SHALL be validated like a
manually created schedule. If the current user already has a matching paused schedule for the
target, that schedule SHALL be resumed instead. Unticking an offer SHALL delete the current user's
matching schedules for the target and SHALL NOT affect schedules of other users.

#### Scenario: Enable for a case
- **WHEN** a user ticks an offer in the submenu of a case
- **THEN** a schedule for this case with the user as owner SHALL be created and its next due time calculated

#### Scenario: Enable new documents for a case
- **WHEN** a user ticks an offer for new documents in the submenu of a case
- **THEN** a schedule for new documents with this case as its only scope SHALL be created, keeping the template's document tag filter and without a case tag filter
- **AND** it SHALL process only documents added to the case after its creation

#### Scenario: Disable for a case
- **WHEN** a user unticks an offer they had enabled for a case
- **THEN** their matching schedule for this case SHALL be deleted

#### Scenario: Validation fails
- **WHEN** the copied schedule fails validation, e.g. because the prompt cannot process documents
- **THEN** the client SHALL show the server's message and leave the entry unticked

### Requirement: Activations by Other Users
An offer SHALL be shown ticked when the current user or another user has an active matching
schedule for the case or document. If only other users have one, the entry SHALL be disabled and
its tooltip SHALL name those users. Offers SHALL NOT reveal the names or targets of other users'
schedules.

#### Scenario: Enabled only by another user
- **WHEN** another user has an active matching schedule for the case and the current user has none
- **THEN** the entry SHALL be shown ticked and disabled, with the other user named in the tooltip
