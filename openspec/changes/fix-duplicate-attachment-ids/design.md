## Context
Email messages can have multiple attachments sharing the same filename (e.g. two files both named "scan.pdf"). The system currently uses the filename as the attachment identifier on both server and client, making it impossible to distinguish between them.

Three code paths are affected: server-based IMAP, server-based Graph API (already correct), local EML files, and Outlook MSG files.

## Goals / Non-Goals
- Goals: Every attachment in a message is uniquely addressable regardless of filename
- Non-Goals: Changing the Graph API path (already uses Microsoft's unique IDs)

## Decisions

### Server: Use positional index as IMAP attachmentId
- Decision: Set `attachmentId` to `String.valueOf(result.size())` — the zero-based position at which each attachment is added to the result list
- Why: MIME tree traversal is deterministic for a given message. Both `extractAttachments()` and `extractAttachmentsMetadata()` use identical traversal logic, so the same attachment always gets the same index. No content reading required (preserves lazy loading).
- Alternatives considered:
  - Content hash: Requires reading attachment bytes during metadata-only extraction, defeating lazy loading
  - UUID: Not reproducible across calls for the same message — `imapGetSingleAttachment` re-fetches all attachments and searches by ID, so IDs must be stable

### Server: Filenames remain valid as attachmentId when downloading
- Decision: `getAttachmentContent` first looks for an IMAP attachment with the given positional ID. If there is none, it returns the first attachment whose name equals the given value.
- Why: Until now the IMAP `attachmentId` was the attachment name (filename, content ID or "meeting.ics"), and it is visible in REST v7. Callers that stored such an ID or pass the filename keep getting exactly the attachment they got before.
- Limitation: An attachment whose complete name is a number that is also a valid position (e.g. a file named "1" without extension) is no longer reachable by name, because the positional ID takes precedence. It is reachable by its positional ID.
- Alternatives considered:
  - Prefixed IDs (e.g. "idx-1"): would avoid this limitation, but the approved spec defines a zero-based string and purely numeric names are very rare
  - New endpoint in a later API version: does not fix the wrong content for existing v7 callers

### Client: Wrapper object in JList instead of plain String
- Decision: Introduce an `AttachmentListEntry` class with `displayName`, `attachmentId`, and `index` fields. `toString()` returns `displayName` so the JList renders filenames as before.
- It is a top-level class in the `mail` package rather than an inner class of `MailContentUI`, because `AttachmentListCellRenderer` needs it to show the file type icon.
- Entries of a server-based message also carry the attachment metadata, mailbox ID and message reference they belong to. Positional IDs repeat in every message, and a late result of the previous message can still fill the list while the next one is loading; looking up "0" in the current message would return an attachment of the wrong email.
- `setMessage` clears the list before loading, so that no entry of the previous message remains if loading fails.
- Why: The JList selection must carry enough information to uniquely identify an attachment across all three retrieval paths (server IMAP, local EML, Outlook MSG).

### Client: Index-based retrieval for local EML
- Decision: `CommonMailUtils.getAttachmentInfo` also records the MIME part in `AttachmentInfo`. `EmailUtils.getAttachmentBytes(int index, MessageContainer)` reads the part at that position of the same enumeration that fills the list.
- Why: Local EML files have no server-assigned attachmentId; positional index is the only stable identifier. A second traversal that counts attachments would have to be kept in sync with the first.

### Client: List instead of map for Outlook MSG
- Decision: Add `EmailUtils.getOutlookAttachmentList(OutlookMessage)`, which keeps attachments with identical names. `getOutlookAttachments` (map, used for forwarding) is built from it and behaves as before.
- Why: The map drops every further attachment with the same name, so they were not even listed.
- The parser's `fetchTrueAttachments` returns attachments in random order (it uses a `HashSet`). The list therefore follows the order of `getOutlookAttachments` of the parser, so positions are reproducible.

## Risks / Trade-offs
- Index stability depends on MIME tree traversal consistency between metadata and full-load paths. Both methods use identical recursive logic, so this is reliable. If the traversal logic is ever changed in one method but not the other, indices could mismatch — a code comment will flag this dependency.
