/*
 * Copyright (C) 2026 Jens Kutschke
 *
 * This file is part of j-lawyer.org.
 *
 * j-lawyer.org is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * j-lawyer.org is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with j-lawyer.org.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.jdimension.jlawyer.services;

import java.util.List;
import javax.ejb.Local;

/**
 * Local interface for the unified mail service. Provides backend-agnostic
 * mail operations for both IMAP/SMTP and Microsoft Graph API mailboxes.
 *
 * @author jens
 */
@Local
public interface EmailServiceLocal {

    /**
     * Returns the cached OAuth access token for the given mailbox.
     * @param mailboxId the mailbox ID
     * @return the access token, or null if not available
     * @throws Exception if the mailbox does not exist
     */
    String getAuthToken(String mailboxId) throws Exception;

    /**
     * Forces a refresh of the OAuth access token for the given mailbox.
     * @param mailboxId the mailbox ID
     * @return true if the token was successfully refreshed
     * @throws Exception if the mailbox does not exist or token refresh fails
     */
    boolean updateAuthToken(String mailboxId) throws Exception;

    /**
     * Lists all mail folders for the given mailbox.
     * @param mailboxId the mailbox ID
     * @return list of mail folders with metadata
     * @throws Exception if the mailbox does not exist or access fails
     */
    List<MailFolderDTO> listFolders(String mailboxId) throws Exception;

    /**
     * Lists a mailbox's folders, optionally omitting hidden folders and/or per-folder counts.
     * @param includeHidden when false, hidden folders (and their descendants) are omitted
     * @param includeCounts when false, unread/total counts are not computed (returned as -1)
     */
    List<MailFolderDTO> listFolders(String mailboxId, boolean includeHidden, boolean includeCounts) throws Exception;

    /** Returns the folders the user explicitly hid (that still exist), without counts. */
    List<MailFolderDTO> getHiddenFolders(String mailboxId) throws Exception;

    /** Hides or unhides a folder for a mailbox (persisted under folders.hidden). */
    void setFolderHidden(String mailboxId, String folderId, boolean hidden) throws Exception;

    /** Computes unread/total counts for a single folder: int[]{unread, total}. */
    int[] getFolderCounts(String mailboxId, String folderId) throws Exception;

    /**
     * Lists messages in a folder with pagination support.
     * @param mailboxId the mailbox ID
     * @param folderId the folder ID
     * @param top maximum number of messages to return
     * @param offset number of messages to skip
     * @return list of message metadata
     * @throws Exception if access fails
     */
    List<MailMessageDTO> listMessages(String mailboxId, String folderId, int top, int offset) throws Exception;

    List<MailMessageDTO> listMessages(String mailboxId, String folderId, int top, int offset, java.util.Date sinceDate, boolean unreadOnly) throws Exception;

    List<MailMessageDTO> listMessages(String mailboxId, String folderId, int top, int offset, java.util.Date sinceDate, boolean unreadOnly, String searchTerm) throws Exception;

    /**
     * Retrieves a full message by its opaque reference.
     * @param mailboxId the mailbox ID
     * @param messageRef opaque message reference
     * @return full message with body content
     * @throws Exception if the message is not found or access fails
     */
    MailMessageDTO getMessage(String mailboxId, String messageRef) throws Exception;

    MailMessageDTO getMessage(String mailboxId, String messageRef, boolean includeAttachmentMetadata) throws Exception;

    MailAttachmentDTO getAttachmentContent(String mailboxId, String messageRef, String attachmentId) throws Exception;

    /**
     * Retrieves attachments for a message.
     * @param mailboxId the mailbox ID
     * @param messageRef opaque message reference
     * @return list of attachments with content
     * @throws Exception if the message is not found or access fails
     */
    List<MailAttachmentDTO> getAttachments(String mailboxId, String messageRef) throws Exception;

    /**
     * Sends an email through the appropriate backend.
     * @param mailboxId the mailbox ID
     * @param to comma-separated recipient addresses
     * @param cc comma-separated CC addresses
     * @param bcc comma-separated BCC addresses
     * @param subject the email subject
     * @param body the email body
     * @param contentType the body content type (text/plain or text/html)
     * @param attachments list of attachments to include
     * @param priority email priority (high, normal, low)
     * @param readReceipt whether to request a read receipt
     * @param deliveryReceipt whether to request a delivery receipt (DSN)
     * @param inReplyTo Message-ID of the message being replied to
     * @param references References header for threading
     * @return null if the message was sent and, where applicable, filed into the mailbox's 'Sent'
     * folder; otherwise a user-facing (German) warning: the message HAS been sent, but could not be
     * copied into the IMAP 'Sent' folder (e.g. no 'Sent' folder found, quota exceeded, IMAP login
     * failed). Exchange (Microsoft Graph) mailboxes always return null, Exchange files the message itself.
     * @throws Exception if sending fails
     */
    String sendMail(String mailboxId, String to, String cc, String bcc, String subject, String body, String contentType, List<MailAttachmentDTO> attachments, String priority, boolean readReceipt, boolean deliveryReceipt, String inReplyTo, String references) throws Exception;

    /**
     * Sends an email exactly like {@link #sendMail} - same backends, permissions and Sent folder
     * handling - and returns the sent message as RFC 822 bytes, so that it can be filed into a case
     * as it went out instead of as a reconstruction.
     * <p>
     * For SMTP mailboxes this is the transported message itself, including Message-ID, date and
     * inline image structure. Microsoft Graph does not hand back the sent message; for Exchange
     * mailboxes the returned message is built from the same recipients, subject, body and
     * attachments. In both cases the copy carries the Bcc header, like the copy in the Sent folder.
     *
     * @return the sent message as .eml bytes
     * @throws Exception if sending fails - nothing is returned then
     * @see #sendMail
     */
    byte[] sendMailReturningEml(String mailboxId, String to, String cc, String bcc, String subject, String body, String contentType, List<MailAttachmentDTO> attachments, String priority, boolean readReceipt, boolean deliveryReceipt, String inReplyTo, String references) throws Exception;

    /**
     * Builds a new email exactly like {@link #sendMailReturningEml} would send it - same sender,
     * recipient encoding, subject, body and attachments - but does NOT send it and does not touch
     * any folder of the mailbox. Used to file an unsent draft into a case.
     * <p>
     * The message carries the header {@code X-Unsent: 1}, so that mail clients open it as an
     * editable draft. Priority is normal, no receipts are requested.
     *
     * @param mailboxId the mailbox the draft is written from; the caller needs access to it
     * @param to comma-separated recipients
     * @param cc comma-separated copy recipients, or null
     * @param bcc comma-separated blind copy recipients, or null
     * @param subject the subject
     * @param body the message body, including any signature
     * @param contentType content type of the body, e.g. text/plain or text/html
     * @param attachments attachments to embed, or null
     * @return the unsent message as .eml bytes
     * @throws Exception if the mailbox is not accessible or the message cannot be built
     */
    byte[] buildMailAsEml(String mailboxId, String to, String cc, String bcc, String subject, String body, String contentType, List<MailAttachmentDTO> attachments) throws Exception;

    /**
     * Moves a message to another folder.
     * @param mailboxId the mailbox ID
     * @param messageRef opaque message reference
     * @param targetFolderId the target folder ID
     * @throws Exception if the operation fails
     */
    void moveMessage(String mailboxId, String messageRef, String targetFolderId) throws Exception;

    /**
     * Deletes a message.
     * @param mailboxId the mailbox ID
     * @param messageRef opaque message reference
     * @throws Exception if the operation fails
     */
    void deleteMessage(String mailboxId, String messageRef) throws Exception;

    /**
     * Bulk-deletes a set of messages from a single mailbox. References may
     * point to different source folders; the server groups them internally
     * so each IMAP folder is opened and expunged at most once per batch.
     * For Microsoft 365 (Graph API) mailboxes, deletes are issued one by one
     * because the Graph API has no native bulk-delete endpoint, but cache
     * invalidation and the inbox unread-count refresh happen exactly once
     * for the whole batch.
     * <p>
     * Individual failures do not abort the batch. The returned list contains
     * the references that could not be deleted; an empty list indicates full
     * success.
     * @param mailboxId the mailbox ID
     * @param messageRefs opaque message references; may be empty
     * @return the list of references that could not be deleted (empty on success)
     * @throws Exception if the mailbox cannot be resolved or a fatal error occurs
     */
    List<String> deleteMessages(String mailboxId, List<String> messageRefs) throws Exception;

    /**
     * Marks a message as read or unread.
     * @param mailboxId the mailbox ID
     * @param messageRef opaque message reference
     * @param read true to mark as read, false to mark as unread
     * @throws Exception if the operation fails
     */
    void markAsRead(String mailboxId, String messageRef, boolean read) throws Exception;

    /**
     * Checks whether new messages have been detected for a mailbox since the
     * last listMessages() call. This method reads from server RAM only and
     * does not trigger any backend calls.
     * @param mailboxId the mailbox ID
     * @return true if new messages are available
     * @throws Exception if the mailbox does not exist
     */
    boolean hasNewMessages(String mailboxId) throws Exception;

    /**
     * Tests the connection to a mailbox by attempting to authenticate and
     * list folders.
     * @param mailboxId the mailbox ID
     * @return null on success, or a descriptive error message on failure
     * @throws Exception if the mailbox does not exist
     */
    String testConnection(String mailboxId) throws Exception;

    MailFolderDTO createFolder(String mailboxId, String parentFolderId, String folderName) throws Exception;

    void deleteFolder(String mailboxId, String folderId) throws Exception;

    void emptyTrash(String mailboxId, String trashFolderId) throws Exception;

    void invalidateCaches(String mailboxId) throws Exception;

    void appendToFolder(String mailboxId, String folderId, String to, String cc, String bcc, String subject, String body, String contentType, List<MailAttachmentDTO> attachments, boolean markAsRead) throws Exception;

    byte[] getMessageAsEml(String mailboxId, String messageRef) throws Exception;

    /**
     * Asynchronously pre-fetches full message data (body + attachment metadata)
     * for the given message references. Results are stored in an internal cache
     * and returned by subsequent getMessage() calls.
     * @param mailboxId the mailbox ID
     * @param folderId the folder ID (for cache invalidation tracking)
     * @param messageRefs list of message references to pre-fetch
     */
    @javax.ejb.Asynchronous
    void prefetchInboxMessages(String mailboxId, String folderId, List<String> messageRefs);

    // ==================== Internal methods (no security check) ====================
    // These are intended for server-internal callers like MailboxScannerTask
    // that run without a security context.

    /**
     * Lists all mail folders for the given mailbox. No security check.
     * @param mailboxId the mailbox ID
     * @return list of mail folders with metadata
     * @throws Exception if the mailbox does not exist or access fails
     */
    List<MailFolderDTO> listFoldersInternal(String mailboxId) throws Exception;

    /**
     * Lists messages in a folder. No security check.
     * @param mailboxId the mailbox ID
     * @param folderId the folder ID
     * @param top maximum number of messages to return
     * @param offset number of messages to skip
     * @param sinceDate only return messages since this date (may be null)
     * @param unreadOnly only return unread messages
     * @param searchTerm search term to filter messages (may be null)
     * @return list of message metadata
     * @throws Exception if access fails
     */
    /**
     * Lists the messages of a mailbox's inbox received after a point in time, oldest first, for the
     * scheduled prompts with the trigger "new e-mail". Checks the caller's access to the mailbox,
     * reads directly from the backend and does not reset the mailbox's "new messages" flag.
     *
     * @param mailboxId the mailbox
     * @param since only messages received strictly after this time
     * @param max maximum number of messages to read from the backend (newest first)
     * @return the messages, oldest first
     * @throws Exception if the caller has no access or the backend fails
     */
    List<MailMessageDTO> listInboxMessagesSince(String mailboxId, java.util.Date since, int max) throws Exception;

    List<MailMessageDTO> listMessagesInternal(String mailboxId, String folderId, int top, int offset, java.util.Date sinceDate, boolean unreadOnly, String searchTerm) throws Exception;

    /**
     * Retrieves a full message by its opaque reference. No security check.
     * @param mailboxId the mailbox ID
     * @param messageRef opaque message reference
     * @return full message with body content
     * @throws Exception if the message is not found or access fails
     */
    MailMessageDTO getMessageInternal(String mailboxId, String messageRef) throws Exception;

    /**
     * Retrieves attachments with content for a message. No security check.
     * @param mailboxId the mailbox ID
     * @param messageRef opaque message reference
     * @return list of attachments with content
     * @throws Exception if the message is not found or access fails
     */
    List<MailAttachmentDTO> getAttachmentsInternal(String mailboxId, String messageRef) throws Exception;

    /**
     * Moves a message to another folder. No security check.
     * @param mailboxId the mailbox ID
     * @param messageRef opaque message reference
     * @param targetFolderId the target folder ID
     * @throws Exception if the operation fails
     */
    void moveMessageInternal(String mailboxId, String messageRef, String targetFolderId) throws Exception;

    /**
     * Creates a new mail folder. No security check.
     * @param mailboxId the mailbox ID
     * @param parentFolderId the parent folder ID (may be null for top-level)
     * @param folderName the name of the new folder
     * @return the created folder
     * @throws Exception if the operation fails
     */
    MailFolderDTO createFolderInternal(String mailboxId, String parentFolderId, String folderName) throws Exception;

    /**
     * Returns the raw EML bytes for a message. No security check.
     * @param mailboxId the mailbox ID
     * @param messageRef opaque message reference
     * @return EML content as byte array
     * @throws Exception if the message is not found or access fails
     */
    byte[] getMessageAsEmlInternal(String mailboxId, String messageRef) throws Exception;

    /**
     * Returns the most recent inbox unread-message counts for the given mailboxes from server RAM
     * (filled by the periodic poll); the mail servers are not contacted. Mailboxes the caller may not
     * access are left out, mailboxes that have not been polled yet are returned with a count of 0.
     * @param mailboxIds the mailbox IDs to query
     * @return a map from mailbox ID to the cached inbox unread count
     * @throws Exception on unexpected failure
     */
    java.util.Map<String, Integer> getInboxUnreadCounts(List<String> mailboxIds) throws Exception;
}
