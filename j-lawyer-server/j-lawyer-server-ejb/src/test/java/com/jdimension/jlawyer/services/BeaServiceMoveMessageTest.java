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
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import javax.ejb.SessionContext;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Moving beA messages against a local stand-in for beAstie: beA only moves
 * messages within a root folder, the trash is reached by deleting (#3363).
 */
public class BeaServiceMoveMessageTest {

    private static final String POSTBOX = "/api/v1/postboxes/SAFE";
    private static final String MESSAGE = POSTBOX + "/messages/4711";
    private static final String FOLDERS = "["
            + "{\"id\":\"1\",\"name\":\"Posteingang\",\"type\":\"INBOX\"},"
            + "{\"id\":\"2\",\"parentId\":\"1\",\"name\":\"in Akte importiert\",\"type\":\"CUSTOM\"},"
            + "{\"id\":\"9\",\"name\":\"Papierkorb\",\"type\":\"TRASH\"},"
            + "{\"id\":\"10\",\"parentId\":\"9\",\"name\":\"Unterordner\",\"type\":\"CUSTOM\"},"
            + "{\"id\":\"11\",\"parentId\":\"10\",\"name\":\"Tiefer\",\"type\":\"CUSTOM\"}]";

    private final Map<String, String> bodies = new HashMap<>();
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
        for (int id : new int[]{9, 10, 11}) {
            messagesInFolder(id, "[\"1\"]");
        }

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
    public void movingToTheTrashDeletesTheMessage() throws Exception {
        assertTrue(service.moveMessage("SAFE", "4711", 9));
        assertEquals(Collections.singletonList("DELETE " + MESSAGE + " "), changes());
    }

    @Test
    public void movingToAnotherFolderStillMoves() throws Exception {
        assertTrue(service.moveMessage("SAFE", "4711", 2));
        assertEquals(Collections.singletonList("PUT " + MESSAGE + "/move {\"targetFolderId\":2}"), changes());
    }

    @Test
    public void messageAlreadyInTheTrashIsNeverDeleted() throws Exception {
        for (int source : new int[]{9, 10, 11}) {
            requests.clear();
            messagesInFolder(source, "[\"1\",\"4711\"]");
            assertTrue(service.moveMessage("SAFE", "4711", 9));
            assertEquals("source folder " + source,
                    Collections.singletonList("PUT " + MESSAGE + "/move {\"targetFolderId\":9}"), changes());
            messagesInFolder(source, "[\"1\"]");
        }
    }

    @Test
    public void nothingIsDeletedWhenTheTrashCannotBeChecked() {
        failures.put("GET " + POSTBOX + "/folders/10/message-ids", 500);
        assertThrows(Exception.class, () -> service.moveMessage("SAFE", "4711", 9));
        assertEquals(Collections.emptyList(), changes());
    }

    @Test
    public void unavailableFolderListDoesNotPreventMoving() throws Exception {
        failures.put("GET " + POSTBOX + "/folders", 500);
        assertTrue(service.moveMessage("SAFE", "4711", 2));
        assertEquals(Collections.singletonList("PUT " + MESSAGE + "/move {\"targetFolderId\":2}"), changes());
    }

    @Test
    public void failedDeletionIsReported() {
        failures.put("DELETE " + MESSAGE, 500);
        Exception ex = assertThrows(Exception.class, () -> service.moveMessage("SAFE", "4711", 9));
        assertTrue(ex.getMessage(), ex.getMessage().contains("DELETE " + MESSAGE));
    }

    private void messagesInFolder(int folderId, String ids) {
        bodies.put("GET " + POSTBOX + "/folders/" + folderId + "/message-ids", ids);
    }

    /** All requests other than reads, as "METHOD path body". */
    private List<String> changes() {
        return requests.stream().filter(r -> !r.startsWith("GET ")).collect(Collectors.toList());
    }

    private void handle(HttpExchange exchange) throws java.io.IOException {
        String key = exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath();
        requests.add(key + " " + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        byte[] body = bodies.getOrDefault(key, "{}").getBytes(StandardCharsets.UTF_8);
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
