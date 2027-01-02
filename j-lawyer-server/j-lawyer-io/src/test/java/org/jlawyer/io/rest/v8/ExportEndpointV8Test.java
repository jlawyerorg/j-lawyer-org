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

import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ArchiveFileDocumentsBean;
import com.jdimension.jlawyer.pojo.DataBucket;
import com.jdimension.jlawyer.services.ArchiveFileServiceLocal;
import com.jdimension.jlawyer.services.CaseAccessDeniedException;
import com.jdimension.jlawyer.services.DocUtilityServiceLocal;
import com.jdimension.jlawyer.services.InvalidRequestException;
import com.jdimension.jlawyer.services.ResourceNotFoundException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Hashtable;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.naming.Context;
import javax.naming.spi.InitialContextFactory;
import javax.ws.rs.core.Response;
import javax.ws.rs.core.StreamingOutput;
import org.jlawyer.databucket.DataBucketUtils;
import org.jlawyer.io.rest.v8.pojo.RestfulExportCasesV8;
import org.jlawyer.io.rest.v8.pojo.RestfulExportDocumentsV8;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

public class ExportEndpointV8Test {

    private static File bucketFile;
    private static Object exported;
    private String previousFactory;
    private final ExportEndpointV8 endpoint = new ExportEndpointV8();

    @Before
    public void setUp() {
        previousFactory = System.getProperty(Context.INITIAL_CONTEXT_FACTORY);
        System.setProperty(Context.INITIAL_CONTEXT_FACTORY, Services.class.getName());
        exported = null;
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
    public void severalDocumentsAreZippedWithUniqueNames() throws Exception {
        Response r = documents(false, "Brief.odt", "brief.ODT", "a/b.txt", "Brief.odt");
        Assert.assertEquals("{Brief.odt=Brief.odt, a_b.txt=a/b.txt, brief (2).ODT=brief.ODT}", unzip(r).toString());
        Assert.assertEquals("attachment; filename*=UTF-8''1_27%20Dokumente.zip", r.getHeaderString("Content-Disposition"));
    }

    @Test
    public void documentsThatCanNotBeConvertedKeepTheirFormat() throws Exception {
        Response r = documents(true, "Brief.odt", "Brief.pdf", "kaputt.odt", "Ton.mp3");
        Assert.assertEquals("{Brief (2).pdf=Brief.pdf, Brief.pdf=PDF von Brief.odt, Ton.mp3=Ton.mp3, kaputt.odt=kaputt.odt}", unzip(r).toString());
        Assert.assertEquals("2", r.getHeaderString("X-Not-Converted"));
    }

    @Test
    public void aSingleDocumentIsNotZipped() throws Exception {
        Response r = documents(true, "Kündigung.odt");
        Assert.assertEquals("PDF von Kündigung.odt", new String(read(r), StandardCharsets.UTF_8));
        Assert.assertEquals("attachment; filename*=UTF-8''K%C3%BCndigung.pdf", r.getHeaderString("Content-Disposition"));
    }

    @Test
    public void invalidRequestsAreRejected() {
        Assert.assertEquals(400, documents(false).getStatus());
        Assert.assertEquals(404, documents(false, "Brief.odt", "missing").getStatus());
        Assert.assertEquals(404, documents(false, "Brief.odt", "deleted").getStatus());
        Assert.assertEquals(400, endpoint.exportCases(new RestfulExportCasesV8()).getStatus());
        Assert.assertEquals(404, cases("c1", "missing").getStatus());
        Assert.assertEquals(403, cases("c1", "secret").getStatus());
        Assert.assertNull("nothing exported before all cases are checked", exported);
    }

    @Test
    public void casesAreStreamedAndTheFileIsRemoved() throws Exception {
        Response r = cases("c1", "c1");
        Assert.assertEquals("c1", exported);
        Assert.assertEquals("attachment; filename*=UTF-8''1_27%20M%C3%BCller.zip", r.getHeaderString("Content-Disposition"));
        Assert.assertEquals("export", new String(read(r), StandardCharsets.UTF_8));
        Assert.assertFalse(bucketFile.exists());

        r = cases("c1", "c2");
        Assert.assertEquals(Arrays.asList("c1", "c2"), exported);
        try {
            ((StreamingOutput) r.getEntity()).write(new OutputStream() {
                @Override
                public void write(int b) throws IOException {
                    throw new IOException("cancelled");
                }
            });
            Assert.fail();
        } catch (IOException expected) {
            Assert.assertFalse("removed after a cancelled download", bucketFile.exists());
        }
    }

    private Response documents(boolean pdf, String... ids) {
        RestfulExportDocumentsV8 body = new RestfulExportDocumentsV8();
        body.setDocumentIds(Arrays.asList(ids));
        body.setPdf(pdf);
        return endpoint.exportDocuments(body);
    }

    private Response cases(String... ids) {
        RestfulExportCasesV8 body = new RestfulExportCasesV8();
        body.setCaseIds(Arrays.asList(ids));
        return endpoint.exportCases(body);
    }

    private static byte[] read(Response r) throws Exception {
        Assert.assertEquals(200, r.getStatus());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ((StreamingOutput) r.getEntity()).write(out);
        Assert.assertEquals("" + out.size(), r.getHeaderString("Content-Length"));
        return out.toByteArray();
    }

    private static Map<String, String> unzip(Response r) throws Exception {
        Map<String, String> result = new TreeMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(read(r)))) {
            for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                result.put(e.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return result;
    }

    public static class Services implements InitialContextFactory {

        @Override
        public Context getInitialContext(Hashtable<?, ?> environment) {
            InvocationHandler service = (proxy, method, a) -> {
                switch (method.getName()) {
                    case "getDocument":
                        if ("missing".equals(a[0])) {
                            throw new ResourceNotFoundException("missing");
                        }
                        ArchiveFileDocumentsBean doc = new ArchiveFileDocumentsBean();
                        doc.setId((String) a[0]);
                        doc.setName((String) a[0]);
                        doc.setDeleted("deleted".equals(a[0]));
                        doc.setArchiveFileKey(archiveFile("c1"));
                        return doc;
                    case "getDocumentContent":
                        return ((String) a[0]).getBytes(StandardCharsets.UTF_8);
                    case "getAsPdf":
                        if (!((String) a[0]).endsWith(".odt")) {
                            throw new InvalidRequestException("no");
                        } else if ("kaputt.odt".equals(a[0])) {
                            throw new Exception("timeout");
                        }
                        return ("PDF von " + a[0]).getBytes(StandardCharsets.UTF_8);
                    case "getArchiveFile":
                        if ("secret".equals(a[0])) {
                            throw new CaseAccessDeniedException("no access");
                        }
                        return "missing".equals(a[0]) ? null : archiveFile((String) a[0]);
                    case "loadHtmlCaseExport":
                        exported = a[0];
                        DataBucket bucket = DataBucketUtils.newBucket("x.zip", "user");
                        bucketFile = new File(DataBucketUtils.getLocalFile(bucket));
                        Files.write(bucketFile.toPath(), "export".getBytes(StandardCharsets.UTF_8));
                        return bucket;
                    default:
                        throw new UnsupportedOperationException(method.getName());
                }
            };
            Object all = Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[]{ArchiveFileServiceLocal.class, DocUtilityServiceLocal.class}, service);
            return (Context) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Context.class},
                    (proxy, method, a) -> "lookup".equals(method.getName()) ? all : null);
        }

        private static ArchiveFileBean archiveFile(String id) {
            ArchiveFileBean result = new ArchiveFileBean();
            result.setId(id);
            result.setFileNumberMain("1/27");
            result.setName("Müller");
            return result;
        }
    }
}
