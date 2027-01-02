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
package org.jlawyer.test.server.ejb;

import com.jdimension.jlawyer.documents.PdfTools;
import com.jdimension.jlawyer.pdf.PdfStampConfig;
import com.jdimension.jlawyer.services.InvalidRequestException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Callable;
import javax.imageio.ImageIO;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.cos.COSString;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationText;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.Assert;
import org.junit.Test;

public class PdfToolsTest {

    @Test
    public void arrangeReordersAndDropsPages() throws Exception {
        byte[] pdf = pdf("Eins", "Zwei", "Drei");
        byte[] result = PdfTools.arrange(pdf, Arrays.asList(2, 0));
        Assert.assertEquals(Arrays.asList("Drei", "Eins"), texts(result));
        Assert.assertFalse("dropped page is gone", contains(result, "Zwei"));
        for (List<Integer> invalid : Arrays.asList(Collections.<Integer>emptyList(), Arrays.asList(0, 0), Arrays.asList(3), Arrays.asList(-1))) {
            assertInvalid(() -> PdfTools.arrange(pdf, invalid));
        }
    }

    @Test
    public void splitCreatesParts() throws Exception {
        byte[] pdf = pdf("Eins", "Zwei", "Drei");
        List<byte[]> parts = PdfTools.split(pdf, Arrays.asList(1, 1));
        Assert.assertEquals(2, parts.size());
        Assert.assertEquals(Arrays.asList("Zwei", "Drei"), texts(parts.get(1)));
        assertInvalid(() -> PdfTools.split(pdf, Arrays.asList(3)));
        assertInvalid(() -> PdfTools.split(pdf, Collections.emptyList()));
    }

    @Test
    public void mergeWithTableOfContentsAndPageNumbers() throws Exception {
        List<PdfTools.Source> sources = Arrays.asList(new PdfTools.Source("Klage \u2013 Entwurf.pdf", pdf("A", "B")), new PdfTools.Source("Anlage.pdf", pdf("C")));
        byte[] result = PdfTools.merge("1/27 M\u00fcller", Arrays.asList("wegen: Miete"), sources, true, true).getPdf();
        List<String> texts = texts(result);
        Assert.assertEquals(5, texts.size());
        Assert.assertTrue(texts.get(0), texts.get(0).contains("1/27 M\u00fcller") && texts.get(0).contains("wegen: Miete"));
        Assert.assertTrue(texts.get(1), texts.get(1).contains("Klage ? Entwurf.pdf") && texts.get(1).contains("PDF") && texts.get(1).contains("5"));
        Assert.assertTrue(texts.get(4), texts.get(4).contains("C") && texts.get(4).contains("5 / 5"));
        try (PDDocument doc = PDDocument.load(result)) {
            PDOutlineItem second = doc.getDocumentCatalog().getDocumentOutline().getFirstChild().getNextSibling();
            Assert.assertEquals("Anlage.pdf", second.getTitle());
            Assert.assertEquals(doc.getPage(4).getCOSObject(), second.findDestinationPage(doc).getCOSObject());
        }
        Assert.assertEquals(Arrays.asList("A", "B", "C"), texts(PdfTools.merge("x", Collections.emptyList(), sources, false, false).getPdf()));
    }

    @Test
    public void mergeLeavesOutUnreadableDocuments() throws Exception {
        PdfTools.Source locked = new PdfTools.Source("geheim.pdf", PdfTools.encrypt(pdf("X"), "geheim1"));
        PdfTools.Merged result = PdfTools.merge("x", Collections.emptyList(), Arrays.asList(locked, new PdfTools.Source("a.pdf", pdf("A"))), false, false);
        Assert.assertEquals(Collections.singleton("geheim.pdf"), result.getSkipped().keySet());
        Assert.assertEquals(Arrays.asList("A"), texts(result.getPdf()));
        assertInvalid(() -> PdfTools.merge("x", Collections.emptyList(), Arrays.asList(locked), true, true));
    }

    @Test
    public void stampUsesTheStoredFormat() throws Exception {
        Assert.assertTrue(texts(PdfTools.stamp(pdf("Text"), PdfStampConfig.parse("KOPIE|size=20|pos=TOPLEFT"))).get(0).contains("KOPIE"));
        assertInvalid(() -> PdfTools.stamp(pdf("Text"), new PdfStampConfig(" ")));
        assertInvalid(() -> PdfTools.stamp(pdf("Text"), new PdfStampConfig("\u4e2d")));
    }

    @Test
    public void redactRemovesTermsEverywhere() throws Exception {
        byte[] pdf;
        try (PDDocument doc = PDDocument.load(pdf("Herr Erika\nMustermann wohnt hier", "Nur Erika", ""))) {
            doc.getDocumentInformation().setTitle("Akte MUSTERMANN");
            PDDocumentOutline outline = new PDDocumentOutline();
            PDOutlineItem item = new PDOutlineItem();
            item.setTitle("Lesezeichen Mustermann");
            outline.addLast(item);
            doc.getDocumentCatalog().setDocumentOutline(outline);
            PDAnnotationText note = new PDAnnotationText();
            note.setContents("Notiz Mustermann");
            doc.getPage(0).getAnnotations().add(note);
            COSDictionary actual = new COSDictionary();
            actual.setString(COSName.getPDFName("ActualText"), "Ersatz Mustermann");
            try (PDPageContentStream out = new PDPageContentStream(doc, doc.getPage(1), PDPageContentStream.AppendMode.APPEND, true)) {
                out.appendRawCommands("/Span <</ActualText (Inline Mustermann)>> BDC EMC\n");
                out.beginMarkedContent(COSName.getPDFName("Span"), org.apache.pdfbox.pdmodel.documentinterchange.markedcontent.PDPropertyList.create(actual));
                out.endMarkedContent();
            }
            pdf = save(doc);
        }
        Assert.assertTrue(contains(pdf, "Inline Mustermann") && contains(pdf, "Notiz Mustermann"));

        PdfTools.Redaction result = PdfTools.redact(pdf, Arrays.asList("erika mustermann", "Schulze", "x", " "));
        Assert.assertEquals("across the line break", 1, result.getHits());
        Assert.assertEquals(Collections.singletonList("Schulze"), result.getNotFound());
        Assert.assertEquals(Collections.emptyList(), result.getRemaining());
        Assert.assertEquals(Collections.singletonList(3), result.getPagesWithoutText());
        Assert.assertFalse(contains(result.getPdf(), "mustermann"));
        List<String> texts = texts(result.getPdf());
        Assert.assertTrue(texts.get(0), texts.get(0).contains("wohnt hier") && texts.get(0).contains("Herr"));
        Assert.assertEquals("Nur Erika", texts.get(1));
    }

    @Test
    public void redactWithoutHitsOrTerms() throws Exception {
        PdfTools.Redaction result = PdfTools.redact(pdf("Text"), Collections.singletonList("Schulze"));
        Assert.assertEquals(0, result.getHits());
        Assert.assertNull(result.getPdf());
        assertInvalid(() -> PdfTools.redact(pdf("Text"), Collections.singletonList("a")));
    }

    @Test
    public void shrinkReducesImages() throws Exception {
        BufferedImage noise = new BufferedImage(400, 400, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(1);
        for (int i = 0; i < 160000; i++) {
            noise.setRGB(i % 400, i / 400, random.nextInt(0xffffff));
        }
        byte[] pdf;
        try (PDDocument doc = PDDocument.load(pdf("Text"))) {
            try (PDPageContentStream out = new PDPageContentStream(doc, doc.getPage(0), PDPageContentStream.AppendMode.APPEND, true)) {
                out.drawImage(LosslessFactory.createFromImage(doc, noise), 0, 0, 200, 200);
            }
            pdf = save(doc);
        }
        for (PdfTools.ColorMode mode : PdfTools.ColorMode.values()) {
            byte[] result = PdfTools.shrink(pdf, 0.5f, 0.5f, mode);
            Assert.assertTrue(mode + " " + result.length, result.length < pdf.length / 4);
            Assert.assertEquals(Arrays.asList("Text"), texts(result));
        }
        assertInvalid(() -> PdfTools.shrink(pdf, Float.NaN, 1f, PdfTools.ColorMode.COLOR));
    }

    @Test
    public void encryptRequiresThePassword() throws Exception {
        byte[] result = PdfTools.encrypt(pdf("Geheim"), "geheim1");
        try {
            PDDocument.load(result).close();
            Assert.fail("opened without password");
        } catch (InvalidPasswordException expected) {
            // expected
        }
        try (PDDocument doc = PDDocument.load(result, "geheim1")) {
            Assert.assertEquals(1, doc.getNumberOfPages());
        }
        assertInvalid(() -> PdfTools.getPageCount(result));
        assertInvalid(() -> PdfTools.encrypt(pdf("x"), "1234"));
        assertInvalid(() -> PdfTools.getPageCount("kein PDF".getBytes()));
    }

    @Test
    public void renderPagesReturnsTheRequestedRange() throws Exception {
        List<byte[]> images = PdfTools.renderPages(pdf("A", "B", "C"), 1, 10, 160);
        Assert.assertEquals(2, images.size());
        Assert.assertEquals(160, ImageIO.read(new ByteArrayInputStream(images.get(0))).getWidth(), 1);
    }

    private static void assertInvalid(Callable<?> call) throws Exception {
        try {
            call.call();
        } catch (InvalidRequestException expected) {
            return;
        }
        Assert.fail("InvalidRequestException expected");
    }

    private static byte[] pdf(String... pages) throws Exception {
        try (PDDocument doc = new PDDocument()) {
            for (String text : pages) {
                PDPage page = new PDPage();
                doc.addPage(page);
                try (PDPageContentStream out = new PDPageContentStream(doc, page)) {
                    float y = 700;
                    for (String line : text.split("\n")) {
                        if (!line.isEmpty()) {
                            out.beginText();
                            out.setFont(PDType1Font.HELVETICA, 12);
                            out.newLineAtOffset(50, y);
                            out.showText(line);
                            out.endText();
                        }
                        y -= 15;
                    }
                }
            }
            return save(doc);
        }
    }

    private static byte[] save(PDDocument doc) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        doc.save(out);
        return out.toByteArray();
    }

    private static List<String> texts(byte[] pdf) throws Exception {
        try (PDDocument doc = PDDocument.load(pdf)) {
            String[] result = new String[doc.getNumberOfPages()];
            for (int i = 0; i < result.length; i++) {
                PDFTextStripper stripper = new PDFTextStripper();
                stripper.setStartPage(i + 1);
                stripper.setEndPage(i + 1);
                result[i] = stripper.getText(doc).trim();
            }
            return Arrays.asList(result);
        }
    }

    /** Searches all objects of the file, including uncompressed streams, for a text. */
    private static boolean contains(byte[] pdf, String text) throws Exception {
        StringBuilder all = new StringBuilder();
        try (PDDocument doc = PDDocument.load(pdf)) {
            for (COSObject object : doc.getDocument().getObjects()) {
                collect(object.getObject(), all, 0);
            }
            collect(doc.getDocument().getTrailer(), all, 0);
        }
        return all.toString().toLowerCase().contains(text.toLowerCase());
    }

    private static void collect(COSBase base, StringBuilder all, int depth) throws Exception {
        if (base instanceof COSStream) {
            all.append(new String(IOUtils.toByteArray(((COSStream) base).createInputStream()), "ISO-8859-1")).append('\n');
        }
        if (base instanceof COSString) {
            all.append(((COSString) base).getString()).append('\n');
        } else if (base instanceof COSDictionary && depth < 5) {
            for (COSBase value : ((COSDictionary) base).getValues()) {
                collect(value, all, depth + 1);
            }
        } else if (base instanceof org.apache.pdfbox.cos.COSArray && depth < 5) {
            for (COSBase value : (org.apache.pdfbox.cos.COSArray) base) {
                collect(value, all, depth + 1);
            }
        }
    }
}
