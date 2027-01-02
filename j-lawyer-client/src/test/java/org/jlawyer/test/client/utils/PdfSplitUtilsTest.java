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
package org.jlawyer.test.client.utils;

import com.jdimension.jlawyer.pdf.PdfSplitUtils;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSDocument;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObjectKey;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.cos.COSString;
import org.apache.pdfbox.multipdf.Splitter;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.interactive.action.PDAction;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionGoTo;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDTextField;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination;
import org.apache.pdfbox.pdmodel.interactive.pagenavigation.PDThread;
import org.apache.pdfbox.pdmodel.interactive.pagenavigation.PDThreadBead;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Splitting a PDF must not carry the rest of the source document into each part via links (issue #3507).
 */
public class PdfSplitUtilsTest {

    private static PDDocument createLinkedDocument(int pageCount) throws IOException {
        PDDocument doc = new PDDocument();
        for (int i = 0; i < pageCount; i++) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(PDType1Font.HELVETICA, 10);
                cs.newLineAtOffset(50, 750);
                for (int line = 0; line < 60; line++) {
                    cs.showText("Seite " + (i + 1) + " Zeile " + line + " Lorem ipsum dolor sit amet, consetetur sadipscing elitr");
                    cs.newLineAtOffset(0, -12);
                }
                cs.endText();
            }
        }
        // table of contents style link on the first page, pointing to the last page
        PDPageFitDestination dest = new PDPageFitDestination();
        dest.setPage(doc.getPage(pageCount - 1));
        PDActionGoTo goTo = new PDActionGoTo();
        goTo.setDestination(dest);
        PDAnnotationLink link = new PDAnnotationLink();
        link.setRectangle(new PDRectangle(50, 700, 100, 20));
        link.setAction(goTo);
        doc.getPage(0).setAnnotations(Collections.singletonList(link));
        return doc;
    }

    private static PDDocument saveAndReload(PDDocument doc) throws IOException {
        ByteArrayOutputStream bout = new ByteArrayOutputStream();
        doc.save(bout);
        return PDDocument.load(bout.toByteArray());
    }

    @Test
    public void testPartContainsOnlyItsOwnPages() throws Exception {
        try (PDDocument source = createLinkedDocument(5)) {
            try (PDDocument part = PdfSplitUtils.extractPages(source, 0, 2); PDDocument reloaded = saveAndReload(part)) {
                assertEquals(2, reloaded.getNumberOfPages());
                // the link on page 1 must not drag page 5 (and with it the whole page tree of the source) into the part
                assertEquals(2, reloaded.getDocument().getObjectsByType(COSName.PAGE).size());
            }
        }
    }

    @Test
    public void testPartsCoverAllPages() throws Exception {
        try (PDDocument source = createLinkedDocument(5)) {
            try (PDDocument part1 = PdfSplitUtils.extractPages(source, 0, 2); PDDocument reloaded1 = saveAndReload(part1);
                    PDDocument part2 = PdfSplitUtils.extractPages(source, 2, 5); PDDocument reloaded2 = saveAndReload(part2)) {
                assertEquals(2, reloaded1.getNumberOfPages());
                assertEquals(3, reloaded2.getNumberOfPages());
            }
        }
    }

    private static PDActionGoTo goTo(PDPage target) {
        PDPageFitDestination dest = new PDPageFitDestination();
        dest.setPage(target);
        PDActionGoTo goTo = new PDActionGoTo();
        goTo.setDestination(dest);
        return goTo;
    }

    @Test
    public void testFormFieldWithWidgetsOnOtherPages() throws Exception {
        try (PDDocument source = createLinkedDocument(5)) {
            // one text field shown on page 1 and on page 5 (e.g. the file number in the header of each page)
            PDAcroForm acroForm = new PDAcroForm(source);
            source.getDocumentCatalog().setAcroForm(acroForm);
            PDTextField field = new PDTextField(acroForm);
            field.setPartialName("aktenzeichen");
            List<PDAnnotationWidget> widgets = new ArrayList<>();
            for (int pageIndex : new int[]{0, 4}) {
                PDAnnotationWidget widget = new PDAnnotationWidget();
                widget.setRectangle(new PDRectangle(400, 800, 150, 20));
                widget.setPage(source.getPage(pageIndex));
                widget.setParent(field);
                List<PDAnnotation> annotations = new ArrayList<>(source.getPage(pageIndex).getAnnotations());
                annotations.add(widget);
                source.getPage(pageIndex).setAnnotations(annotations);
                widgets.add(widget);
            }
            field.setWidgets(widgets);
            acroForm.getFields().add(field);

            try (PDDocument part = PdfSplitUtils.extractPages(source, 0, 2); PDDocument reloaded = saveAndReload(part)) {
                assertEquals(2, reloaded.getNumberOfPages());
                assertEquals(2, reloaded.getDocument().getObjectsByType(COSName.PAGE).size());
                // the widget on page 1 stays, so the page still looks the same
                assertEquals(2, reloaded.getPage(0).getAnnotations().size());
            }
        }
    }

    /**
     * A field of a hierarchical form whose widget is on another page must not be written into the part with its
     * value: the widget on the kept page reaches it via the /Parent of its own field and the /Kids of that parent.
     */
    @Test
    public void testFormFieldValuesOfOtherPagesAreRemoved() throws Exception {
        try (PDDocument source = createLinkedDocument(5)) {
            PDAcroForm acroForm = new PDAcroForm(source);
            source.getDocumentCatalog().setAcroForm(acroForm);
            COSDictionary parent = new COSDictionary();
            parent.setString(COSName.T, "beteiligte");
            COSArray kids = new COSArray();
            kids.add(childField(source, parent, "mandant", "Wert Seite 1", 0, false));
            kids.add(childField(source, parent, "gegner", "Wert Seite 5", 4, false));
            // the widget of this field is the field itself
            kids.add(childField(source, parent, "dritter", "Wert Seite 4", 3, true));
            parent.setItem(COSName.KIDS, kids);
            COSArray fields = new COSArray();
            fields.add(parent);
            acroForm.getCOSObject().setItem(COSName.FIELDS, fields);

            try (PDDocument part = PdfSplitUtils.extractPages(source, 0, 2); PDDocument reloaded = saveAndReload(part)) {
                assertEquals(2, reloaded.getNumberOfPages());
                assertEquals(2, reloaded.getDocument().getObjectsByType(COSName.PAGE).size());
                // link and widget of page 1 stay
                assertEquals(2, reloaded.getPage(0).getAnnotations().size());
                assertTrue(containsString(reloaded, "Vorgabe Wert Seite 1"));
                for (String other : new String[]{"Wert Seite 4", "Wert Seite 5"}) {
                    assertFalse(other + " written", containsString(reloaded, other));
                }
            }
        }
    }

    @Test
    public void testCyclicFieldHierarchy() throws Exception {
        // a malformed form: the field of page 5 lists itself as one of its kids - its value must still not be written
        try (PDDocument source = createLinkedDocument(5)) {
            PDAcroForm acroForm = new PDAcroForm(source);
            source.getDocumentCatalog().setAcroForm(acroForm);
            COSDictionary parent = new COSDictionary();
            parent.setString(COSName.T, "beteiligte");
            COSArray kids = new COSArray();
            kids.add(childField(source, parent, "mandant", "Wert Seite 1", 0, false));
            COSDictionary other = childField(source, parent, "gegner", "Wert Seite 5", 4, false);
            ((COSArray) other.getDictionaryObject(COSName.KIDS)).add(other);
            kids.add(other);
            parent.setItem(COSName.KIDS, kids);
            COSArray fields = new COSArray();
            fields.add(parent);
            acroForm.getCOSObject().setItem(COSName.FIELDS, fields);

            try (PDDocument part = PdfSplitUtils.extractPages(source, 0, 2); PDDocument reloaded = saveAndReload(part)) {
                assertEquals(2, reloaded.getDocument().getObjectsByType(COSName.PAGE).size());
                assertTrue(containsString(reloaded, "Vorgabe Wert Seite 1"));
                assertFalse(containsString(reloaded, "Wert Seite 5"));
            }
        }
    }

    @Test
    public void testDeepFieldHierarchy() throws Exception {
        // 20000 nested fields with a widget on page 5 - the form must not overflow the stack
        try (PDDocument source = createLinkedDocument(5)) {
            PDAcroForm acroForm = new PDAcroForm(source);
            source.getDocumentCatalog().setAcroForm(acroForm);
            COSDictionary root = new COSDictionary();
            root.setString(COSName.T, "tief");
            COSDictionary node = root;
            for (int i = 0; i < 20000; i++) {
                COSDictionary kid = new COSDictionary();
                kid.setString(COSName.T, "f" + i);
                kid.setItem(COSName.PARENT, node);
                COSArray kids = new COSArray();
                kids.add(kid);
                node.setItem(COSName.KIDS, kids);
                node = kid;
            }
            COSArray deepest = new COSArray();
            deepest.add(childField(source, node, "ganz unten", "Wert Seite 5", 4, true));
            node.setItem(COSName.KIDS, deepest);
            COSArray fields = new COSArray();
            fields.add(root);
            acroForm.getCOSObject().setItem(COSName.FIELDS, fields);

            try (PDDocument part = PdfSplitUtils.extractPages(source, 0, 2); PDDocument reloaded = saveAndReload(part)) {
                assertEquals(2, reloaded.getNumberOfPages());
                assertFalse(containsString(reloaded, "Wert Seite 5"));
            }
        }
    }

    /**
     * @return a text field below the given parent, with value and default value, whose widget is on the given page
     */
    private static COSDictionary childField(PDDocument source, COSDictionary parent, String name, String value, int pageIndex, boolean merged) throws IOException {
        COSDictionary field = new COSDictionary();
        field.setItem(COSName.FT, COSName.getPDFName("Tx"));
        field.setString(COSName.T, name);
        field.setString(COSName.V, value);
        field.setString(COSName.DV, "Vorgabe " + value);
        field.setItem(COSName.PARENT, parent);
        COSDictionary widget = merged ? field : new COSDictionary();
        widget.setItem(COSName.TYPE, COSName.ANNOT);
        widget.setItem(COSName.SUBTYPE, COSName.getPDFName("Widget"));
        widget.setItem(COSName.RECT, new PDRectangle(400, 800, 150, 20).getCOSArray());
        PDPage page = source.getPage(pageIndex);
        widget.setItem(COSName.P, page);
        if (!merged) {
            widget.setItem(COSName.PARENT, field);
            COSArray widgets = new COSArray();
            widgets.add(widget);
            field.setItem(COSName.KIDS, widgets);
        }
        List<PDAnnotation> annotations = new ArrayList<>(page.getAnnotations());
        annotations.add(PDAnnotation.createAnnotation(widget));
        page.setAnnotations(annotations);
        return field;
    }

    /**
     * @return true if a stream or a string of any object of the (saved and reloaded) document contains the given text
     */
    private static boolean containsString(PDDocument doc, String text) throws IOException {
        if (containsText(doc, text)) {
            return true;
        }
        COSDocument cos = doc.getDocument();
        for (COSObjectKey key : new ArrayList<>(cos.getXrefTable().keySet())) {
            if (containsStringValue(cos.getObjectFromPool(key).getObject(), text)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsStringValue(COSBase base, String text) {
        if (base instanceof COSString) {
            return ((COSString) base).getString().contains(text);
        }
        if (base instanceof COSDictionary) {
            for (COSBase value : ((COSDictionary) base).getValues()) {
                if (containsStringValue(value, text)) {
                    return true;
                }
            }
        } else if (base instanceof COSArray) {
            for (COSBase value : (COSArray) base) {
                if (containsStringValue(value, text)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    public void testChainedActionToOtherPage() throws Exception {
        try (PDDocument source = createLinkedDocument(5)) {
            // link on page 1: go to page 2, then (next action) to page 5
            PDActionGoTo first = goTo(source.getPage(1));
            first.setNext(Arrays.<PDAction>asList(goTo(source.getPage(4))));
            PDAnnotationLink link = new PDAnnotationLink();
            link.setRectangle(new PDRectangle(50, 650, 100, 20));
            link.setAction(first);
            List<PDAnnotation> annotations = new ArrayList<>(source.getPage(0).getAnnotations());
            annotations.add(link);
            source.getPage(0).setAnnotations(annotations);

            try (PDDocument part = PdfSplitUtils.extractPages(source, 0, 2); PDDocument reloaded = saveAndReload(part)) {
                assertEquals(2, reloaded.getNumberOfPages());
                assertEquals(2, reloaded.getDocument().getObjectsByType(COSName.PAGE).size());
            }
        }
    }

    /**
     * @return true if any stream of the (saved and reloaded) document contains the given text, e.g. the content
     * stream of a page that must not be part of it
     */
    private static boolean containsText(PDDocument doc, String text) throws IOException {
        COSDocument cos = doc.getDocument();
        for (COSObjectKey key : new ArrayList<>(cos.getXrefTable().keySet())) {
            COSBase base = cos.getObjectFromPool(key).getObject();
            if (base instanceof COSStream) {
                try (InputStream in = ((COSStream) base).createInputStream()) {
                    if (new String(in.readAllBytes(), StandardCharsets.ISO_8859_1).contains(text)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static void assertOnlyFirstTwoPages(PDDocument reloaded) throws IOException {
        assertEquals(2, reloaded.getNumberOfPages());
        assertEquals(2, reloaded.getDocument().getObjectsByType(COSName.PAGE).size());
        assertTrue(containsText(reloaded, "Seite 1 Zeile 0"));
        assertTrue(containsText(reloaded, "Seite 2 Zeile 0"));
        for (int page = 3; page <= 5; page++) {
            assertFalse("content of page " + page + " written", containsText(reloaded, "Seite " + page + " Zeile 0"));
        }
    }

    @Test
    public void testChainedActionToKeptPageUsesTheCopy() throws Exception {
        try (PDDocument source = createLinkedDocument(5)) {
            // link on page 1: go to page 1, then (next action) to page 2, which is part of the first part
            PDActionGoTo first = goTo(source.getPage(0));
            first.setNext(Arrays.<PDAction>asList(goTo(source.getPage(1))));
            PDAnnotationLink link = new PDAnnotationLink();
            link.setRectangle(new PDRectangle(50, 650, 100, 20));
            link.setAction(first);
            List<PDAnnotation> annotations = new ArrayList<>(source.getPage(0).getAnnotations());
            annotations.add(link);
            source.getPage(0).setAnnotations(annotations);

            try (PDDocument part = PdfSplitUtils.extractPages(source, 0, 2); PDDocument reloaded = saveAndReload(part)) {
                assertOnlyFirstTwoPages(reloaded);
                // the next action still leads to page 2, now the one of the part
                PDAnnotationLink reloadedLink = (PDAnnotationLink) reloaded.getPage(0).getAnnotations().get(1);
                PDActionGoTo next = (PDActionGoTo) reloadedLink.getAction().getNext().get(0);
                PDPageDestination dest = (PDPageDestination) next.getDestination();
                assertSame(reloaded.getPage(1).getCOSObject(), dest.getPage().getCOSObject());
            }
        }
    }

    @Test
    public void testArticleThreadAcrossParts() throws Exception {
        try (PDDocument source = createLinkedDocument(5)) {
            // an article starting on page 1 and continued on page 5
            PDThread thread = new PDThread();
            PDThreadBead bead1 = new PDThreadBead();
            bead1.setRectangle(new PDRectangle(50, 50, 500, 700));
            bead1.setPage(source.getPage(0));
            bead1.setThread(thread);
            thread.setFirstBead(bead1);
            PDThreadBead bead5 = new PDThreadBead();
            bead5.setRectangle(new PDRectangle(50, 50, 500, 700));
            bead5.setPage(source.getPage(4));
            bead5.setThread(thread);
            bead1.appendBead(bead5);
            source.getPage(0).setThreadBeads(Collections.singletonList(bead1));
            source.getPage(4).setThreadBeads(Collections.singletonList(bead5));
            source.getDocumentCatalog().setThreads(Collections.singletonList(thread));

            try (PDDocument part = PdfSplitUtils.extractPages(source, 0, 2); PDDocument reloaded = saveAndReload(part)) {
                assertOnlyFirstTwoPages(reloaded);
                // the bead on page 1 now refers to page 1 of the part
                assertSame(reloaded.getPage(0).getCOSObject(), reloaded.getPage(0).getThreadBeads().get(0).getPage().getCOSObject());
            }
        }
    }

    @Test
    public void testPageActionsToOtherPages() throws Exception {
        try (PDDocument source = createLinkedDocument(5)) {
            // opening page 1 jumps to page 5, closing page 2 jumps to page 1
            source.getPage(0).getActions().setO(goTo(source.getPage(4)));
            source.getPage(1).getActions().setC(goTo(source.getPage(0)));

            try (PDDocument part = PdfSplitUtils.extractPages(source, 0, 2); PDDocument reloaded = saveAndReload(part)) {
                assertOnlyFirstTwoPages(reloaded);
                PDPageDestination dest = (PDPageDestination) ((PDActionGoTo) reloaded.getPage(1).getActions().getC()).getDestination();
                assertSame(reloaded.getPage(0).getCOSObject(), dest.getPage().getCOSObject());
            }
        }
    }

    @Test
    public void testSecondPartOfTheSameSource() throws Exception {
        try (PDDocument source = createLinkedDocument(5)) {
            source.getPage(0).getActions().setO(goTo(source.getPage(4)));
            source.getPage(4).getActions().setO(goTo(source.getPage(3)));

            try (PDDocument part = PdfSplitUtils.extractPages(source, 2, 5); PDDocument reloaded = saveAndReload(part)) {
                assertEquals(3, reloaded.getNumberOfPages());
                assertEquals(3, reloaded.getDocument().getObjectsByType(COSName.PAGE).size());
                assertFalse(containsText(reloaded, "Seite 1 Zeile 0"));
                assertFalse(containsText(reloaded, "Seite 2 Zeile 0"));
                PDPageDestination dest = (PDPageDestination) ((PDActionGoTo) reloaded.getPage(2).getActions().getO()).getDestination();
                assertSame(reloaded.getPage(1).getCOSObject(), dest.getPage().getCOSObject());
            }
        }
    }

    /**
     * A document with all kinds of references between its pages: link, form field with widgets on page 1 and 5,
     * chained action, article thread from page 1 to page 5 and page actions.
     */
    private static PDDocument createDocumentWithReferences() throws IOException {
        PDDocument source = createLinkedDocument(5);
        PDAcroForm acroForm = new PDAcroForm(source);
        source.getDocumentCatalog().setAcroForm(acroForm);
        PDTextField field = new PDTextField(acroForm);
        field.setPartialName("aktenzeichen");
        List<PDAnnotationWidget> widgets = new ArrayList<>();
        for (int pageIndex : new int[]{0, 4}) {
            PDAnnotationWidget widget = new PDAnnotationWidget();
            widget.setRectangle(new PDRectangle(400, 800, 150, 20));
            widget.setPage(source.getPage(pageIndex));
            widget.setParent(field);
            List<PDAnnotation> annotations = new ArrayList<>(source.getPage(pageIndex).getAnnotations());
            annotations.add(widget);
            source.getPage(pageIndex).setAnnotations(annotations);
            widgets.add(widget);
        }
        field.setWidgets(widgets);
        acroForm.getFields().add(field);

        PDActionGoTo first = goTo(source.getPage(1));
        first.setNext(Arrays.<PDAction>asList(goTo(source.getPage(4))));
        PDAnnotationLink link = new PDAnnotationLink();
        link.setRectangle(new PDRectangle(50, 650, 100, 20));
        link.setAction(first);
        List<PDAnnotation> annotations = new ArrayList<>(source.getPage(2).getAnnotations());
        annotations.add(link);
        source.getPage(2).setAnnotations(annotations);

        PDThread thread = new PDThread();
        PDThreadBead bead1 = new PDThreadBead();
        bead1.setRectangle(new PDRectangle(50, 50, 500, 700));
        bead1.setPage(source.getPage(0));
        bead1.setThread(thread);
        thread.setFirstBead(bead1);
        PDThreadBead bead5 = new PDThreadBead();
        bead5.setRectangle(new PDRectangle(50, 50, 500, 700));
        bead5.setPage(source.getPage(4));
        bead5.setThread(thread);
        bead1.appendBead(bead5);
        source.getPage(0).setThreadBeads(Collections.singletonList(bead1));
        source.getPage(4).setThreadBeads(Collections.singletonList(bead5));
        source.getDocumentCatalog().setThreads(Collections.singletonList(thread));

        source.getPage(0).getActions().setO(goTo(source.getPage(4)));
        source.getPage(3).getActions().setC(goTo(source.getPage(1)));
        return source;
    }

    @Test
    public void testAllRangesKeepExactlyTheirPages() throws Exception {
        for (int from = 0; from < 5; from++) {
            for (int to = from + 1; to <= 5; to++) {
                // the source is changed by extractPages, so a fresh one for each part
                try (PDDocument source = createDocumentWithReferences();
                        PDDocument part = PdfSplitUtils.extractPages(source, from, to); PDDocument reloaded = saveAndReload(part)) {
                    String range = "pages " + (from + 1) + " - " + to;
                    assertEquals(range, to - from, reloaded.getNumberOfPages());
                    assertEquals(range, to - from, reloaded.getDocument().getObjectsByType(COSName.PAGE).size());
                    for (int i = 0; i < to - from; i++) {
                        try (InputStream in = reloaded.getPage(i).getContents()) {
                            String content = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
                            assertTrue(range + ", page " + (i + 1), content.contains("Seite " + (from + i + 1) + " Zeile 0"));
                        }
                    }
                    for (int page = 1; page <= 5; page++) {
                        boolean inPart = page > from && page <= to;
                        assertEquals(range + ", content of page " + page, inPart, containsText(reloaded, "Seite " + page + " Zeile 0"));
                    }
                }
            }
        }
    }

    @Test
    public void testRepeatedSplitPagesCreateNoEmptyPart() {
        // user input "2,2" for a 5 page document - two parts, not an empty one in between
        List<int[]> ranges = PdfSplitUtils.toPartRanges(Arrays.asList(2, 2), 5);
        assertEquals(2, ranges.size());
        assertArrayEquals(new int[]{0, 2}, ranges.get(0));
        assertArrayEquals(new int[]{2, 5}, ranges.get(1));

        ranges = PdfSplitUtils.toPartRanges(Arrays.asList(4, 1, 4), 5);
        assertEquals(3, ranges.size());
        assertArrayEquals(new int[]{0, 1}, ranges.get(0));
        assertArrayEquals(new int[]{1, 4}, ranges.get(1));
        assertArrayEquals(new int[]{4, 5}, ranges.get(2));
    }

    @Test(expected = IllegalArgumentException.class)
    public void testInvalidRange() throws Exception {
        try (PDDocument source = createLinkedDocument(3)) {
            PdfSplitUtils.extractPages(source, 2, 2);
        }
    }


    private static String str(List<int[]> ranges) {
        StringBuilder sb = new StringBuilder();
        for (int[] range : ranges) {
            sb.append('[').append(range[0]).append(',').append(range[1]).append(')');
        }
        return sb.toString();
    }

    @Test
    public void testPageCountRanges() {
        assertEquals("without remainder", "[0,3)[3,6)", str(PdfSplitUtils.toPageCountRanges(3, 6)));
        assertEquals("with remainder", "[0,3)[3,6)[6,7)", str(PdfSplitUtils.toPageCountRanges(3, 7)));
        assertEquals("fewer pages than one part", "[0,3)", str(PdfSplitUtils.toPageCountRanges(5, 3)));
        assertEquals("[0,1)[1,2)[2,3)", str(PdfSplitUtils.toPageCountRanges(1, 3)));
        assertEquals("", str(PdfSplitUtils.toPageCountRanges(2, 0)));
    }

    @Test(expected = IllegalArgumentException.class)
    public void testPageCountRangesNeedOnePagePerPart() {
        PdfSplitUtils.toPageCountRanges(0, 5);
    }

    @Test
    public void testSeparatorRanges() {
        assertEquals("separator at the start", "[0,1)[1,4)", str(PdfSplitUtils.toSeparatorRanges(Arrays.asList(0), 4)));
        assertEquals("separator in the middle", "[0,2)[2,3)[3,5)", str(PdfSplitUtils.toSeparatorRanges(Arrays.asList(2), 5)));
        assertEquals("separator at the end", "[0,4)[4,5)", str(PdfSplitUtils.toSeparatorRanges(Arrays.asList(4), 5)));
        assertEquals("separators one after the other", "[0,1)[1,2)[2,3)[3,5)", str(PdfSplitUtils.toSeparatorRanges(Arrays.asList(1, 2), 5)));
        assertEquals("several separators", "[0,1)[1,3)[3,4)[4,6)[6,7)", str(PdfSplitUtils.toSeparatorRanges(Arrays.asList(0, 3, 6), 7)));
        assertEquals("no separator", "[0,5)", str(PdfSplitUtils.toSeparatorRanges(Collections.emptyList(), 5)));
        assertEquals("only a separator", "[0,1)", str(PdfSplitUtils.toSeparatorRanges(Arrays.asList(0), 1)));
        assertEquals("", str(PdfSplitUtils.toSeparatorRanges(Arrays.asList(0), 0)));
    }

    /**
     * The scan folder split with PDFBox's Splitter, at separator pages with a subclass whose splitAtPage was the one
     * below. The ranges must give exactly the parts it gave, for the page count and for any separator pages.
     */
    @Test
    public void testRangesAreThoseOfThePdfBoxSplitter() throws Exception {
        for (int pageCount = 1; pageCount <= 7; pageCount++) {
            try (PDDocument source = new PDDocument()) {
                for (int i = 0; i < pageCount; i++) {
                    source.addPage(new PDPage());
                }
                for (int pagesPerPart = 1; pagesPerPart <= 4; pagesPerPart++) {
                    Splitter splitter = new Splitter();
                    splitter.setSplitAtPage(pagesPerPart);
                    assertEquals("page count " + pageCount + ", " + pagesPerPart + " per part", partSizes(splitter.split(source)), sizes(PdfSplitUtils.toPageCountRanges(pagesPerPart, pageCount)));
                }
                // every subset of the page numbers -1 to pageCount, the scan folder passes zero- and one-based numbers
                for (int mask = 0; mask < (1 << (pageCount + 2)); mask++) {
                    List<Integer> separators = new ArrayList<>();
                    for (int bit = 0; bit < pageCount + 2; bit++) {
                        if ((mask & (1 << bit)) != 0) {
                            separators.add(bit - 1);
                        }
                    }
                    Splitter splitter = new Splitter() {
                        @Override
                        protected boolean splitAtPage(int pageNumber) {
                            return separators.contains(pageNumber) || separators.contains(pageNumber - 1);
                        }
                    };
                    assertEquals("page count " + pageCount + ", separators " + separators, partSizes(splitter.split(source)), sizes(PdfSplitUtils.toSeparatorRanges(separators, pageCount)));
                }
            }
        }
    }

    private static List<Integer> partSizes(List<PDDocument> parts) throws IOException {
        List<Integer> sizes = new ArrayList<>();
        for (PDDocument part : parts) {
            sizes.add(part.getNumberOfPages());
            part.close();
        }
        return sizes;
    }

    private static List<Integer> sizes(List<int[]> ranges) {
        List<Integer> sizes = new ArrayList<>();
        int next = 0;
        for (int[] range : ranges) {
            assertEquals("the ranges follow each other", next, range[0]);
            sizes.add(range[1] - range[0]);
            next = range[1];
        }
        return sizes;
    }

    private static COSDictionary widgetOn(PDPage page) throws IOException {
        for (PDAnnotation annotation : page.getAnnotations()) {
            if (annotation instanceof PDAnnotationWidget) {
                return annotation.getCOSObject();
            }
        }
        return null;
    }

    /**
     * A form field with a widget in each of two parts: cleaning the first part removes the other widget from the
     * /Kids of the field in the loaded source, so split() loads the source again for the second part.
     */
    @Test
    public void testSplitLoadsTheSourceForEveryPart() throws Exception {
        byte[] pdf;
        try (PDDocument source = createLinkedDocument(5)) {
            PDAcroForm acroForm = new PDAcroForm(source);
            source.getDocumentCatalog().setAcroForm(acroForm);
            PDTextField field = new PDTextField(acroForm);
            field.setPartialName("aktenzeichen");
            List<PDAnnotationWidget> widgets = new ArrayList<>();
            for (int pageIndex : new int[]{0, 4}) {
                PDAnnotationWidget widget = new PDAnnotationWidget();
                widget.setRectangle(new PDRectangle(400, 800, 150, 20));
                widget.setPage(source.getPage(pageIndex));
                widget.setParent(field);
                List<PDAnnotation> annotations = new ArrayList<>(source.getPage(pageIndex).getAnnotations());
                annotations.add(widget);
                source.getPage(pageIndex).setAnnotations(annotations);
                widgets.add(widget);
            }
            field.setWidgets(widgets);
            acroForm.getFields().add(field);
            ByteArrayOutputStream bout = new ByteArrayOutputStream();
            source.save(bout);
            pdf = bout.toByteArray();
        }

        List<byte[]> parts = PdfSplitUtils.split(pdf, Arrays.asList(new int[]{0, 2}, new int[]{2, 5}));
        assertEquals(2, parts.size());
        try (PDDocument part1 = PDDocument.load(parts.get(0)); PDDocument part2 = PDDocument.load(parts.get(1))) {
            assertEquals(2, part1.getNumberOfPages());
            assertEquals(3, part2.getNumberOfPages());
            assertEquals(3, part2.getDocument().getObjectsByType(COSName.PAGE).size());
            for (COSDictionary widget : new COSDictionary[]{widgetOn(part1.getPage(0)), widgetOn(part2.getPage(2))}) {
                assertNotNull(widget);
                COSDictionary parent = (COSDictionary) widget.getDictionaryObject(COSName.PARENT);
                assertNotNull("the widget keeps its form field", parent);
                assertEquals("aktenzeichen", parent.getString(COSName.T));
                COSArray kids = (COSArray) parent.getDictionaryObject(COSName.KIDS);
                assertEquals(1, kids.size());
                assertSame(widget, kids.getObject(0));
            }
        }

        // the reason: both parts taken from one loaded source, the field in the second part has lost its widget
        try (PDDocument source = PDDocument.load(pdf)) {
            try (PDDocument first = PdfSplitUtils.extractPages(source, 0, 2)) {
                first.save(new ByteArrayOutputStream());
            }
            try (PDDocument second = PdfSplitUtils.extractPages(source, 2, 5); PDDocument reloaded = saveAndReload(second)) {
                COSDictionary widget = widgetOn(reloaded.getPage(2));
                COSDictionary parent = (COSDictionary) widget.getDictionaryObject(COSName.PARENT);
                assertEquals("without loading again, the /Kids of the field were cleaned for the first part", 0, ((COSArray) parent.getDictionaryObject(COSName.KIDS)).size());
            }
        }
    }
}
