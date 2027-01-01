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
import com.jdimension.jlawyer.services.SystemManagementLocal;
import java.io.File;
import java.io.FileNotFoundException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.naming.Context;
import javax.naming.spi.InitialContextFactory;
import javax.ws.rs.core.Response;
import org.jlawyer.data.tree.GenericNode;
import org.jlawyer.data.tree.TreeNodeUtils;
import org.jlawyer.io.rest.v8.pojo.RestfulTemplateFileV8;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

/** Template administration against an in-memory template store: /a.odt, /Briefe/b.odt, /Briefe/Mahnungen. */
public class TemplateFilesEndpointV8Test {

    private static final String DOCS = "documents";
    /** Folder path to file name to content. */
    private static Map<String, Map<String, byte[]>> store;
    /** Names of the changing service calls, in order. */
    private static List<String> changes;
    private static boolean masterMissing;
    private String previousFactory;
    private final TemplateFilesEndpointV8 endpoint = new TemplateFilesEndpointV8();

    @Before
    public void setUp() {
        previousFactory = System.getProperty(Context.INITIAL_CONTEXT_FACTORY);
        System.setProperty(Context.INITIAL_CONTEXT_FACTORY, Services.class.getName());
        store = new TreeMap<>();
        store.put("/", new TreeMap<>(Collections.singletonMap("a.odt", new byte[]{1})));
        store.put("/Briefe", new TreeMap<>(Collections.singletonMap("b.odt", new byte[]{2})));
        store.put("/Briefe/Mahnungen", new TreeMap<>());
        changes = new ArrayList<>();
        masterMissing = false;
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
    public void listsFoldersAndFiles() {
        Assert.assertEquals(Arrays.asList("/", "/Briefe", "/Briefe/Mahnungen"), endpoint.getFolders(DOCS).getEntity());
        Assert.assertEquals(Collections.singletonList("b.odt"), endpoint.getFiles(DOCS, "/Briefe").getEntity());
        Assert.assertEquals(Collections.singletonList("a.odt"), endpoint.getFiles(DOCS, null).getEntity());
        status(404, endpoint.getFiles(DOCS, "/Nichts"));
        status(400, endpoint.getFiles("other", "/"));
    }

    @Test
    public void pathsMustNotLeaveTheTemplateDirectory() {
        status(400, endpoint.getFiles(DOCS, "/../letterheads"));
        status(400, endpoint.deleteFolder(DOCS, "/Briefe/.."));
        status(404, endpoint.getContent(DOCS, "/", "../a.odt"));
        status(400, endpoint.addFile(DOCS, request("/", "../x.odt")));
        status(400, endpoint.addFolder(DOCS, request("/", "a/b")));
        status(400, endpoint.addFolder(DOCS, request("/", ".hidden")));
        Assert.assertTrue(changes.isEmpty());
    }

    @Test
    public void theTopLevelCanNotBeDeletedOrRenamed() {
        status(400, endpoint.deleteFolder(DOCS, "/"));
        status(400, endpoint.deleteFolder(DOCS, null));
        RestfulTemplateFileV8 rename = request("/", null);
        rename.setNewName("x");
        status(400, endpoint.renameFolder(DOCS, rename));
        Assert.assertTrue(changes.isEmpty());
    }

    @Test
    public void letterheadsHaveNoFolders() {
        status(400, endpoint.addFolder("letterheads", request("/", "x")));
        status(400, endpoint.deleteFolder("letterheads", "/Briefe"));
        Assert.assertTrue(changes.isEmpty());
    }

    @Test
    public void foldersAreCreatedRenamedAndDeleted() {
        status(200, endpoint.addFolder(DOCS, request("/Briefe", "Neu")));
        status(409, endpoint.addFolder(DOCS, request("/Briefe", "Mahnungen")));
        RestfulTemplateFileV8 rename = request("/Briefe/Neu", null);
        rename.setNewName("Mahnungen");
        status(409, endpoint.renameFolder(DOCS, rename));
        rename.setNewName("Alt");
        status(200, endpoint.renameFolder(DOCS, rename));
        status(200, endpoint.deleteFolder(DOCS, "/Briefe/Mahnungen"));
        Assert.assertEquals(Arrays.asList("addTemplateFolder /Briefe Neu", "renameTemplateFolder /Briefe Neu",
                "deleteTemplateFolder /Briefe Mahnungen"), changes);
    }

    @Test
    public void filesAreUploadedCopiedAndCreatedFromTheMaster() {
        RestfulTemplateFileV8 upload = request("/Briefe", "neu.docx");
        upload.setBase64content(Base64.getEncoder().encodeToString(new byte[]{7}));
        status(200, endpoint.addFile(DOCS, upload));
        Assert.assertArrayEquals(new byte[]{7}, store.get("/Briefe").get("neu.docx"));
        status(409, endpoint.addFile(DOCS, upload));

        RestfulTemplateFileV8 copy = request("/Briefe", "kopie.odt");
        copy.setCopyOf("a.odt");
        status(404, endpoint.addFile(DOCS, copy));
        copy.setCopyFromFolder("/");
        status(200, endpoint.addFile(DOCS, copy));
        Assert.assertArrayEquals(new byte[]{1}, store.get("/Briefe").get("kopie.odt"));

        status(200, endpoint.addFile(DOCS, request("/", "leer.ods")));
        status(400, endpoint.addFile(DOCS, request("/", "leer.docx")));
        status(400, endpoint.addFile("letterheads", request("/", "leer.ods")));
        masterMissing = true;
        status(404, endpoint.addFile(DOCS, request("/", "leer.odt")));
    }

    @Test
    public void renamingAndMovingNeverReplacesAnotherTemplate() {
        store.get("/Briefe").put("a.odt", new byte[]{9});
        RestfulTemplateFileV8 move = request("/", "a.odt");
        move.setNewFolder("/Briefe");
        status(409, endpoint.renameFile(DOCS, move));
        RestfulTemplateFileV8 rename = request("/Briefe", "b.odt");
        rename.setNewName("a.odt");
        status(409, endpoint.renameFile(DOCS, rename));
        Assert.assertTrue(changes.isEmpty());

        move.setNewName("c.odt");
        status(200, endpoint.renameFile(DOCS, move));
        Assert.assertTrue(store.get("/").isEmpty());
        Assert.assertArrayEquals(new byte[]{1}, store.get("/Briefe").get("c.odt"));
    }

    @Test
    public void contentIsReadAndReplacedOnlyForExistingTemplates() {
        RestfulTemplateFileV8 update = request("/", "a.odt");
        status(400, endpoint.updateContent(DOCS, update));
        update.setBase64content("BQ==");
        status(200, endpoint.updateContent(DOCS, update));
        Assert.assertEquals("BQ==", ((Map<?, ?>) endpoint.getContent(DOCS, "/", "a.odt").getEntity()).get("base64content"));
        update.setName("x.odt");
        status(404, endpoint.updateContent(DOCS, update));
    }

    @Test
    public void previewFallsBackToText() {
        Map<?, ?> preview = (Map<?, ?>) endpoint.getPreview(DOCS, "/", "a.odt").getEntity();
        Assert.assertEquals("text", preview.get("kind"));
        Assert.assertEquals("Inhalt", preview.get("text"));
    }

    private static void status(int expected, Response response) {
        Assert.assertEquals(String.valueOf(response.getEntity()), expected, response.getStatus());
    }

    private static RestfulTemplateFileV8 request(String folder, String name) {
        RestfulTemplateFileV8 r = new RestfulTemplateFileV8();
        r.setFolder(folder);
        r.setName(name);
        return r;
    }

    /** Directory the real service derives from a node. */
    private static String dir(Object node) {
        String path = TreeNodeUtils.buildNodePath((GenericNode) node).replace(File.separatorChar, '/');
        return path.isEmpty() ? "/" : path;
    }

    private static Object call(String method, Object[] a) throws Exception {
        if (method.startsWith("add") || method.startsWith("rename") || method.startsWith("delete") || method.startsWith("set")) {
            changes.add(method + " " + ("addFromMasterTemplate".equals(method) ? dir(a[3]) + " " + a[1] : dir(a[1]) + " " + a[2]));
        }
        switch (method) {
            case "getAllTemplatesTree":
                GenericNode root = new GenericNode("x", null, "/");
                GenericNode letters = new GenericNode("y", root, "Briefe");
                root.getChildren().add(letters);
                for (String path : store.keySet()) {
                    if (path.startsWith("/Briefe/")) {
                        letters.getChildren().add(new GenericNode(path, letters, path.substring("/Briefe/".length())));
                    }
                }
                return root;
            case "getTemplatesByPath":
                return new ArrayList<>(store.get((String) a[1]).keySet());
            case "getTemplateData":
                return store.get(dir(a[1])).get((String) a[2]);
            case "setTemplateData":
            case "addTemplate":
                store.get(dir(a[1])).put((String) a[2], (byte[]) a[3]);
                return true;
            case "addFromMasterTemplate":
                if (masterMissing) {
                    throw new FileNotFoundException((String) a[2]);
                }
                return true;
            case "deleteTemplate":
                return store.get(dir(a[1])).remove((String) a[2]) != null;
            case "addTemplateFolder":
                store.put(dir(a[1]) + "/" + a[2], new TreeMap<>());
                return true;
            case "getTemplatePreview":
                return new DocumentPreview("Inhalt");
            default:
                return true;
        }
    }

    public static class Services implements InitialContextFactory {

        @Override
        public Context getInitialContext(Hashtable<?, ?> environment) {
            SystemManagementLocal system = proxy(SystemManagementLocal.class, (p, m, a) -> call(m.getName(), a));
            return proxy(Context.class, (p, m, a) -> system);
        }
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
