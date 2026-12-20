## ADDED Requirements

### Requirement: Chats From Scheduled Prompts
Every target processed by a scheduled prompt SHALL be stored as an AI chat with the same data as an
interactive chat, including user, assistant, tool call and tool result messages. The chat SHALL
reference the schedule that produced it, and its creator and the author of its user messages SHALL
be the schedule owner. For a case or document target the chat SHALL be a case chat of the target
case (of the document's case for a document target); otherwise it SHALL be a private chat of the
owner. The chat title SHALL be derived from the schedule name and the run time. Chat lists SHALL
mark chats from scheduled prompts as such. Such chats SHALL follow the existing visibility,
deletion and continuation rules and SHALL be retained when the schedule is deleted. They SHALL
appear in open chat views at the next reload of the list.

#### Scenario: Case chat from schedule
- **WHEN** a scheduled prompt runs for case X
- **THEN** a case chat of case X SHALL be stored with the schedule owner as creator and a reference to the schedule

#### Scenario: Private chat without context
- **WHEN** a scheduled prompt with target type `NONE` runs
- **THEN** a private chat of the owner SHALL be stored

#### Scenario: Marked in chat list
- **WHEN** the owner opens the chat list
- **THEN** chats from scheduled prompts SHALL be visibly marked as scheduled

#### Scenario: Continue a scheduled chat
- **WHEN** the owner opens a chat from a scheduled prompt
- **THEN** the owner SHALL be able to continue it like any other stored chat
