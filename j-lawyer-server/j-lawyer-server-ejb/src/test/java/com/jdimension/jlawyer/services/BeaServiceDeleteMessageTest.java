/*
 * Copyright (C) j-lawyer.org
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.jdimension.jlawyer.services;

import com.jdimension.jlawyer.persistence.ServerSettingsBean;
import com.jdimension.jlawyer.persistence.ServerSettingsBeanFacadeLocal;
import com.jdimension.jlawyer.server.services.settings.ServerSettingsKeys;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.StringReader;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import javax.ejb.SessionContext;
import javax.json.Json;
import javax.json.JsonObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Deleting beA messages against a local stand-in for beAstie: moving to the
 * trash and deleting permanently are different operations (#3396).
 */
public class BeaServiceDeleteMessageTest {

    private static final String POSTBOX = "/api/v1/postboxes/SAFE";
    private static final String FOLDERS = "["
            + "{\"id\":\"1\",\"name\":\"Posteingang\",\"type\":\"INBOX\"},"
            + "{\"id\":\"2\",\"parentId\":\"1\",\"name\":\"in Akte importiert\",\"type\":\"CUSTOM\"},"
            + "{\"id\":\"9\",\"name\":\"Papierkorb\",\"type\":\"TRASH\"},"
            + "{\"id\":\"10\",\"parentId\":\"9\",\"name\":\"Unterordner\",\"type\":\"CUSTOM\"},"
            + "{\"id\":\"11\",\"parentId\":\"10\",\"name\":\"Tiefer\",\"type\":\"CUSTOM\"}]";

    private final Map<String, String> bodies = new HashMap<>();
    private final Map<String, List<String>> folderContents = new HashMap<>();
    private final Map<String, Integer> failures = new HashMap<>();
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private HttpServer server;
    private BeaService service;

    @Before
    public void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", this::handle);
        server.start();

        bodies.put("GET " + POSTBOX + "/folders", FOLDERS);

        String url = "http://" + server.getAddress().getAddress().getHostAddress() + ":" + server.getAddress().getPort();
        ServerSettingsBean endpoint = new ServerSettingsBean();
        endpoint.setSettingValue(url);
        BeaSessionRegistry registry = new BeaSessionRegistry();
        registry.setToken("user", "token");
        Principal principal = () -> "user";

        service = new BeaService();
        inject("settingsFacade", proxy(ServerSettingsBeanFacadeLocal.class, "find",
                arg -> ServerSettingsKeys.SERVERCONF_BEAENDPOINT.equals(arg) ? endpoint : null));
        inject("context", proxy(SessionContext.class, "getCallerPrincipal", arg -> principal));
        inject("sessionRegistry", registry);
    }

    @After
    public void tearDown() {
        server.stop(0);
    }

    @Test
    public void deletingMovesToTheTrash() throws Exception {
        service.deleteMessage("SAFE", "4711");
        assertEquals(Collections.singletonList("DELETE " + POSTBOX + "/messages/4711"), deletions());
    }

    @Test
    public void messagesInTheTrashAreDeletedPermanently() throws Exception {
        trash(9, "4711", "4712");
        trash(11, "4713");
        assertEquals(Collections.emptyMap(), service.deleteMessagesPermanently("SAFE", Arrays.asList("4711", "4712", "4713")));
        assertEquals(Arrays.asList(permanent("4711"), permanent("4712"), permanent("4713")), deletions());
    }

    @Test
    public void messagesOutsideOfTheTrashAreNeverDeleted() throws Exception {
        trash(9, "4711");
        Map<String, String> failed = service.deleteMessagesPermanently("SAFE", Arrays.asList("4700", "4711"));
        assertEquals(Collections.singleton("4700"), failed.keySet());
        assertTrue(failed.get("4700"), failed.get("4700").contains("Papierkorb"));
        assertEquals(Collections.singletonList(permanent("4711")), deletions());
    }

    @Test
    public void nothingIsDeletedWhenTheTrashCannotBeChecked() {
        trash(9, "4711");
        failures.put("POST " + POSTBOX + "/folders/10/messages/search-ids", 500);
        assertThrows(Exception.class, () -> service.deleteMessagesPermanently("SAFE", Arrays.asList("4711", "4712")));
        assertEquals(Collections.emptyList(), deletions());
    }

    @Test
    public void nothingIsDeletedWithoutATrashFolder() {
        bodies.put("GET " + POSTBOX + "/folders", "[{\"id\":\"1\",\"name\":\"Posteingang\",\"type\":\"INBOX\"}]");
        assertThrows(Exception.class, () -> service.deleteMessagesPermanently("SAFE", Collections.singletonList("4711")));
        assertEquals(Collections.emptyList(), deletions());
    }

    @Test
    public void trashIsSearchedBeyondTheFirstPage() throws Exception {
        String[] ids = new String[1001];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = "" + (10000 + i);
        }
        trash(9, ids);
        assertEquals(Collections.emptyMap(), service.deleteMessagesPermanently("SAFE", Collections.singletonList("11000")));
        assertEquals(Collections.singletonList(permanent("11000")), deletions());
    }

    @Test
    public void failedDeletionDoesNotStopTheOthers() throws Exception {
        trash(9, "4711", "4712");
        failures.put(permanent("4711"), 500);
        bodies.put(permanent("4711"), "{\"message\":\"Failed: BeaFault: 0118 - Nicht erlaubt\"}");
        Map<String, String> failed = service.deleteMessagesPermanently("SAFE", Arrays.asList("4711", "4712"));
        assertEquals(Collections.singleton("4711"), failed.keySet());
        assertTrue(failed.get("4711"), failed.get("4711").contains("Nicht erlaubt"));
        assertEquals(Arrays.asList(permanent("4711"), permanent("4712")), deletions());
    }

    @Test
    public void outdatedBeastieIsReported() {
        trash(9, "4711", "4712");
        for (int status : new int[]{404, 405}) {
            requests.clear();
            failures.put(permanent("4711"), status);
            Exception ex = assertThrows(Exception.class, () -> service.deleteMessagesPermanently("SAFE", Arrays.asList("4711", "4712")));
            assertTrue(ex.getMessage(), ex.getMessage().contains("aktualisieren"));
            assertEquals(Collections.singletonList(permanent("4711")), deletions());
        }
    }

    private static String permanent(String id) {
        return "DELETE " + POSTBOX + "/messages/" + id + "/permanent";
    }

    private void trash(int folderId, String... ids) {
        folderContents.put(POSTBOX + "/folders/" + folderId + "/messages/search-ids", Arrays.asList(ids));
    }

    private List<String> deletions() {
        return requests.stream().filter(r -> r.startsWith("DELETE ")).collect(Collectors.toList());
    }

    private void handle(HttpExchange exchange) throws java.io.IOException {
        String path = exchange.getRequestURI().getPath();
        String key = exchange.getRequestMethod() + " " + path;
        requests.add(key);
        String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String response = bodies.getOrDefault(key, "{}");
        if (path.endsWith("/search-ids")) {
            JsonObject filter = Json.createReader(new StringReader(request)).readObject();
            response = folderContents.getOrDefault(path, Collections.emptyList()).stream()
                    .skip(filter.getInt("offset", 0)).limit(Math.min(1000, filter.getInt("limit", 1000)))
                    .map(id -> "\"" + id + "\"").collect(Collectors.joining(",", "[", "]"));
        }
        byte[] body = response.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(failures.getOrDefault(key, 200), body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    private void inject(String name, Object value) throws Exception {
        Field f = BeaService.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(service, value);
    }

    private static <T> T proxy(Class<T> type, String method, java.util.function.Function<Object, Object> answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, m, args) -> {
            if (m.getName().equals(method)) {
                return answer.apply(args == null ? null : args[0]);
            }
            throw new UnsupportedOperationException(m.getName());
        }));
    }
}
