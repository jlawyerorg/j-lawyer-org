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
package org.jlawyer.io.rest.v8;

import com.jdimension.jlawyer.documents.DocumentPreview;
import com.jdimension.jlawyer.persistence.AppOptionGroupBean;
import com.jdimension.jlawyer.persistence.ArchiveFileAddressesBean;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ArchiveFileDocumentsBean;
import com.jdimension.jlawyer.persistence.CaseFolder;
import com.jdimension.jlawyer.services.ArchiveFileServiceLocal;
import com.jdimension.jlawyer.services.DocUtilityServiceLocal;
import com.jdimension.jlawyer.services.ResourceNotFoundException;
import com.jdimension.jlawyer.services.SystemManagementLocal;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import javax.naming.Context;
import javax.naming.spi.InitialContextFactory;
import javax.ws.rs.core.Response;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.text.PDFTextStripper;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfEncryptV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfMergeV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfRedactV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfReorderV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfShrinkV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfSplitV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfStampV8;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

/** Case c1 with a.pdf (d1, three pages, folder f1), b.pdf (d2) and c.odt (d3); d4 is in case c2. */
public class PdfEndpointV8Test {

    private static Map<String, ArchiveFileDocumentsBean> docs;
    /** The changing service calls, in order. */
    private static List<String> changes;
    private static byte[] stored;
    private static byte[] pdf;
    private String previousFactory;
    private final PdfEndpointV8 endpoint = new PdfEndpointV8();

    @Before
    public void setUp() throws Exception {
        previousFactory = System.getProperty(Context.INITIAL_CONTEXT_FACTORY);
        System.setProperty(Context.INITIAL_CONTEXT_FACTORY, Services.class.getName());
        docs = new HashMap<>();
        changes = new ArrayList<>();
        stored = null;
        pdf = pdf("Eins", "Zwei", "Drei");
        add("d1", "c1", "a.pdf");
        add("d2", "c1", "b.pdf");
        add("d3", "c1", "c.odt");
        add("d4", "c2", "d.pdf");
        CaseFolder folder = new CaseFolder();
        folder.setId("f1");
        docs.get("d1").setFolder(folder);
    }

    @After
    public void tearDown() {
        if (previousFactory == null) {
            System.clearProperty(Context.INITIAL_CONTEXT_FACTORY);
        } else {
            System.setProperty(Context.INITIAL_CONTEXT_FACTORY, previousFactory);
        }
    }

    @Test
    public void pagesAreCountedAndRendered() {
        Map<?, ?> result = ok(endpoint.getPages("d1", 2, 12, 100));
        Assert.assertEquals(3, result.get("pageCount"));
        Assert.assertEquals(1, ((List<?>) result.get("images")).size());
        Assert.assertEquals(3, ok(endpoint.getPages("d1", 0, 0, 100)).get("pageCount"));
        Assert.assertEquals("rendering of other formats", 1, ok(endpoint.getPages("d3", 0, 1, 100)).get("pageCount"));
        docs.get("d3").setName("ohne.odt");
        Assert.assertEquals(400, endpoint.getPages("d3", 0, 1, 100).getStatus());
        Assert.assertEquals(404, endpoint.getPages("gone", 0, 1, 100).getStatus());
        docs.get("d1").setDeleted(true);
        Assert.assertEquals(404, endpoint.getPages("d1", 0, 1, 100).getStatus());
    }

    @Test
    public void reorderReplacesOrAdds() throws Exception {
        RestfulPdfReorderV8 body = new RestfulPdfReorderV8();
        body.setPages(Arrays.asList(3, 1, 2));
        ok(endpoint.reorder("d1", body));
        Assert.assertEquals("DreiEinsZwei", text(stored));
        body.setFileName("neu");
        Assert.assertEquals("neu.pdf", ok(endpoint.reorder("d1", body)).get("name"));
        Assert.assertEquals(Arrays.asList("replace d1", "add c1 neu.pdf", "folder f1"), changes);
        for (List<Integer> invalid : Arrays.asList(null, Arrays.asList(1, 2), Arrays.asList(1, 1, 2), Arrays.asList(1, 2, null), Arrays.asList(0, 1, 2))) {
            body.setPages(invalid);
            Assert.assertEquals(400, endpoint.reorder("d1", body).getStatus());
        }
        Assert.assertEquals(3, changes.size());
    }

    @Test
    public void replacingALockedDocumentIsAConflict() {
        docs.get("d1").setLockedBy("erika");
        docs.get("d1").setLockedDate(new Date());
        RestfulPdfReorderV8 body = new RestfulPdfReorderV8();
        body.setPages(Arrays.asList(3, 1, 2));
        Assert.assertEquals(409, endpoint.reorder("d1", body).getStatus());
    }

    @Test
    public void splitChecksAllNamesFirst() {
        RestfulPdfSplitV8 body = new RestfulPdfSplitV8();
        body.setSplitAfter(Collections.singletonList(1));
        add("t", "c1", "A_teil2.pdf");
        Response r = endpoint.split("d1", body);
        Assert.assertEquals(409, r.getStatus());
        Assert.assertEquals(Collections.singletonList("a_Teil2.pdf"), ((Map<?, ?>) r.getEntity()).get("names"));
        Assert.assertTrue(changes.isEmpty());
        body.setFileName("x");
        Assert.assertEquals(200, endpoint.split("d1", body).getStatus());
        Assert.assertEquals(Arrays.asList("add c1 x_Teil1.pdf", "folder f1", "add c1 x_Teil2.pdf", "folder f1"), changes);
    }

    @Test
    public void mergeConvertsAndKeepsTheOrder() throws Exception {
        RestfulPdfMergeV8 body = new RestfulPdfMergeV8();
        body.setDocumentIds(Arrays.asList("d3", "d1"));
        body.setFileName("alles.pdf");
        ok(endpoint.merge(body, false));
        Assert.assertEquals("KonvertiertEinsZweiDrei", text(stored));
        Assert.assertEquals(Collections.singletonList("add c1 alles.pdf"), changes);
        add("d5", "c1", "kaputt.odt");
        body.setDocumentIds(Arrays.asList("d5", "d1"));
        Assert.assertEquals("[kaputt.odt]", ((Map<?, ?>) ok(endpoint.merge(body, true)).get("skipped")).keySet().toString());
        body.setDocumentIds(Collections.singletonList("d5"));
        Assert.assertEquals("nothing left", 400, endpoint.merge(body, true).getStatus());
        body.setDocumentIds(Arrays.asList("d3", "d1"));
        body.setFileName("B.pdf");
        Assert.assertEquals(409, endpoint.merge(body, false).getStatus());
        body.setFileName("x.pdf");
        body.setDocumentIds(Arrays.asList("d1", "d4"));
        Assert.assertEquals("two cases", 400, endpoint.merge(body, false).getStatus());
        body.setDocumentIds(Collections.emptyList());
        Assert.assertEquals(400, endpoint.merge(body, false).getStatus());
    }

    @Test
    public void stampsAreListedAndPrinted() throws Exception {
        RestfulPdfStampV8 stamp = (RestfulPdfStampV8) ((List<?>) endpoint.getStamps().getEntity()).get(0);
        Assert.assertEquals("KOPIE #0000FF MIDDLE 20 45", stamp.getText() + " " + stamp.getColor() + " " + stamp.getPosition() + " " + stamp.getFontSize() + " " + stamp.getRotation());
        Assert.assertEquals("name missing", 400, endpoint.stamp("d1", stamp, false).getStatus());
        stamp.setFileName("KOPIE_a.pdf");
        stamp.setRotation(0);
        ok(endpoint.stamp("d1", stamp, false));
        Assert.assertTrue(text(stored).contains("KOPIE"));
        stamp.setColor("rot");
        Assert.assertEquals(400, endpoint.stamp("d1", stamp, false).getStatus());
        stamp.setColor("#000000");
        stamp.setFontSize(500);
        Assert.assertEquals(400, endpoint.stamp("d1", stamp, false).getStatus());
    }

    @Test
    public void redactStoresOnlyIfSomethingWasFound() throws Exception {
        RestfulPdfRedactV8 body = new RestfulPdfRedactV8();
        body.setFileName("x.pdf");
        body.setTerms(Collections.singletonList("Vier"));
        Map<?, ?> result = ok(endpoint.redact("d1", body, false));
        Assert.assertEquals(0, result.get("hits"));
        Assert.assertNull(result.get("document"));
        Assert.assertTrue(changes.isEmpty());
        body.setTerms(Arrays.asList("zwei", "Vier"));
        result = ok(endpoint.redact("d1", body, false));
        Assert.assertNotNull(result.get("document"));
        Assert.assertEquals(Collections.singletonList("Vier"), result.get("notFound"));
        Assert.assertEquals("EinsDrei", text(stored));
        body.setTerms(null);
        Assert.assertEquals(400, endpoint.redact("d1", body, false).getStatus());
    }

    @Test
    public void previewsNeedNoNameAndStoreNothing() throws Exception {
        RestfulPdfMergeV8 merge = new RestfulPdfMergeV8();
        merge.setDocumentIds(Arrays.asList("d1", "d2"));
        RestfulPdfStampV8 stamp = new RestfulPdfStampV8();
        stamp.setText("KOPIE");
        RestfulPdfRedactV8 redact = new RestfulPdfRedactV8();
        redact.setTerms(Collections.singletonList("zwei"));
        for (Response r : Arrays.asList(endpoint.merge(merge, true), endpoint.stamp("d1", stamp, true), endpoint.redact("d1", redact, true), endpoint.shrink("d1", new RestfulPdfShrinkV8(), true))) {
            byte[] result = java.util.Base64.getDecoder().decode((String) ok(r).get("base64content"));
            Assert.assertTrue(text(result).contains("Drei"));
        }
        Assert.assertTrue(changes.isEmpty());
        redact.setTerms(Collections.singletonList("Vier"));
        Assert.assertNull(ok(endpoint.redact("d1", redact, true)).get("base64content"));
    }

    @Test
    public void redactionTermsComeFromTheCase() {
        Assert.assertEquals("[1/27, Mustermann, Erika]", endpoint.getRedactionTerms("d1").getEntity().toString());
    }

    @Test
    public void shrinkKeepsADocumentThatDoesNotGetSmaller() throws Exception {
        pdf = com.jdimension.jlawyer.documents.PdfTools.shrink(pdf, 0.5f, 1f, com.jdimension.jlawyer.documents.PdfTools.ColorMode.COLOR);
        Map<?, ?> result = ok(endpoint.shrink("d1", new RestfulPdfShrinkV8(), false));
        Assert.assertNull(result.get("id"));
        Assert.assertEquals(pdf.length, result.get("oldSize"));
        Assert.assertTrue(changes.isEmpty());
        RestfulPdfShrinkV8 body = new RestfulPdfShrinkV8();
        body.setColorMode("x");
        Assert.assertEquals(400, endpoint.shrink("d1", body, false).getStatus());
    }

    @Test
    public void encryptReturnsTheFileAndStoresNothing() {
        RestfulPdfEncryptV8 body = new RestfulPdfEncryptV8();
        body.setPassword("geheim1");
        Map<?, ?> result = ok(endpoint.encrypt("d3", body));
        Assert.assertEquals("verschluesselt.c.odt.pdf", result.get("fileName"));
        Assert.assertTrue(changes.isEmpty());
        body.setPassword("1234");
        Assert.assertEquals(400, endpoint.encrypt("d1", body).getStatus());
    }

    private static Map<?, ?> ok(Response r) {
        Assert.assertEquals(200, r.getStatus());
        return (Map<?, ?>) r.getEntity();
    }

    private static void add(String id, String caseId, String name) {
        ArchiveFileBean c = new ArchiveFileBean();
        c.setId(caseId);
        c.setFileNumberMain("1/27");
        c.setName("Muster");
        ArchiveFileDocumentsBean d = new ArchiveFileDocumentsBean();
        d.setId(id);
        d.setName(name);
        d.setArchiveFileKey(c);
        docs.put(id, d);
    }

    private static byte[] pdf(String... pages) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (String text : pages) {
                PDPage page = new PDPage();
                doc.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(doc, page)) {
                    content.beginText();
                    content.setFont(PDType1Font.HELVETICA, 12);
                    content.newLineAtOffset(50, 500);
                    content.showText(text);
                    content.endText();
                }
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private static String text(byte[] pdf) throws Exception {
        try (PDDocument doc = PDDocument.load(pdf)) {
            return new PDFTextStripper().getText(doc).replaceAll("\\s", "");
        }
    }

    public static class Services implements InitialContextFactory {

        @Override
        public Context getInitialContext(Hashtable<?, ?> environment) {
            InvocationHandler service = (proxy, method, a) -> {
                switch (method.getName()) {
                    case "getDocument":
                        if (!docs.containsKey((String) a[0])) {
                            throw new ResourceNotFoundException("missing");
                        }
                        return docs.get((String) a[0]);
                    case "getDocumentContent":
                        return pdf;
                    case "getDocumentPreview":
                        return "c.odt".equals(docs.get((String) a[0]).getName()) ? new DocumentPreview(pdf("Ansicht")) : null;
                    case "getAsPdf":
                        if ("d5".equals(a[0])) {
                            throw new Exception("timeout");
                        }
                        return "d3".equals(a[0]) ? pdf("Konvertiert") : pdf;
                    case "doesDocumentExist":
                        return docs.values().stream().anyMatch(d -> d.getArchiveFileKey().getId().equals(a[0]) && d.getName().equalsIgnoreCase((String) a[1]));
                    case "addDocument":
                        changes.add("add " + a[0] + " " + a[1]);
                        stored = (byte[]) a[2];
                        ArchiveFileDocumentsBean added = new ArchiveFileDocumentsBean();
                        added.setId("new");
                        added.setName((String) a[1]);
                        return added;
                    case "setDocumentContent":
                        if (docs.get((String) a[0]).isLocked()) {
                            throw new Exception("gesperrt");
                        }
                        changes.add("replace " + a[0]);
                        stored = (byte[]) a[1];
                        return true;
                    case "moveDocumentsToFolder":
                        changes.add("folder " + a[1]);
                        return null;
                    case "getInvolvementDetailsForCase":
                        return Collections.singletonList(new ArchiveFileAddressesBean() {
                            @Override
                            public String getAnonymizeTerms() {
                                return "Mustermann, Erika, , 1, Mustermann, ";
                            }
                        });
                    case "getOptionGroup":
                        AppOptionGroupBean option = new AppOptionGroupBean();
                        option.setValue("KOPIE|size=20|color=0000FF|pos=MIDDLE|rot=45");
                        return new AppOptionGroupBean[]{option};
                    default:
                        throw new UnsupportedOperationException(method.getName());
                }
            };
            Object all = Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[]{ArchiveFileServiceLocal.class, DocUtilityServiceLocal.class, SystemManagementLocal.class}, service);
            return (Context) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Context.class},
                    (proxy, method, a) -> "lookup".equals(method.getName()) ? all : null);
        }
    }
}
