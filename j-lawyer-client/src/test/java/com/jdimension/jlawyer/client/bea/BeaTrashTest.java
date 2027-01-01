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
package com.jdimension.jlawyer.client.bea;

import com.jdimension.jlawyer.services.BeaServiceRemote;
import com.jdimension.jlawyer.services.bea.rest.BeaFolder;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.tree.DefaultMutableTreeNode;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Emptying the beA trash and deleting messages in it is permanent (#3396).
 */
public class BeaTrashTest {

    private final List<String> trash = new ArrayList<>();
    private final List<String> undeletable = new ArrayList<>();
    private final List<Integer> callSizes = new ArrayList<>();
    private final List<String> progress = new ArrayList<>();

    @Test
    public void emptyingDeletesMoreThanOneListingReturns() throws Exception {
        fill(2500);
        assertEquals(Collections.emptyMap(), BeaTrash.empty(service(), "SAFE", 9, this::progress));
        assertEquals(Collections.emptyList(), trash);
        assertEquals("2500/2500", progress.get(progress.size() - 1));
    }

    @Test
    public void emptyingEndsWhenMessagesCannotBeDeleted() throws Exception {
        fill(25);
        undeletable.addAll(Arrays.asList("3", "17"));
        assertEquals(undeletable, new ArrayList<>(BeaTrash.empty(service(), "SAFE", 9, this::progress).keySet()));
        assertEquals(undeletable, trash);
    }

    @Test
    public void emptyTrashNeedsNoDeletion() throws Exception {
        assertEquals(Collections.emptyMap(), BeaTrash.empty(service(), "SAFE", 9, this::progress));
        assertEquals(Collections.emptyList(), callSizes);
    }

    @Test
    public void onlyTheGivenMessagesAreDeletedInChunks() throws Exception {
        fill(40);
        List<String> selected = new ArrayList<>(trash.subList(0, 25));
        assertEquals(Collections.emptyMap(), BeaTrash.delete(service(), "SAFE", selected, this::progress));
        assertEquals(15, trash.size());
        assertEquals(Arrays.asList(10, 10, 5), callSizes);
        assertEquals(Arrays.asList("10/25", "20/25", "25/25"), progress);
    }

    @Test
    public void subFoldersBelongToTheTrash() {
        DefaultMutableTreeNode postbox = new DefaultMutableTreeNode("Postfach");
        DefaultMutableTreeNode inbox = node(postbox, BeaFolder.TYPE_INBOX);
        DefaultMutableTreeNode trashNode = node(postbox, BeaFolder.TYPE_TRASH);
        assertTrue(BeaTrash.isInTrash(trashNode));
        assertTrue(BeaTrash.isInTrash(node(node(trashNode, BeaFolder.TYPE_CUSTOM), BeaFolder.TYPE_CUSTOM)));
        assertFalse(BeaTrash.isInTrash(inbox));
        assertFalse(BeaTrash.isInTrash(node(inbox, BeaFolder.TYPE_CUSTOM)));
        assertFalse(BeaTrash.isInTrash(postbox));
    }

    private void fill(int count) {
        for (int i = 0; i < count; i++) {
            trash.add("" + i);
        }
    }

    private void progress(int done, int total) {
        progress.add(done + "/" + total);
    }

    private static DefaultMutableTreeNode node(DefaultMutableTreeNode parent, String type) {
        BeaFolder f = new BeaFolder();
        f.setType(type);
        DefaultMutableTreeNode n = new DefaultMutableTreeNode(f);
        parent.add(n);
        return n;
    }

    /** Lists at most 1000 IDs like beA; only knows the permanent deletion, anything else fails. */
    @SuppressWarnings("unchecked")
    private BeaServiceRemote service() {
        return (BeaServiceRemote) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{BeaServiceRemote.class}, (p, m, a) -> {
            switch (m.getName()) {
                case "getMessageIds":
                    assertEquals(9L, a[1]);
                    return new ArrayList<>(trash.subList(0, Math.min(1000, trash.size())));
                case "deleteMessagesPermanently":
                    List<String> ids = (List<String>) a[1];
                    callSizes.add(ids.size());
                    Map<String, String> failed = new LinkedHashMap<>();
                    for (String id : ids) {
                        if (undeletable.contains(id)) {
                            failed.put(id, "Fehler");
                        } else {
                            trash.remove(id);
                        }
                    }
                    return failed;
                default:
                    throw new UnsupportedOperationException(m.getName());
            }
        });
    }
}
