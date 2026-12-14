package com.jdimension.jlawyer.client.assistant;

import com.jdimension.jlawyer.client.events.EventBroker;
import com.jdimension.jlawyer.client.events.ScannerStatusEvent;
import com.jdimension.jlawyer.client.utils.FileUtils;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ArchiveFileDocumentsBean;
import com.jdimension.jlawyer.pojo.FileMetadata;
import com.jdimension.jlawyer.services.ArchiveFileServiceRemote;
import com.jdimension.jlawyer.services.DocumentMetadata;
import com.jdimension.jlawyer.services.IntegrationServiceRemote;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.log4j.Logger;
import org.json.simple.JsonObject;

/**
 * Client-side implementation of the tools for the central scan folder: list_scans, get_scan_text,
 * assign_scan_to_case and delete_scan. Same behaviour as the server-side ScanTools.
 */
class ScanToolSupport {

    private static final Logger log = Logger.getLogger(ScanToolSupport.class.getName());

    static final int MAX_SCAN_TEXT_CHARS = 30000;
    static final int MAX_LISTED_SCANS = 200;

    private final ToolRegistry registry;

    ScanToolSupport(ToolRegistry registry) {
        this.registry = registry;
    }

    private static IntegrationServiceRemote service() throws Exception {
        return ToolJsonUtils.getLocator().lookupIntegrationServiceRemote();
    }

    static String ocrStatusName(int ocrStatus) {
        switch (ocrStatus) {
            case FileMetadata.OCRSTATUS_WITHOCR:
                return "done";
            case FileMetadata.OCRSTATUS_WITHOUTOCR:
                return "none";
            case FileMetadata.OCRSTATUS_NOTSUPPORTED:
                return "notSupported";
            case FileMetadata.OCRSTATUS_PROCESSING:
                return "processing";
            case FileMetadata.OCRSTATUS_OPEN:
                return "open";
            default:
                return "unknown";
        }
    }

    private static String arg(JsonObject args, String key) {
        Object v = args.get(key);
        return v == null ? null : v.toString();
    }

    String listScans() throws Exception {
        HashMap<FileMetadata, Date> content = service().getObservedDirectoryContent();
        List<Map.Entry<FileMetadata, Date>> entries = new ArrayList<>(content == null ? Collections.emptyList() : content.entrySet());
        entries.sort((a, b) -> {
            Date da = a.getValue() == null ? new Date(0) : a.getValue();
            Date db = b.getValue() == null ? new Date(0) : b.getValue();
            return db.compareTo(da);
        });
        StringBuilder sb = new StringBuilder();
        sb.append("{\"total\": ").append(entries.size()).append(", \"scans\": [");
        int n = 0;
        for (Map.Entry<FileMetadata, Date> e : entries) {
            if (n >= MAX_LISTED_SCANS) {
                break;
            }
            if (n > 0) {
                sb.append(", ");
            }
            FileMetadata fm = e.getKey();
            sb.append("{\"fileName\": \"").append(ToolJsonUtils.escapeJson(fm.getFileName())).append("\"");
            if (e.getValue() != null) {
                sb.append(", \"modified\": \"").append(ToolJsonUtils.escapeJson(DocumentToolSupport.formatDateTime(e.getValue()))).append("\"");
            }
            sb.append(", \"size\": ").append(fm.getFileSize());
            sb.append(", \"ocrStatus\": \"").append(ocrStatusName(fm.getOcrStatus())).append("\"");
            if (fm.getSource() != null) {
                sb.append(", \"source\": \"").append(ToolJsonUtils.escapeJson(fm.getSource())).append("\"");
            }
            if (fm.getPrincipalId() != null) {
                sb.append(", \"from\": \"").append(ToolJsonUtils.escapeJson(fm.getPrincipalId())).append("\"");
            }
            sb.append("}");
            n++;
        }
        sb.append("]");
        if (entries.size() > MAX_LISTED_SCANS) {
            sb.append(", \"truncated\": true");
        }
        sb.append("}");
        return sb.toString();
    }

    private static FileMetadata findScan(IntegrationServiceRemote svc, String fileName) {
        HashMap<FileMetadata, Date> content = svc.getObservedDirectoryContent();
        if (content != null) {
            for (FileMetadata fm : content.keySet()) {
                if (fileName.equals(fm.getFileName())) {
                    return fm;
                }
            }
        }
        return null;
    }

    /**
     * Lets the scan panel and the status bar show the changed scan folder at once.
     */
    private static void publishScanFolder(IntegrationServiceRemote svc) {
        try {
            EventBroker.getInstance().publishEvent(new ScannerStatusEvent(svc.getObservedDirectoryContent()));
        } catch (Throwable t) {
            log.warn("Unable to refresh the scan folder", t);
        }
    }

    String getScanText(JsonObject args) throws Exception {
        String fileName = arg(args, "fileName");
        if (fileName == null || fileName.trim().isEmpty()) {
            return ToolJsonUtils.error("Dateiname (fileName) fehlt");
        }
        int max = MAX_SCAN_TEXT_CHARS;
        Integer maxChars = ToolJsonUtils.toInteger(args.get("maxChars"));
        if (maxChars != null) {
            if (maxChars <= 0) {
                return ToolJsonUtils.error("maxChars muss größer als 0 sein, angegeben: " + maxChars);
            }
            max = Math.min(maxChars, MAX_SCAN_TEXT_CHARS);
        }
        IntegrationServiceRemote svc = service();
        FileMetadata fm = findScan(svc, fileName.trim());
        if (fm == null) {
            return ToolJsonUtils.error("Scan nicht gefunden: " + fileName + " - die Scans liefert list_scans.");
        }
        String text = svc.getObservedFileText(fm.getFileName(), max + 1);
        boolean truncated = text != null && text.length() > max;
        if (truncated) {
            text = text.substring(0, max);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("{\"fileName\": \"").append(ToolJsonUtils.escapeJson(fm.getFileName())).append("\"");
        sb.append(", \"ocrStatus\": \"").append(ocrStatusName(fm.getOcrStatus())).append("\"");
        sb.append(", \"text\": \"").append(ToolJsonUtils.escapeJson(text == null ? "" : text)).append("\"");
        if (truncated) {
            sb.append(", \"truncated\": true");
        }
        if (text == null || text.trim().isEmpty()) {
            sb.append(", \"note\": \"Kein Text gefunden");
            if (fm.getOcrStatus() == FileMetadata.OCRSTATUS_OPEN || fm.getOcrStatus() == FileMetadata.OCRSTATUS_PROCESSING) {
                sb.append(" - die Texterkennung ist noch nicht abgeschlossen");
            }
            sb.append(".\"");
        }
        sb.append("}");
        return sb.toString();
    }

    String assignScanToCase(JsonObject args) throws Exception {
        String fileName = arg(args, "fileName");
        if (fileName == null || fileName.trim().isEmpty()) {
            return ToolJsonUtils.error("Dateiname (fileName) fehlt");
        }
        String caseId = arg(args, "caseId");
        if (caseId == null || caseId.trim().isEmpty()) {
            return ToolJsonUtils.error("Akten-ID (caseId) fehlt");
        }
        fileName = fileName.trim();
        caseId = caseId.trim();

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
        IntegrationServiceRemote svc = service();
        if (findScan(svc, fileName) == null) {
            return ToolJsonUtils.error("Scan nicht gefunden: " + fileName + " - die Scans liefert list_scans.");
        }
        String docName = documentName(fileName, arg(args, "newFileName"));
        String uniqueName = this.registry.uniqueDocumentName(afs, caseId, docName);
        if (uniqueName == null) {
            return ToolJsonUtils.error("Es existiert bereits ein Dokument mit dem Namen " + docName
                    + " in der Akte " + caseBean.getFileNumber() + " - bitte einen abweichenden newFileName angeben.");
        }
        String docId;
        try {
            docId = svc.assignObservedFile(fileName, caseId, uniqueName);
        } catch (Exception ex) {
            log.warn("Unable to assign scan " + fileName + " to case " + caseId, ex);
            return ToolJsonUtils.error("Dokument konnte nicht in der Akte angelegt werden: " + ex.getMessage());
        }
        if (docId == null) {
            return ToolJsonUtils.error("Scan nicht gefunden oder Scanordner nicht eingerichtet: " + fileName);
        }
        String keywords = arg(args, "keywords");
        if (keywords != null && !keywords.trim().isEmpty()) {
            DocumentMetadata md = new DocumentMetadata();
            md.setKeywords(keywords);
            afs.updateDocumentMetadata(docId, md);
        }
        String folderId = arg(args, "folderId");
        ArchiveFileDocumentsBean doc = ToolRegistry.fileDocument(afs, afs.getDocument(docId), folderId, tagNames);

        boolean deleted = false;
        if ("true".equalsIgnoreCase(String.valueOf(args.get("deleteScan")).trim())) {
            deleted = svc.removeObservedFile(fileName);
        }
        publishScanFolder(svc);
        StringBuilder sb = ToolRegistry.filingResult(doc, caseBean, folderId, tagNames, 0);
        sb.append(", \"scanFileName\": \"").append(ToolJsonUtils.escapeJson(fileName)).append("\"");
        sb.append(", \"scanDeleted\": ").append(deleted);
        sb.append("}");
        return sb.toString();
    }

    /**
     * @return the document name; the extension of the scan is always kept
     */
    static String documentName(String scanName, String newName) {
        if (newName == null || newName.trim().isEmpty()) {
            return FileUtils.sanitizeFileName(scanName);
        }
        String name = newName.trim();
        int dot = scanName.lastIndexOf('.');
        String ext = dot >= 0 ? scanName.substring(dot) : "";
        if (!ext.isEmpty() && !name.toLowerCase().endsWith(ext.toLowerCase())) {
            name = name + ext;
        }
        return FileUtils.sanitizeFileName(name);
    }

    String deleteScan(JsonObject args) throws Exception {
        String fileName = arg(args, "fileName");
        if (fileName == null || fileName.trim().isEmpty()) {
            return ToolJsonUtils.error("Dateiname (fileName) fehlt");
        }
        IntegrationServiceRemote svc = service();
        if (findScan(svc, fileName.trim()) == null) {
            return ToolJsonUtils.error("Scan nicht gefunden: " + fileName + " - die Scans liefert list_scans.");
        }
        if (!svc.removeObservedFile(fileName.trim())) {
            return ToolJsonUtils.error("Scan konnte nicht gelöscht werden: " + fileName);
        }
        publishScanFolder(svc);
        return "{\"success\": true, \"fileName\": \"" + ToolJsonUtils.escapeJson(fileName.trim()) + "\", \"deleted\": true}";
    }
}
