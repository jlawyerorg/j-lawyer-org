package com.jdimension.jlawyer.client.assistant;

import com.jdimension.jlawyer.client.bea.BeaAccess;
import com.jdimension.jlawyer.email.FolderMatch;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ArchiveFileDocumentsBean;
import com.jdimension.jlawyer.services.ArchiveFileServiceRemote;
import com.jdimension.jlawyer.services.BeaServiceRemote;
import com.jdimension.jlawyer.services.DocumentMetadata;
import com.jdimension.jlawyer.services.bea.rest.BeaAttachment;
import com.jdimension.jlawyer.services.bea.rest.BeaFolder;
import com.jdimension.jlawyer.services.bea.rest.BeaMessage;
import com.jdimension.jlawyer.services.bea.rest.BeaMessageFilter;
import com.jdimension.jlawyer.services.bea.rest.BeaMessageHeader;
import com.jdimension.jlawyer.services.bea.rest.BeaPostbox;
import com.jdimension.jlawyer.services.bea.rest.BeaRecipient;
import com.jdimension.jlawyer.services.bea.rest.BeaVerificationResult;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.log4j.Logger;
import org.json.simple.JsonObject;

/**
 * Client-side implementation of the beA tools search_bea_messages, get_bea_message,
 * list_bea_folders, move_bea_message_to_folder and save_bea_message_to_case. Same behaviour as
 * the server-side BeaTools; beA is accessed with the certificate of the logged in user.
 */
class BeaToolSupport {

    private static final Logger log = Logger.getLogger(BeaToolSupport.class.getName());

    private final ToolRegistry registry;

    BeaToolSupport(ToolRegistry registry) {
        this.registry = registry;
    }

    private static String arg(JsonObject args, String key) {
        Object v = args.get(key);
        return v == null ? null : v.toString();
    }

    private static boolean boolArg(JsonObject args, String key) {
        return "true".equalsIgnoreCase(String.valueOf(args.get(key)).trim());
    }

    static final int MAX_BEA_RESULTS = 50;
    static final int MAX_BEA_BODY_CHARS = 30000;

    String execute(String toolId, JsonObject args) throws Exception {
        BeaServiceRemote bea = ToolJsonUtils.getLocator().lookupBeaServiceRemote();
        switch (toolId) {
            case "search_bea_messages":
                return executeSearch(args, bea);
            case "get_bea_message":
                return executeGetMessage(args, bea);
            case "list_bea_folders":
                return executeListFolders(args, bea);
            case "move_bea_message_to_folder":
                return executeMove(args, bea);
            case "save_bea_message_to_case":
                return executeSaveToCase(args, bea);
            default:
                return ToolJsonUtils.error("Unbekanntes Werkzeug: " + toolId);
        }
    }

    // =========================================================================
    // postboxes and folders
    // =========================================================================

    /**
     * @return the postboxes of the caller, restricted to the given SAFE-ID if any
     * @throws IllegalArgumentException if the SAFE-ID is not one of the caller's postboxes
     */
    private static List<BeaPostbox> postboxes(BeaServiceRemote bea, String safeId) throws Exception {
        List<BeaPostbox> all = bea.getPostboxes();
        if (all == null) {
            all = new ArrayList<>();
        }
        if (safeId == null || safeId.trim().isEmpty()) {
            return all;
        }
        for (BeaPostbox pb : all) {
            if (safeId.trim().equals(pb.getSafeId())) {
                return Collections.singletonList(pb);
            }
        }
        throw new IllegalArgumentException("beA-Postfach nicht gefunden oder kein Zugriff: " + safeId + " - die Postfächer liefert list_bea_folders.");
    }

    /**
     * @param folder name or type of a folder, empty for the inbox
     */
    static BeaFolder selectFolder(List<BeaFolder> folders, String folder) {
        if (folders == null) {
            return null;
        }
        String wanted = folder == null || folder.trim().isEmpty() ? BeaFolder.TYPE_INBOX : folder.trim();
        for (BeaFolder f : folders) {
            if (wanted.equalsIgnoreCase(f.getName())) {
                return f;
            }
        }
        for (BeaFolder f : folders) {
            if (wanted.equalsIgnoreCase(f.getType())) {
                return f;
            }
        }
        return null;
    }

    static String folderId(BeaFolder f) {
        return String.valueOf(f.getId());
    }

    static String parentId(BeaFolder f) {
        return String.valueOf(f.getParentId());
    }

    private String executeListFolders(JsonObject args, BeaServiceRemote bea) throws Exception {
        List<BeaPostbox> boxes;
        try {
            boxes = postboxes(bea, arg(args, "safeId"));
        } catch (IllegalArgumentException iae) {
            return ToolJsonUtils.error(iae.getMessage());
        }
        StringBuilder sb = new StringBuilder("{\"postboxes\": [");
        for (int i = 0; i < boxes.size(); i++) {
            BeaPostbox pb = boxes.get(i);
            if (i > 0) {
                sb.append(", ");
            }
            sb.append("{\"safeId\": \"").append(ToolJsonUtils.escapeJson(pb.getSafeId())).append("\"");
            sb.append(", \"name\": \"").append(ToolJsonUtils.escapeJson(pb.getDisplayName())).append("\"");
            sb.append(", \"folders\": [");
            List<BeaFolder> folders = bea.getFolders(pb.getSafeId());
            if (folders != null) {
                for (int j = 0; j < folders.size(); j++) {
                    BeaFolder f = folders.get(j);
                    if (j > 0) {
                        sb.append(", ");
                    }
                    sb.append("{\"folderId\": \"").append(folderId(f)).append("\"");
                    sb.append(", \"name\": \"").append(ToolJsonUtils.escapeJson(f.getName())).append("\"");
                    if (f.getParentId() > 0) {
                        sb.append(", \"parentFolderId\": \"").append(parentId(f)).append("\"");
                    }
                    sb.append(", \"type\": \"").append(ToolJsonUtils.escapeJson(f.getType())).append("\"");
                    sb.append(", \"unread\": ").append(f.getUnreadMessageCount()).append("}");
                }
            }
            sb.append("]}");
        }
        sb.append("]}");
        return sb.toString();
    }

    // =========================================================================
    // search_bea_messages
    // =========================================================================

    private String executeSearch(JsonObject args, BeaServiceRemote bea) throws Exception {
        List<BeaPostbox> boxes;
        try {
            boxes = postboxes(bea, arg(args, "safeId"));
        } catch (IllegalArgumentException iae) {
            return ToolJsonUtils.error(iae.getMessage());
        }
        int max = MAX_BEA_RESULTS;
        Integer maxResults = ToolJsonUtils.toInteger(args.get("maxResults"));
        if (maxResults != null && maxResults > 0) {
            max = Math.min(maxResults, MAX_BEA_RESULTS);
        }
        BeaMessageFilter filter = new BeaMessageFilter();
        filter.setSortCriterion("RECEIVED");
        filter.setSortDirection("DESC");
        filter.setLimit(max);
        String from = arg(args, "fromDate");
        if (from != null && !from.trim().isEmpty()) {
            Date d = ToolJsonUtils.parseIsoDate(from.trim());
            if (d == null) {
                return ToolJsonUtils.error("Ungültiges fromDate, erwartet yyyy-MM-dd: " + from);
            }
            filter.setReceivedFrom(d);
        }
        String to = arg(args, "toDate");
        if (to != null && !to.trim().isEmpty()) {
            Date d = ToolJsonUtils.parseIsoDate(to.trim());
            if (d == null) {
                return ToolJsonUtils.error("Ungültiges toDate, erwartet yyyy-MM-dd: " + to);
            }
            filter.setReceivedTo(endOfDay(d));
        }
        String sender = arg(args, "sender");
        if (sender != null && !sender.trim().isEmpty()) {
            filter.setSenderNameContains(sender.trim());
        }
        filter.setOnlyNew(boolArg(args, "unreadOnly"));

        String folderArg = arg(args, "folder");
        List<BeaMessageHeader> hits = new ArrayList<>();
        Map<BeaMessageHeader, String> folderNames = new HashMap<>();
        Map<BeaMessageHeader, String> safeIds = new HashMap<>();
        List<String> warnings = new ArrayList<>();
        for (BeaPostbox pb : boxes) {
            BeaFolder folder = selectFolder(bea.getFolders(pb.getSafeId()), folderArg);
            if (folder == null) {
                warnings.add("Im beA-Postfach " + pb.getDisplayName() + " gibt es keinen Ordner '" + (folderArg == null ? "Posteingang" : folderArg) + "'.");
                continue;
            }
            List<BeaMessageHeader> found = bea.searchMessages(pb.getSafeId(), folder.getId(), filter);
            if (found != null) {
                for (BeaMessageHeader h : found) {
                    hits.add(h);
                    folderNames.put(h, folder.getName());
                    safeIds.put(h, pb.getSafeId());
                }
            }
        }
        hits.sort((a, b) -> {
            Date da = a.getReceptionTime() == null ? new Date(0) : a.getReceptionTime();
            Date db = b.getReceptionTime() == null ? new Date(0) : b.getReceptionTime();
            return db.compareTo(da);
        });
        boolean truncated = hits.size() > max;
        if (truncated) {
            hits = hits.subList(0, max);
        }
        StringBuilder sb = new StringBuilder("{\"total\": ").append(hits.size()).append(", \"messages\": [");
        for (int i = 0; i < hits.size(); i++) {
            BeaMessageHeader h = hits.get(i);
            if (i > 0) {
                sb.append(", ");
            }
            sb.append("{\"safeId\": \"").append(ToolJsonUtils.escapeJson(safeIds.get(h))).append("\"");
            sb.append(", \"messageId\": \"").append(ToolJsonUtils.escapeJson(h.getId())).append("\"");
            sb.append(", \"folder\": \"").append(ToolJsonUtils.escapeJson(folderNames.get(h))).append("\"");
            sb.append(", \"subject\": \"").append(ToolJsonUtils.escapeJson(h.getSubject())).append("\"");
            sb.append(", \"sender\": \"").append(ToolJsonUtils.escapeJson(h.getSender())).append("\"");
            if (h.getRecipientName() != null) {
                sb.append(", \"recipient\": \"").append(ToolJsonUtils.escapeJson(h.getRecipientName())).append("\"");
            }
            if (h.getReceptionTime() != null) {
                sb.append(", \"received\": \"").append(DocumentToolSupport.formatDateTime(h.getReceptionTime())).append("\"");
            }
            appendIfSet(sb, "referenceJustice", h.getReferenceJustice());
            appendIfSet(sb, "referenceNumber", h.getReferenceNumber());
            sb.append(", \"read\": ").append(h.isRead()).append("}");
        }
        sb.append("]");
        if (truncated) {
            sb.append(", \"truncated\": true");
        }
        if (!warnings.isEmpty()) {
            sb.append(", \"warnings\": ").append(DocumentToolSupport.stringArray(warnings));
        }
        sb.append("}");
        return sb.toString();
    }

    private static Date endOfDay(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        c.set(Calendar.HOUR_OF_DAY, 23);
        c.set(Calendar.MINUTE, 59);
        c.set(Calendar.SECOND, 59);
        c.set(Calendar.MILLISECOND, 999);
        return c.getTime();
    }

    private static void appendIfSet(StringBuilder sb, String key, String value) {
        if (value != null && !value.trim().isEmpty()) {
            sb.append(", \"").append(key).append("\": \"").append(ToolJsonUtils.escapeJson(value)).append("\"");
        }
    }

    // =========================================================================
    // get_bea_message
    // =========================================================================

    private String executeGetMessage(JsonObject args, BeaServiceRemote bea) throws Exception {
        String safeId = arg(args, "safeId");
        String messageId = arg(args, "messageId");
        if (safeId == null || safeId.trim().isEmpty() || messageId == null || messageId.trim().isEmpty()) {
            return ToolJsonUtils.error("safeId und messageId sind anzugeben");
        }
        try {
            postboxes(bea, safeId);
        } catch (IllegalArgumentException iae) {
            return ToolJsonUtils.error(iae.getMessage());
        }
        int max = MAX_BEA_BODY_CHARS;
        Integer maxChars = ToolJsonUtils.toInteger(args.get("maxChars"));
        if (maxChars != null) {
            if (maxChars <= 0) {
                return ToolJsonUtils.error("maxChars muss größer als 0 sein, angegeben: " + maxChars);
            }
            max = Math.min(maxChars, MAX_BEA_BODY_CHARS);
        }
        BeaMessage m = bea.getMessage(safeId.trim(), messageId.trim(), false);
        if (m == null) {
            return ToolJsonUtils.error("beA-Nachricht nicht gefunden: " + messageId);
        }
        return messageJson(safeId.trim(), m, max);
    }

    /**
     * JSON of a beA message without attachment content.
     */
    static String messageJson(String safeId, BeaMessage m, int maxBodyChars) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"safeId\": \"").append(ToolJsonUtils.escapeJson(safeId)).append("\"");
        sb.append(", \"messageId\": \"").append(ToolJsonUtils.escapeJson(m.getId())).append("\"");
        sb.append(", \"subject\": \"").append(ToolJsonUtils.escapeJson(m.getSubject())).append("\"");
        sb.append(", \"sender\": \"").append(ToolJsonUtils.escapeJson(m.getSenderName())).append("\"");
        appendIfSet(sb, "senderSafeId", m.getSenderSafeId());
        sb.append(", \"recipients\": [");
        if (m.getRecipients() != null) {
            for (int i = 0; i < m.getRecipients().size(); i++) {
                BeaRecipient r = m.getRecipients().get(i);
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append("{\"name\": \"").append(ToolJsonUtils.escapeJson(r.getName())).append("\"");
                appendIfSet(sb, "safeId", r.getSafeId());
                sb.append("}");
            }
        }
        sb.append("]");
        if (m.getReceptionTime() != null) {
            sb.append(", \"received\": \"").append(DocumentToolSupport.formatDateTime(m.getReceptionTime())).append("\"");
        }
        appendIfSet(sb, "referenceJustice", m.getReferenceJustice());
        appendIfSet(sb, "referenceNumber", m.getReferenceNumber());
        sb.append(", \"eebRequested\": ").append(m.isEebRequested());
        sb.append(", \"read\": ").append(m.isRead());
        sb.append(", \"attachments\": [");
        if (m.getAttachments() != null) {
            boolean first = true;
            for (BeaAttachment a : m.getAttachments()) {
                if (a.isTechnicalAttachment()) {
                    continue;
                }
                if (!first) {
                    sb.append(", ");
                }
                first = false;
                sb.append("{\"name\": \"").append(ToolJsonUtils.escapeJson(a.getName())).append("\"");
                appendIfSet(sb, "alias", a.getAlias());
                if (a.getSize() > 0) {
                    sb.append(", \"size\": ").append(a.getSize());
                }
                sb.append("}");
            }
        }
        sb.append("]");
        String body = m.getBody() == null ? "" : m.getBody();
        boolean truncated = body.length() > maxBodyChars;
        if (truncated) {
            body = body.substring(0, maxBodyChars);
        }
        sb.append(", \"body\": \"").append(ToolJsonUtils.escapeJson(body)).append("\"");
        if (truncated) {
            sb.append(", \"truncated\": true");
        }
        sb.append("}");
        return sb.toString();
    }

    // =========================================================================
    // move_bea_message_to_folder
    // =========================================================================

    String executeMove(JsonObject args, BeaServiceRemote bea) throws Exception {
        String safeId = arg(args, "safeId");
        String messageId = arg(args, "messageId");
        if (safeId == null || safeId.trim().isEmpty() || messageId == null || messageId.trim().isEmpty()) {
            return ToolJsonUtils.error("safeId und messageId sind anzugeben");
        }
        safeId = safeId.trim();
        try {
            postboxes(bea, safeId);
        } catch (IllegalArgumentException iae) {
            return ToolJsonUtils.error(iae.getMessage());
        }
        List<BeaFolder> folders = bea.getFolders(safeId);
        String folderIdArg = arg(args, "folderId");
        String folderName = arg(args, "folderName");
        BeaFolder target;
        boolean created = false;
        if (folderIdArg != null && !folderIdArg.trim().isEmpty()) {
            target = FolderMatch.byId(folders, folderIdArg, BeaToolSupport::folderId);
            if (target == null) {
                return ToolJsonUtils.error("Ordner nicht gefunden: " + folderIdArg + " - die Ordner liefert list_bea_folders.");
            }
        } else {
            String nameError = FolderMatch.checkNewFolderName(folderName);
            if (nameError != null) {
                return ToolJsonUtils.error("Bitte folderId oder folderName angeben. " + nameError);
            }
            String parentArg = arg(args, "parentFolderId");
            BeaFolder parent = parentArg != null && !parentArg.trim().isEmpty()
                    ? FolderMatch.byId(folders, parentArg, BeaToolSupport::folderId)
                    : selectFolder(folders, null);
            if (parent == null) {
                return ToolJsonUtils.error("Übergeordneter Ordner nicht gefunden: " + (parentArg == null ? "Posteingang" : parentArg));
            }
            target = FolderMatch.childByName(folders, folderId(parent), folderName, BeaToolSupport::parentId, BeaFolder::getName);
            if (target == null) {
                if (!boolArg(args, "createIfMissing")) {
                    return ToolJsonUtils.error("Im Ordner '" + parent.getName() + "' gibt es keinen Unterordner '" + folderName.trim()
                            + "'. Mit createIfMissing=true wird er angelegt.");
                }
                target = bea.createFolder(safeId, folderName.trim(), parent.getId());
                if (target == null) {
                    return ToolJsonUtils.error("Ordner konnte nicht angelegt werden: " + folderName);
                }
                created = true;
            }
        }
        // moving to the trash is a deletion, that is left to the user
        if (BeaFolder.TYPE_TRASH.equals(target.getType())) {
            return ToolJsonUtils.error("beA-Nachrichten können mit diesem Werkzeug nicht in den Papierkorb verschoben werden.");
        }
        bea.moveMessage(safeId, messageId.trim(), target.getId());
        return "{\"success\": true, \"safeId\": \"" + ToolJsonUtils.escapeJson(safeId) + "\", \"messageId\": \"" + ToolJsonUtils.escapeJson(messageId.trim())
                + "\", \"folderId\": \"" + folderId(target) + "\", \"folderName\": \"" + ToolJsonUtils.escapeJson(target.getName())
                + "\", \"folderCreated\": " + created + "}";
    }

    // =========================================================================
    // save_bea_message_to_case
    // =========================================================================

    /**
     * File name of a beA message stored in a case, same as the beA inbox: the message id, then the
     * name of the export (reference_subject_sender--recipient.bea).
     */
    static String beaFileName(BeaMessage msg) {
        String refNum = msg.getReferenceNumber() != null ? msg.getReferenceNumber() : "";
        String subj = msg.getSubject() != null ? msg.getSubject() : "";
        String sender = msg.getSenderName() != null ? msg.getSenderName() : "";
        String recipient = "";
        if (msg.getRecipients() != null && !msg.getRecipients().isEmpty() && msg.getRecipients().get(0).getName() != null) {
            recipient = msg.getRecipients().get(0).getName();
        }
        String fileName = refNum + "_" + subj + "_" + sender + "--" + recipient + ".bea";
        fileName = fileName.replaceAll("[^a-zA-Z0-9äöüÄÖÜß._\\-]", "_");
        return msg.getId() + "_" + fileName;
    }

    private String executeSaveToCase(JsonObject args, BeaServiceRemote bea) throws Exception {
        String safeId = arg(args, "safeId");
        String messageId = arg(args, "messageId");
        String caseId = arg(args, "caseId");
        if (safeId == null || safeId.trim().isEmpty() || messageId == null || messageId.trim().isEmpty()) {
            return ToolJsonUtils.error("safeId und messageId sind anzugeben");
        }
        if (caseId == null || caseId.trim().isEmpty()) {
            return ToolJsonUtils.error("Akten-ID (caseId) fehlt");
        }
        safeId = safeId.trim();
        messageId = messageId.trim();
        caseId = caseId.trim();
        try {
            postboxes(bea, safeId);
        } catch (IllegalArgumentException iae) {
            return ToolJsonUtils.error(iae.getMessage());
        }

        ArchiveFileServiceRemote afs = ToolJsonUtils.getLocator().lookupArchiveFileServiceRemote();
        ArchiveFileBean caseBean = afs.getArchiveFile(caseId);
        String caseError = ToolRegistry.checkCaseWritable(caseBean, caseId);
        if (caseError != null) {
            return caseError;
        }
        List<String> tagNames = new ArrayList<>();
        String tagError = this.registry.validateDocumentTags(arg(args, "tags"), tagNames);
        if (tagError != null) {
            return tagError;
        }

        BeaMessage m = bea.getMessage(safeId, messageId, true);
        if (m == null) {
            return ToolJsonUtils.error("beA-Nachricht nicht gefunden: " + messageId);
        }
        // the signature check report is part of the .bea file, like in the client
        try {
            BeaVerificationResult vr = bea.verifyMessage(safeId, messageId);
            if (vr != null) {
                m.setVerificationHtml(vr.getHtml());
                m.setVerificationStatus(vr.getStatus());
                m.setVerificationXml(vr.getXml());
            }
        } catch (Throwable t) {
            log.warn("Could not verify beA message " + messageId + " - storing it without verification data", t);
        }

        String docName = beaFileName(m);
        String uniqueName = this.registry.uniqueDocumentName(afs, caseId, docName);
        if (uniqueName == null) {
            return ToolJsonUtils.error("Es existiert bereits ein Dokument mit dem Namen " + docName + " in der Akte " + caseBean.getFileNumber() + ".");
        }

        // incoming: the sender; outgoing (sent from this postbox): the first recipient
        boolean outgoing = safeId.equals(m.getSenderSafeId());
        int direction;
        String key;
        String name;
        int additional = 0;
        if (outgoing && m.getRecipients() != null && !m.getRecipients().isEmpty()) {
            direction = ArchiveFileDocumentsBean.CORRESPONDENT_OUT;
            key = m.getRecipients().get(0).getSafeId();
            name = m.getRecipients().get(0).getName();
            additional = m.getRecipients().size() - 1;
        } else {
            direction = ArchiveFileDocumentsBean.CORRESPONDENT_IN;
            key = m.getSenderSafeId();
            name = m.getSenderName();
        }
        DocumentMetadata resolved = afs.resolveCorrespondent(caseId, DocumentMetadata.KEY_BEA_SAFEID, key, name, direction);
        DocumentMetadata md = new DocumentMetadata(m.getSubject(), m.getReceptionTime(), resolved.getCorrespondentId(), resolved.getCorrespondentName(), resolved.getCorrespondentDirection());
        md.addAdditionalRecipients(additional);
        String keywords = arg(args, "keywords");
        if (keywords != null && !keywords.trim().isEmpty()) {
            md.setKeywords(keywords);
        }

        ArchiveFileDocumentsBean doc;
        try {
            doc = afs.addDocument(caseId, uniqueName, BeaAccess.exportMessage(m).getContent(), "", null, md);
        } catch (Exception ex) {
            log.warn("Unable to store beA message " + messageId + " in case " + caseId, ex);
            return ToolJsonUtils.error("Dokument konnte nicht in der Akte angelegt werden: " + ex.getMessage());
        }
        String folderId = arg(args, "folderId");
        ArchiveFileDocumentsBean stored = ToolRegistry.fileDocument(afs, doc, folderId, tagNames);

        List<ArchiveFileDocumentsBean> savedAttachments = new ArrayList<>();
        List<String> failedAttachments = new ArrayList<>();
        if (boolArg(args, "saveAttachments") && m.getAttachments() != null) {
            DocumentMetadata amd = new DocumentMetadata(null, m.getReceptionTime(), resolved.getCorrespondentId(), resolved.getCorrespondentName(), resolved.getCorrespondentDirection());
            amd.setParentId(doc.getId());
            for (BeaAttachment a : m.getAttachments()) {
                if (a.isTechnicalAttachment() || a.getContent() == null) {
                    continue;
                }
                String attachmentName = attachmentFileName(m, a);
                try {
                    String uniqueAttachmentName = this.registry.uniqueDocumentName(afs, caseId, attachmentName);
                    if (uniqueAttachmentName == null) {
                        failedAttachments.add(attachmentName);
                        continue;
                    }
                    ArchiveFileDocumentsBean ad = afs.addDocument(caseId, uniqueAttachmentName, a.getContent(), "", null, amd);
                    savedAttachments.add(ToolRegistry.fileDocument(afs, ad, folderId, null));
                } catch (Exception ex) {
                    log.warn("Unable to store attachment " + attachmentName + " of beA message " + messageId + " in case " + caseId, ex);
                    failedAttachments.add(attachmentName);
                }
            }
        }

        StringBuilder sb = ToolRegistry.filingResult(stored, caseBean, folderId, tagNames, savedAttachments.size());
        if (!savedAttachments.isEmpty()) {
            sb.append(", \"attachments\": [");
            for (int i = 0; i < savedAttachments.size(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append("{\"documentId\": \"").append(ToolJsonUtils.escapeJson(savedAttachments.get(i).getId())).append("\"");
                sb.append(", \"fileName\": \"").append(ToolJsonUtils.escapeJson(savedAttachments.get(i).getName())).append("\"}");
            }
            sb.append("]");
        }
        if (!failedAttachments.isEmpty()) {
            sb.append(", \"failedAttachments\": ").append(DocumentToolSupport.stringArray(failedAttachments));
        }
        sb.append("}");
        return sb.toString();
    }

    /**
     * Name of an attachment stored as a document of its own, like the client: the structured data
     * set gets the message id as prefix, because there is one per message.
     */
    static String attachmentFileName(BeaMessage m, BeaAttachment a) {
        String n = a.getName() == null ? "" : a.getName();
        if (n.equalsIgnoreCase("xjustiz_nachricht.xml")) {
            n = m.getId() + "_" + n;
        }
        n = com.jdimension.jlawyer.client.utils.FileUtils.sanitizeFileName(n);
        return n.trim().isEmpty() ? "Anhang" : n;
    }
}
