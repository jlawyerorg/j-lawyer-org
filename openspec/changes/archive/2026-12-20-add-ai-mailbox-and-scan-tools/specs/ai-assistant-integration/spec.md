## ADDED Requirements

### Requirement: Mailbox Folder Tools
The assistant SHALL offer tools to list the folders of an accessible e-mail mailbox and of the
user's beA postboxes, and to move an e-mail or a beA message into another folder of the same
mailbox. The target folder SHALL be given by id, or by name as a direct subfolder of a parent folder
(default: the inbox); a missing folder SHALL only be created on request. Only mailboxes the user may
access and beA postboxes of the user's own certificate SHALL be used.

#### Scenario: Move an e-mail into a new subfolder
- **WHEN** the assistant moves an e-mail with folderName "Erledigt" and createIfMissing=true and the inbox has no such subfolder
- **THEN** the subfolder SHALL be created below the inbox and the e-mail moved into it
- **AND** the result SHALL state that the previous message reference is no longer valid

#### Scenario: Unknown folder without creation
- **WHEN** the named subfolder does not exist and createIfMissing is not true
- **THEN** nothing SHALL be moved and an error SHALL explain how to create the folder

### Requirement: beA Message Tools
The assistant SHALL offer tools to search the user's beA postboxes (inbox by default, by received
date, sender and read status), to read a beA message without attachment content, and to file a beA
message into a case as a .bea file the same way the beA inbox does: with the signature check
report, the subject as title, the reception time as date and the sender (incoming) or first
recipient (outgoing) as correspondent. Attachments MAY additionally be stored as documents of their
own, linked to the message.

#### Scenario: File a beA message with attachments
- **WHEN** the assistant files a beA message with saveAttachments=true
- **THEN** the case SHALL contain the .bea document and each non-technical attachment as its attachment

### Requirement: Scan Folder Tools
The assistant SHALL offer tools to list the files of the central scan folder with their text
recognition status, to read the text of a scan, to file a scan into a case (optionally deleting it
from the scan folder afterwards) and to delete a scan. Deleting a scan SHALL need the user's
approval in the chat; a scheduled prompt SHALL only delete scans if its owner allowed the tool.

#### Scenario: File and remove a scan
- **WHEN** the assistant files a scan into a case with deleteScan=true
- **THEN** the scan SHALL be stored as a document of the case and removed from the scan folder

### Requirement: Tool Parity For Scheduled Prompts
The mailbox folder, beA and scan tools SHALL be available both in the interactive chat and in
scheduled prompts, with identical names and parameters. In the chat they SHALL be loaded on demand
in the tool groups mail, bea and scans.

#### Scenario: Event trigger context
- **WHEN** a scheduled prompt runs for a new e-mail, beA message or scan
- **THEN** its context SHALL name the ids and the tools that work with them
