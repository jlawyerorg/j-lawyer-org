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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreeNode;

/**
 * Permanent deletion of messages in the beA trash.
 */
final class BeaTrash {

    /** The server checks the trash once per call - small enough for progress updates and timeouts. */
    static final int CHUNK_SIZE = 10;

    private BeaTrash() {
    }

    /**
     * Checks whether a node of the folder tree is the trash or one of its sub
     * folders. Sub folders do not have the trash type themselves.
     */
    static boolean isInTrash(TreeNode node) {
        for (TreeNode n = node; n != null; n = n.getParent()) {
            Object o = n instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode) n).getUserObject() : null;
            if (o instanceof BeaFolder && BeaFolder.TYPE_TRASH.equals(((BeaFolder) o).getType())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Permanently deletes the given messages.
     *
     * @param progress receives the number of processed messages and the total
     * @return the messages that were not deleted, message ID to reason
     */
    static Map<String, String> delete(BeaServiceRemote service, String safeId, List<String> messageIds, BiConsumer<Integer, Integer> progress) throws Exception {
        Map<String, String> failed = new LinkedHashMap<>();
        for (int from = 0; from < messageIds.size(); from += CHUNK_SIZE) {
            int to = Math.min(from + CHUNK_SIZE, messageIds.size());
            failed.putAll(service.deleteMessagesPermanently(safeId, new ArrayList<>(messageIds.subList(from, to))));
            progress.accept(to, messageIds.size());
        }
        return failed;
    }

    /**
     * Permanently deletes all messages in the trash folder itself, regardless of
     * how many of them are displayed. Sub folders are not included.
     *
     * @param progress receives the number of processed messages and the number
     * of messages known so far
     * @return the messages that were not deleted, message ID to reason
     */
    static Map<String, String> empty(BeaServiceRemote service, String safeId, long trashFolderId, BiConsumer<Integer, Integer> progress) throws Exception {
        Map<String, String> failed = new LinkedHashMap<>();
        Set<String> processed = new HashSet<>();
        // beA returns a limited number of IDs per request, so repeat until nothing new shows up
        while (true) {
            List<String> ids = new ArrayList<>(service.getMessageIds(safeId, trashFolderId));
            ids.removeAll(processed);
            if (ids.isEmpty()) {
                return failed;
            }
            int before = processed.size();
            failed.putAll(delete(service, safeId, ids, (done, total) -> progress.accept(before + done, before + total)));
            processed.addAll(ids);
        }
    }
}
