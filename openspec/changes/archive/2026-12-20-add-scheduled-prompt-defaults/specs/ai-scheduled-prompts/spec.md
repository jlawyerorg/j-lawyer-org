## ADDED Requirements

### Requirement: Default Scheduled Prompts
The system SHALL ship a set of default prompts for recurring office routines. Each default prompt
SHALL be a chat prompt, SHALL be flagged scheduled only, SHALL be placed in a sub menu named
after its reference object: "Zeitgesteuert/Akte" for case prompts, "Zeitgesteuert/Dokument" for
document prompts and "Zeitgesteuert" for prompts running without case context, and SHALL use the assistant's default model.

Every default prompt SHALL carry a system prompt stating these rules:
- the run is unattended and asks no questions
- no information may be invented
- nothing is written when there is nothing to do
- existing data is not changed
- every created deadline, follow-up or appointment is marked as an AI suggestion, after checking for duplicates
- e-mails are only stored as drafts and never sent

Shipping the prompts SHALL NOT create any schedules.

#### Scenario: Default prompts after update
- **WHEN** an installation is updated to the version containing the default prompts
- **THEN** the prompts SHALL be available in the prompt management under "Zeitgesteuert", "Zeitgesteuert/Akte" or "Zeitgesteuert/Dokument" and flagged scheduled only
- **AND** no schedule SHALL have been created

#### Scenario: Nothing to report
- **WHEN** a default prompt runs and finds nothing to act on
- **THEN** it SHALL NOT create messages, events, notes or drafts
