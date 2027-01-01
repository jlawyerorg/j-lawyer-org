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

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import javax.mail.Session;
import javax.mail.internet.MimeMessage;
import org.junit.Assert;
import org.junit.Test;

/**
 * Messages from local EML files do not belong to a folder on a mail server.
 */
public class MessageContainerTest {

    private static MessageContainer localMessage(boolean read) throws Exception {
        MimeMessage msg = new MimeMessage(Session.getInstance(new Properties()),
                new ByteArrayInputStream("Subject: Test\r\n\r\nText\r\n".getBytes(StandardCharsets.US_ASCII)));
        return new MessageContainer(msg, msg.getSubject(), read);
    }

    @Test
    public void localMessageIsNotServerBased() throws Exception {
        MessageContainer mc = localMessage(true);
        Assert.assertFalse(mc.isServerBased());
        Assert.assertNull(mc.getMessageRef());
        Assert.assertNull(mc.getMailboxId());
        Assert.assertEquals("Test", mc.toString());
        Assert.assertEquals("Test", mc.getMessage().getSubject());
    }

    @Test
    public void localMessageCanBeMarkedAsRead() throws Exception {
        MessageContainer mc = localMessage(false);
        mc.setRead(true);
        Assert.assertTrue(mc.isRead());
    }
}
