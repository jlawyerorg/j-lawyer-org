package com.jdimension.jlawyer.services;

import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ArchiveFileReviewsBean;
import com.jdimension.jlawyer.persistence.CalendarSetup;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import org.junit.Assert;
import org.junit.Test;

/**
 * Pure logic around document links of calendar entries: detection of link-only saves (which
 * must not notify anybody), the CalDAV description block and the DTO defaults.
 */
public class CalendarDocumentLinksTest {

    private static ArchiveFileReviewsBean event(String caseId, int type) {
        ArchiveFileReviewsBean ev = new ArchiveFileReviewsBean();
        ev.setId("ev1");
        ev.setArchiveFileKey(new ArchiveFileBean(caseId));
        ev.setEventType(type);
        ev.setSummary("Frist");
        ev.setDescription("Beschreibung");
        ev.setLocation(null);
        ev.setAssignee("user");
        ev.setBeginDate(new Date(1_700_000_000_000L));
        ev.setEndDate(new Date(1_700_003_600_000L));
        CalendarSetup cs = new CalendarSetup();
        cs.setId("cal1");
        ev.setCalendarSetup(cs);
        ev.setReminderMinutes(-1);
        return ev;
    }

    private static ArchiveFileReviewsBean copy(ArchiveFileReviewsBean src) {
        ArchiveFileReviewsBean ev = event(src.getArchiveFileKey().getId(), src.getEventType());
        ev.setBeginDate(new Date(src.getBeginDate().getTime()));
        ev.setEndDate(new Date(src.getEndDate().getTime()));
        return ev;
    }

    @Test
    public void unchangedContentIsDetected() {
        ArchiveFileReviewsBean stored = event("case1", ArchiveFileReviewsBean.EVENTTYPE_EVENT);
        ArchiveFileReviewsBean edited = copy(stored);
        // null and empty texts count as the same
        edited.setLocation("");
        Assert.assertTrue(CalendarService.sameEventContent(stored, edited, "case1"));
    }

    @Test
    public void changedFieldsAreDetected() {
        ArchiveFileReviewsBean stored = event("case1", ArchiveFileReviewsBean.EVENTTYPE_EVENT);

        ArchiveFileReviewsBean edited = copy(stored);
        edited.setSummary("anders");
        Assert.assertFalse(CalendarService.sameEventContent(stored, edited, "case1"));

        edited = copy(stored);
        edited.setBeginDate(new Date(stored.getBeginDate().getTime() + 60_000));
        Assert.assertFalse(CalendarService.sameEventContent(stored, edited, "case1"));

        edited = copy(stored);
        edited.setDone(true);
        Assert.assertFalse(CalendarService.sameEventContent(stored, edited, "case1"));

        edited = copy(stored);
        edited.setAssignee("other");
        Assert.assertFalse(CalendarService.sameEventContent(stored, edited, "case1"));

        edited = copy(stored);
        edited.setReminderMinutes(15);
        Assert.assertFalse(CalendarService.sameEventContent(stored, edited, "case1"));

        // moving the entry to another case is a content change
        Assert.assertFalse(CalendarService.sameEventContent(stored, copy(stored), "case2"));
    }

    @Test
    public void endDateOnlyMattersForAppointments() {
        ArchiveFileReviewsBean stored = event("case1", ArchiveFileReviewsBean.EVENTTYPE_RESPITE);
        ArchiveFileReviewsBean edited = copy(stored);
        edited.setEndDate(new Date(stored.getEndDate().getTime() + 3_600_000));
        Assert.assertTrue(CalendarService.sameEventContent(stored, edited, "case1"));

        stored = event("case1", ArchiveFileReviewsBean.EVENTTYPE_EVENT);
        edited = copy(stored);
        edited.setEndDate(new Date(stored.getEndDate().getTime() + 3_600_000));
        Assert.assertFalse(CalendarService.sameEventContent(stored, edited, "case1"));
    }

    @Test
    public void documentsBlockIsEmptyWithoutDocuments() {
        Assert.assertEquals("", CalendarSyncService.documentsBlock(null));
        Assert.assertEquals("", CalendarSyncService.documentsBlock(new ArrayList<>()));
    }

    @Test
    public void documentsBlockListsNames() {
        String nl = System.lineSeparator();
        String block = CalendarSyncService.documentsBlock(Arrays.asList("Klage.pdf", "Anlage K1.pdf"));
        Assert.assertEquals(nl + nl + "Dokumente:" + nl + "- Klage.pdf" + nl + "- Anlage K1.pdf", block);
    }

    @Test
    public void calendarEntryDtoDocumentsDefaultToEmpty() {
        CalendarEntryDTO dto = new CalendarEntryDTO();
        Assert.assertTrue(dto.getDocumentIds().isEmpty());
        Assert.assertTrue(dto.getDocumentNames().isEmpty());
        Assert.assertFalse(dto.hasDocuments());
        dto.setDocuments(null);
        Assert.assertFalse(dto.hasDocuments());
        dto.setDocuments(Collections.singletonList(new CalendarDocumentLinkDTO("ev1", "case1", "doc1", "a.pdf", null, null, 0, null, "user", new Date())));
        Assert.assertTrue(dto.hasDocuments());
        Assert.assertEquals(Collections.singletonList("doc1"), dto.getDocumentIds());
        Assert.assertEquals(Collections.singletonList("a.pdf"), dto.getDocumentNames());
        dto.setDocuments(Collections.emptyList());
        Assert.assertFalse(dto.hasDocuments());
    }

    @Test
    public void calendarEntryDtoWithoutLinksIsNotLargerOnTheWire() throws Exception {
        // an entry without links must serialise exactly like one whose link fields were never touched
        CalendarEntryDTO untouched = new CalendarEntryDTO();
        untouched.setId("e1");
        CalendarEntryDTO cleared = new CalendarEntryDTO();
        cleared.setId("e1");
        cleared.setDocuments(Collections.emptyList());
        Assert.assertEquals(serializedSize(untouched), serializedSize(cleared));
        CalendarEntryDTO linked = new CalendarEntryDTO();
        linked.setId("e1");
        linked.addDocument("doc1", "a.pdf");
        Assert.assertTrue(serializedSize(linked) > serializedSize(untouched));
    }

    private static int serializedSize(java.io.Serializable o) throws Exception {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        try (java.io.ObjectOutputStream oos = new java.io.ObjectOutputStream(bos)) {
            oos.writeObject(o);
        }
        return bos.size();
    }

    @Test
    public void linkDtoEqualityIsEventAndDocument() {
        CalendarDocumentLinkDTO a = new CalendarDocumentLinkDTO("ev1", "case1", "doc1", "a.pdf", null, null, 0, null, "u1", new Date());
        CalendarDocumentLinkDTO b = new CalendarDocumentLinkDTO("ev1", "case1", "doc1", "renamed.pdf", "f", "Ordner", 10, new Date(), "u2", null);
        CalendarDocumentLinkDTO c = new CalendarDocumentLinkDTO("ev2", "case1", "doc1", "a.pdf", null, null, 0, null, "u1", new Date());
        Assert.assertEquals(a, b);
        Assert.assertEquals(a.hashCode(), b.hashCode());
        Assert.assertNotEquals(a, c);
    }
}
