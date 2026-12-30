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

import com.jdimension.jlawyer.client.utils.AttachmentListCellRenderer;
import com.jdimension.jlawyer.services.MailAttachmentDTO;
import javax.swing.JLabel;
import javax.swing.JList;
import org.junit.Assert;
import org.junit.Test;

public class AttachmentListEntryTest {

    @Test
    public void serverEntryKeepsItsOwnMessage() {
        MailAttachmentDTO dto = new MailAttachmentDTO();
        dto.setAttachmentId("1");
        dto.setName("scan.pdf");

        AttachmentListEntry entry = new AttachmentListEntry(dto, 0, "mailbox", "message");

        Assert.assertEquals("scan.pdf", entry.toString());
        Assert.assertEquals("1", entry.getAttachmentId());
        Assert.assertEquals("mailbox", entry.getMailboxId());
        Assert.assertEquals("message", entry.getMessageRef());
        Assert.assertSame(dto, entry.getServerAttachment());
    }

    @Test
    public void localEntryHasPositionOnly() {
        AttachmentListEntry entry = new AttachmentListEntry("scan.pdf", 1);

        Assert.assertEquals("scan.pdf", entry.toString());
        Assert.assertEquals(1, entry.getIndex());
        Assert.assertNull(entry.getAttachmentId());
        Assert.assertNull(entry.getServerAttachment());
    }

    @Test
    public void entriesWithIdenticalNamesAreDifferent() {
        Assert.assertNotEquals(new AttachmentListEntry("scan.pdf", 0), new AttachmentListEntry("scan.pdf", 1));
    }

    @Test
    public void rendererShowsNameAndFileTypeIcon() {
        JLabel label = (JLabel) new AttachmentListCellRenderer().getListCellRendererComponent(
                new JList<>(), new AttachmentListEntry("scan.pdf", 0), 0, false, false);

        Assert.assertEquals("scan.pdf", label.getText());
        Assert.assertNotNull(label.getIcon());
    }
}
