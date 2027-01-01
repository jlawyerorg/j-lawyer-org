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
package com.jdimension.jlawyer.client.mail;

import com.jdimension.jlawyer.services.MailFolderDTO;
import javax.swing.SwingUtilities;
import org.junit.Assert;
import org.junit.Test;

/**
 * Display name and unread count of a mail folder in the folder tree.
 */
public class FolderContainerTest {

    private static FolderContainer folder(String displayName, int unread, int total) {
        MailFolderDTO dto = new MailFolderDTO();
        dto.setFolderId("id-1");
        dto.setDisplayName(displayName);
        dto.setUnreadCount(unread);
        dto.setTotalCount(total);
        return new FolderContainer(dto, "mailbox-1");
    }

    @Test
    public void showsNameAndMessageCount() {
        FolderContainer fc = folder("Projekte", 3, 12);
        Assert.assertEquals("Projekte (12)", fc.toString());
        Assert.assertEquals("Projekte", fc.getDisplayName());
        Assert.assertEquals(3, fc.getUnreadMessageCount());
        Assert.assertEquals("id-1", fc.getFolderId());
        Assert.assertEquals("mailbox-1", fc.getMailboxId());
    }

    @Test
    public void translatesWellKnownFolderNames() {
        Assert.assertEquals("Posteingang (1)", folder("INBOX", 0, 1).toString());
        Assert.assertEquals("Posteingang", folder("inbox", 0, 1).getDisplayName());
    }

    @Test
    public void omitsUnknownMessageCount() {
        Assert.assertEquals("Projekte", folder("Projekte", 0, -1).toString());
    }

    @Test
    public void resetHidesMessageCountButKeepsUnread() throws Exception {
        FolderContainer fc = folder("Projekte", 3, 12);
        fc.resetCaches();
        Assert.assertEquals("Projekte", fc.toString());
        Assert.assertEquals(3, fc.getUnreadMessageCount());

        // the tree renders on the event dispatch thread
        FolderContainer rendered = folder("Projekte", 3, 12);
        rendered.resetCaches();
        String[] label = new String[1];
        SwingUtilities.invokeAndWait(() -> label[0] = rendered.toString());
        Assert.assertEquals("Projekte", label[0]);
    }

    @Test
    public void unreadCountIsNeverNegative() {
        FolderContainer fc = folder("Projekte", 3, 12);
        fc.setCachedUnread(-2);
        Assert.assertEquals(0, fc.getUnreadMessageCount());
        fc.setCachedUnread(5);
        Assert.assertEquals(5, fc.getUnreadMessageCount());
    }
}
