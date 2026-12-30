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

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import javax.mail.Session;
import javax.mail.internet.MimeMessage;
import org.junit.Assert;
import org.junit.Test;

/**
 * IMAP attachments are addressed by their position, attachment names remain valid as IDs.
 */
public class EmailImapAttachmentIdTest {

    private static final String[] NAMES = {"logo@x", "scan.pdf", "scan.pdf", "1", "meeting.ics"};

    private static String part(String headers, String content) {
        return "--b\r\n" + headers + "\r\n\r\n" + content + "\r\n";
    }

    private static MimeMessage message() throws Exception {
        String eml = "Subject: Test\r\nMIME-Version: 1.0\r\nContent-Type: multipart/mixed; boundary=\"b\"\r\n\r\n"
                + "--b\r\nContent-Type: multipart/related; boundary=\"r\"\r\n\r\n"
                + "--r\r\nContent-Type: text/html\r\n\r\n<img src=\"cid:logo@x\">\r\n"
                + "--r\r\nContent-Type: image/png\r\nContent-ID: <logo@x>\r\nContent-Disposition: inline\r\n\r\nlogo\r\n"
                + "--r--\r\n"
                + part("Content-Type: application/pdf\r\nContent-Disposition: attachment; filename=\"scan.pdf\"", "first")
                + part("Content-Type: application/pdf\r\nContent-Disposition: attachment; filename=\"scan.pdf\"", "second")
                + part("Content-Type: application/pdf\r\nContent-Disposition: attachment; filename=\"1\"", "numeric")
                + part("Content-Type: text/calendar", "BEGIN:VCALENDAR")
                + "--b--\r\n";
        return new MimeMessage(Session.getInstance(new Properties()),
                new ByteArrayInputStream(eml.getBytes(StandardCharsets.US_ASCII)));
    }

    private static List<MailAttachmentDTO> attachments() throws Exception {
        List<MailAttachmentDTO> result = new ArrayList<>();
        EmailService.extractAttachments(message(), result);
        return result;
    }

    private static String contentOf(String attachmentId) throws Exception {
        return new String(EmailService.findImapAttachment(attachments(), attachmentId).getContent(), StandardCharsets.US_ASCII);
    }

    @Test
    public void idsArePositionsAndIdenticalForMetadataAndContent() throws Exception {
        List<MailAttachmentDTO> full = attachments();
        List<MailAttachmentDTO> metadata = new ArrayList<>();
        EmailService.extractAttachmentsMetadata(message(), metadata);

        Assert.assertEquals(NAMES.length, full.size());
        Assert.assertEquals(NAMES.length, metadata.size());
        for (int i = 0; i < NAMES.length; i++) {
            Assert.assertEquals(String.valueOf(i), full.get(i).getAttachmentId());
            Assert.assertEquals(String.valueOf(i), metadata.get(i).getAttachmentId());
            Assert.assertEquals(NAMES[i], full.get(i).getName());
            Assert.assertEquals(NAMES[i], metadata.get(i).getName());
        }
    }

    @Test
    public void metadataKeepsContentOfRegularAttachmentsLazy() throws Exception {
        List<MailAttachmentDTO> metadata = new ArrayList<>();
        EmailService.extractAttachmentsMetadata(message(), metadata);

        Assert.assertTrue(metadata.get(0).isInline());
        Assert.assertNotNull("inline image", metadata.get(0).getContent());
        Assert.assertNull("regular attachment", metadata.get(1).getContent());
        Assert.assertNotNull("calendar", metadata.get(4).getContent());
    }

    @Test
    public void attachmentsWithIdenticalNamesAreAddressable() throws Exception {
        Assert.assertEquals("first", contentOf("1"));
        Assert.assertEquals("second", contentOf("2"));
    }

    @Test
    public void namesRemainValidIds() throws Exception {
        Assert.assertEquals("first", contentOf("scan.pdf"));
        Assert.assertEquals("logo", contentOf("logo@x"));
        Assert.assertEquals("BEGIN:VCALENDAR", contentOf("meeting.ics"));
    }

    @Test
    public void positionTakesPrecedenceOverNumericName() throws Exception {
        Assert.assertEquals("first", contentOf("1"));
        Assert.assertEquals("numeric", contentOf("3"));
    }

    @Test
    public void unknownIdFails() throws Exception {
        try {
            contentOf("5");
        } catch (Exception ex) {
            Assert.assertEquals("Attachment not found: 5", ex.getMessage());
            return;
        }
        Assert.fail("expected an exception");
    }
}
