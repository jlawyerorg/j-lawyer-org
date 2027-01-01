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
import com.jdimension.jlawyer.persistence.CaseFolder;
import com.jdimension.jlawyer.services.ArchiveFileServiceLocal;
import com.jdimension.jlawyer.services.DocumentMetadata;
import com.jdimension.jlawyer.services.ResourceNotFoundException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import javax.naming.Context;
import javax.naming.spi.InitialContextFactory;
import javax.ws.rs.core.Response;
import org.jlawyer.io.rest.v8.pojo.RestfulDocumentDuplicateV8;
import org.jlawyer.io.rest.v8.pojo.RestfulDocumentTransferV8;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

/** Duplicating, copying and moving documents: cases c1 (d1, d2) and c2 (taken.pdf, folder f2). */
public class CasesEndpointV8TransferTest {

    private static Map<String, ArchiveFileDocumentsBean> docs;
    private static Map<String, ArchiveFileBean> cases;
    /** The changing service calls, in order. */
    private static List<String> changes;
    private static DocumentMetadata addedMetadata;
    private String previousFactory;
    private final CasesEndpointV8 endpoint = new CasesEndpointV8();

    @Before
    public void setUp() {
        previousFactory = System.getProperty(Context.INITIAL_CONTEXT_FACTORY);
        System.setProperty(Context.INITIAL_CONTEXT_FACTORY, Services.class.getName());
        cases = new HashMap<>();
        docs = new HashMap<>();
        changes = new ArrayList<>();
        addedMetadata = null;
        addCase("c1", "f1");
        addCase("c2", "f2");
        addDocument("d1", "c1", "Brief.odt").setTitle("Mein Brief");
        docs.get("d1").setFolder(cases.get("c1").getRootFolder().getChildren().get(0));
        docs.get("d1").setParentId("d2");
        addDocument("d2", "c1", "Anlage.pdf");
        addDocument("t1", "c2", "taken.pdf");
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
    public void duplicateKeepsFolderAndMetadataButNotTheParent() {
        Response r = duplicate("d1", " Kopie.odt ");
        Assert.assertEquals(200, r.getStatus());
        Assert.assertEquals("Kopie.odt", ((Map<?, ?>) r.getEntity()).get("name"));
        Assert.assertEquals(Arrays.asList("add c1 Kopie.odt", "folder [new] f1"), changes);
        Assert.assertEquals("Mein Brief", addedMetadata.getTitle());
        Assert.assertNull(addedMetadata.getParentId());
    }

    @Test
    public void duplicateRejectsBadRequests() {
        Assert.assertEquals(400, duplicate("d1", " ").getStatus());
        Assert.assertEquals(400, endpoint.duplicateDocument("d1", null).getStatus());
        Assert.assertEquals(404, duplicate("gone", "x.odt").getStatus());
        Assert.assertEquals(409, duplicate("d1", "anlage.PDF").getStatus());
        docs.get("d1").setDeleted(true);
        Assert.assertEquals(404, duplicate("d1", "x.odt").getStatus());
        Assert.assertTrue(changes.isEmpty());
    }

    @Test
    public void copiesAndMovesIntoTheFolderWithNewNames() {
        RestfulDocumentTransferV8 body = transfer(false, "d1", "d2");
        body.setTargetFolderId("f2");
        body.setNewFileNames(Collections.singletonMap("d1", "Neu.odt"));
        Response r = endpoint.transferDocuments(body);
        Assert.assertEquals(200, r.getStatus());
        Assert.assertEquals(2, ((List<?>) r.getEntity()).size());
        body.setMove(true);
        body.setTargetFolderId("");
        Assert.assertEquals(200, endpoint.transferDocuments(body).getStatus());
        Assert.assertEquals(Arrays.asList("copy [d1, d2] c2 f2 Neu.odt Anlage.pdf", "move [d1, d2] c2 null Neu.odt Anlage.pdf"), changes);
    }

    @Test
    public void transferReportsTakenNamesAndChangesNothing() {
        RestfulDocumentTransferV8 body = transfer(true, "d1", "d2");
        Map<String, String> names = new HashMap<>();
        names.put("d1", "TAKEN.pdf");
        body.setNewFileNames(names);
        assertConflict(body, "TAKEN.pdf");
        names.put("d1", "anlage.PDF");
        assertConflict(body, "Anlage.pdf");
        Assert.assertTrue(changes.isEmpty());
    }

    @Test
    public void transferRejectsInvalidTargets() {
        Assert.assertEquals(400, endpoint.transferDocuments(null).getStatus());
        Assert.assertEquals(400, endpoint.transferDocuments(transfer(false)).getStatus());
        RestfulDocumentTransferV8 body = transfer(true, "d1");
        body.setTargetFolderId("f1");
        Assert.assertEquals("folder of another case", 404, endpoint.transferDocuments(body).getStatus());
        body.setTargetFolderId(null);
        body.setTargetCaseId("gone");
        Assert.assertEquals(404, endpoint.transferDocuments(body).getStatus());
        body.setTargetCaseId("c1");
        Assert.assertEquals("already in the case", 400, endpoint.transferDocuments(body).getStatus());
        Assert.assertEquals(404, endpoint.transferDocuments(transfer(false, "d1", "gone")).getStatus());
        Assert.assertTrue(changes.isEmpty());
    }

    @Test
    public void documentsLockedByOthersCanBeCopiedButNotMoved() {
        docs.get("d1").setLockedBy("erika");
        docs.get("d1").setLockedDate(new java.util.Date());
        Assert.assertEquals(409, endpoint.transferDocuments(transfer(true, "d1")).getStatus());
        Assert.assertTrue(changes.isEmpty());
        Assert.assertEquals(200, endpoint.transferDocuments(transfer(false, "d1")).getStatus());
    }

    private void assertConflict(RestfulDocumentTransferV8 body, String name) {
        Response r = endpoint.transferDocuments(body);
        Assert.assertEquals(409, r.getStatus());
        Assert.assertEquals(Collections.singletonList(name), ((Map<?, ?>) r.getEntity()).get("names"));
    }

    private Response duplicate(String id, String fileName) {
        RestfulDocumentDuplicateV8 body = new RestfulDocumentDuplicateV8();
        body.setFileName(fileName);
        return endpoint.duplicateDocument(id, body);
    }

    private static RestfulDocumentTransferV8 transfer(boolean move, String... ids) {
        RestfulDocumentTransferV8 body = new RestfulDocumentTransferV8();
        body.setDocumentIds(Arrays.asList(ids));
        body.setTargetCaseId("c2");
        body.setMove(move);
        return body;
    }

    private static void addCase(String id, String folderId) {
        CaseFolder sub = new CaseFolder();
        sub.setId(folderId);
        CaseFolder root = new CaseFolder();
        root.setId("root-" + id);
        root.setChildren(new ArrayList<>(Collections.singletonList(sub)));
        ArchiveFileBean c = new ArchiveFileBean();
        c.setId(id);
        c.setRootFolder(root);
        cases.put(id, c);
    }

    private static ArchiveFileDocumentsBean addDocument(String id, String caseId, String name) {
        ArchiveFileDocumentsBean d = document(id, name);
        d.setArchiveFileKey(cases.get(caseId));
        docs.put(id, d);
        return d;
    }

    private static ArchiveFileDocumentsBean document(String id, String name) {
        ArchiveFileDocumentsBean d = new ArchiveFileDocumentsBean();
        d.setId(id);
        d.setName(name);
        return d;
    }

    /** Hands out an ArchiveFileService working on the maps above. */
    public static class Services implements InitialContextFactory {

        @Override
        public Context getInitialContext(Hashtable<?, ?> environment) {
            InvocationHandler service = (proxy, method, a) -> {
                switch (method.getName()) {
                    case "getArchiveFile":
                        return cases.get((String) a[0]);
                    case "getDocument":
                        if (!docs.containsKey((String) a[0])) {
                            throw new ResourceNotFoundException("missing");
                        }
                        return docs.get((String) a[0]);
                    case "getDocumentContent":
                        return new byte[]{1};
                    case "doesDocumentExist":
                        return docs.values().stream().anyMatch(d -> d.getArchiveFileKey().getId().equals(a[0]) && d.getName().equalsIgnoreCase((String) a[1]));
                    case "addDocument":
                        changes.add("add " + a[0] + " " + a[1]);
                        addedMetadata = (DocumentMetadata) a[5];
                        return document("new", (String) a[1]);
                    case "moveDocumentsToFolder":
                        changes.add("folder " + new ArrayList<>((Collection<?>) a[0]) + " " + a[1]);
                        return null;
                    case "copyDocumentsToCase":
                    case "moveDocumentsToCase":
                        if (method.getName().startsWith("move") && docs.get("d1").isLocked()) {
                            throw new Exception("gesperrt");
                        }
                        HashMap<String, ArchiveFileDocumentsBean> copies = new HashMap<>();
                        StringBuilder call = new StringBuilder(method.getName().substring(0, 4) + " " + a[0] + " " + a[1] + " " + a[2]);
                        for (Object id : (List<?>) a[0]) {
                            String name = (String) ((Map<?, ?>) a[3]).get(id);
                            call.append(" ").append(name);
                            copies.put((String) id, document("copy-" + id, name));
                        }
                        changes.add(call.toString());
                        return copies;
                    default:
                        throw new UnsupportedOperationException(method.getName());
                }
            };
            Object cases = Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{ArchiveFileServiceLocal.class}, service);
            return (Context) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Context.class},
                    (proxy, method, a) -> "lookup".equals(method.getName()) ? cases : null);
        }
    }
}
