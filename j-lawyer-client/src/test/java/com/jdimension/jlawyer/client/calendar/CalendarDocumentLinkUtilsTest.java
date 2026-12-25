package com.jdimension.jlawyer.client.calendar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;
import org.junit.Test;

/**
 * Tooltip of the paperclip indicator: at most ten names, then the number of further documents.
 */
public class CalendarDocumentLinkUtilsTest {

    private static List<String> names(int n) {
        List<String> l = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            l.add("Dok" + i + ".pdf");
        }
        return l;
    }

    @Test
    public void noTooltipWithoutDocuments() {
        assertNull(CalendarDocumentLinkUtils.getTooltipForNames(null));
        assertNull(CalendarDocumentLinkUtils.getTooltipForNames(new ArrayList<>()));
        assertNull(CalendarDocumentLinkUtils.getTooltip(null));
    }

    @Test
    public void allNamesUpToTheLimit() {
        String t = CalendarDocumentLinkUtils.getTooltipForNames(names(10));
        assertTrue(t.contains("Dok1.pdf"));
        assertTrue(t.contains("Dok10.pdf"));
        assertFalse(t.contains("weitere"));
    }

    @Test
    public void oneMoreIsSingular() {
        String t = CalendarDocumentLinkUtils.getTooltipForNames(names(11));
        assertTrue(t.contains("Dok10.pdf"));
        assertFalse(t.contains("Dok11.pdf"));
        assertTrue(t.contains("… und 1 weiteres"));
    }

    @Test
    public void severalMoreArePlural() {
        String t = CalendarDocumentLinkUtils.getTooltipForNames(names(15));
        assertTrue(t.contains("… und 5 weitere"));
    }

    @Test
    public void namesAreEscaped() {
        String t = CalendarDocumentLinkUtils.getTooltipForNames(Arrays.asList("<b>A&B</b>.pdf"));
        assertTrue(t.contains("&lt;b&gt;A&amp;B&lt;/b&gt;.pdf"));
    }
}
