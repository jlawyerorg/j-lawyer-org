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
package com.jdimension.jlawyer.client.assistant;

import com.jdimension.jlawyer.services.BeaServiceRemote;
import com.jdimension.jlawyer.services.bea.rest.BeaFolder;
import com.jdimension.jlawyer.services.bea.rest.BeaPostbox;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.json.simple.JsonObject;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * The assistant sorts beA messages into folders but must not put them into the trash (#3363).
 */
public class BeaToolSupportMoveTest {

    private final List<Object> movedTo = new ArrayList<>();

    @Test
    public void trashIsRejectedAsTarget() throws Exception {
        String result = move("9");
        assertTrue(result, result.contains("Papierkorb"));
        assertFalse(result, result.contains("\"success\": true"));
        assertEquals(Collections.emptyList(), movedTo);
    }

    @Test
    public void otherFoldersAreAccepted() throws Exception {
        String result = move("2");
        assertTrue(result, result.contains("\"success\": true"));
        assertEquals(Collections.singletonList(2L), movedTo);
    }

    @SuppressWarnings("unchecked")
    private String move(String folderId) throws Exception {
        BeaPostbox postbox = new BeaPostbox();
        postbox.setSafeId("SAFE");
        List<BeaFolder> folders = Arrays.asList(folder(2, "in Akte importiert", BeaFolder.TYPE_CUSTOM), folder(9, "Papierkorb", BeaFolder.TYPE_TRASH));
        BeaServiceRemote bea = (BeaServiceRemote) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{BeaServiceRemote.class}, (p, m, a) -> {
            switch (m.getName()) {
                case "getPostboxes":
                    return Collections.singletonList(postbox);
                case "getFolders":
                    return folders;
                case "moveMessage":
                    movedTo.add(a[2]);
                    return true;
                default:
                    throw new UnsupportedOperationException(m.getName());
            }
        });
        JsonObject args = new JsonObject();
        args.put("safeId", "SAFE");
        args.put("messageId", "4711");
        args.put("folderId", folderId);
        return new BeaToolSupport(null).executeMove(args, bea);
    }

    private static BeaFolder folder(long id, String name, String type) {
        BeaFolder f = new BeaFolder();
        f.setId(id);
        f.setName(name);
        f.setType(type);
        return f;
    }
}
