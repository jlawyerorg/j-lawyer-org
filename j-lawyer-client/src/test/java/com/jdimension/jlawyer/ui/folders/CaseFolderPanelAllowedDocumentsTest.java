package com.jdimension.jlawyer.ui.folders;

import com.jdimension.jlawyer.persistence.ArchiveFileDocumentsBean;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import static org.junit.Assert.*;
import org.junit.Test;

/**
 * The calendar entry filter of the document list: linked documents pass, and so do their child
 * documents (e.g. a PDF created from a linked letter).
 */
public class CaseFolderPanelAllowedDocumentsTest {

    private static ArchiveFileDocumentsBean doc(String id, String parentId) {
        ArchiveFileDocumentsBean d = new ArchiveFileDocumentsBean(id);
        d.setParentId(parentId);
        return d;
    }

    @Test
    public void inactiveFilterLetsEverythingPass() {
        assertTrue(CaseFolderPanel.passesAllowedDocuments(doc("a", null), new HashMap<>(), null));
    }

    @Test
    public void linkedChildAndUnrelatedDocuments() {
        ArchiveFileDocumentsBean letter = doc("letter", null);
        ArchiveFileDocumentsBean pdf = doc("pdf", "letter");
        ArchiveFileDocumentsBean pdfAttachment = doc("att", "pdf");
        ArchiveFileDocumentsBean other = doc("other", null);
        Map<String, ArchiveFileDocumentsBean> byId = new HashMap<>();
        for (ArchiveFileDocumentsBean d : Arrays.asList(letter, pdf, pdfAttachment, other)) {
            byId.put(d.getId(), d);
        }
        Set<String> allowed = new HashSet<>(Arrays.asList("letter"));

        assertTrue(CaseFolderPanel.passesAllowedDocuments(letter, byId, allowed));
        assertTrue(CaseFolderPanel.passesAllowedDocuments(pdf, byId, allowed));
        assertTrue(CaseFolderPanel.passesAllowedDocuments(pdfAttachment, byId, allowed));
        assertFalse(CaseFolderPanel.passesAllowedDocuments(other, byId, allowed));
    }

    @Test
    public void emptyFilterHidesEverything() {
        assertFalse(CaseFolderPanel.passesAllowedDocuments(doc("a", null), new HashMap<>(), new HashSet<>()));
    }

    @Test
    public void parentCyclesTerminate() {
        ArchiveFileDocumentsBean a = doc("a", "b");
        ArchiveFileDocumentsBean b = doc("b", "a");
        Map<String, ArchiveFileDocumentsBean> byId = new HashMap<>();
        byId.put("a", a);
        byId.put("b", b);
        assertFalse(CaseFolderPanel.passesAllowedDocuments(a, byId, new HashSet<>(Arrays.asList("x"))));
    }
}
