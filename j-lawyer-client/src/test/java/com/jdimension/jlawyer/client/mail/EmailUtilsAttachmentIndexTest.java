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
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import javax.mail.Session;
import javax.mail.internet.MimeMessage;
import org.junit.Assert;
import org.junit.Test;
import org.simplejavamail.outlookmessageparser.model.OutlookFileAttachment;
import org.simplejavamail.outlookmessageparser.model.OutlookMessage;

/**
 * Attachments with identical names are distinguished by their position.
 */
public class EmailUtilsAttachmentIndexTest {

    private static String attachment(String boundary, String name, String content) {
        return "--" + boundary + "\r\nContent-Type: application/pdf\r\nContent-Disposition: attachment; filename=\"" + name + "\"\r\n\r\n" + content + "\r\n";
    }

    /** the second "scan.pdf" is nested in a multipart */
    private static String eml() {
        return "Subject: Test\r\nMIME-Version: 1.0\r\nContent-Type: multipart/mixed; boundary=\"b\"\r\n\r\n"
                + "--b\r\nContent-Type: text/plain\r\n\r\nText\r\n"
                + attachment("b", "scan.pdf", "first")
                + "--b\r\nContent-Type: multipart/mixed; boundary=\"n\"\r\n\r\n"
                + attachment("n", "scan.pdf", "second")
                + "--n--\r\n"
                + attachment("b", "other.pdf", "third")
                + "--b--\r\n";
    }

    private static MimeMessage message() throws Exception {
        return new MimeMessage(Session.getInstance(new Properties()),
                new ByteArrayInputStream(eml().getBytes(StandardCharsets.US_ASCII)));
    }

    private static String bytes(int index, MimeMessage msg) throws Exception {
        byte[] data = EmailUtils.getAttachmentBytes(index, new MessageContainer(msg, "Test", true));
        return data == null ? null : new String(data, StandardCharsets.US_ASCII);
    }

    @Test
    public void localAttachmentsAreReadByPosition() throws Exception {
        MimeMessage msg = message();
        Assert.assertEquals(Arrays.asList("scan.pdf", "scan.pdf", "other.pdf"), EmailUtils.getAttachmentNames(msg.getContent()));
        Assert.assertEquals("first", bytes(0, msg));
        Assert.assertEquals("second", bytes(1, msg));
        Assert.assertEquals("third", bytes(2, msg));
        Assert.assertNull(bytes(3, msg));
        Assert.assertNull(bytes(-1, msg));
    }

    private static String largeBase64Eml(byte[] content) {
        return "Subject: Test\r\nMIME-Version: 1.0\r\nContent-Type: multipart/mixed; boundary=\"b\"\r\n\r\n"
                + "--b\r\nContent-Type: application/octet-stream\r\nContent-Transfer-Encoding: base64\r\n"
                + "Content-Disposition: attachment; filename=\"large.odt\"\r\n\r\n"
                + Base64.getMimeEncoder().encodeToString(content) + "\r\n--b--\r\n";
    }

    @Test
    public void largeBase64AttachmentsAreReadCompletely() throws Exception {
        byte[] content = new byte[100_000];
        new Random(1).nextBytes(content);
        String eml = largeBase64Eml(content);

        MimeMessage msg = new MimeMessage(Session.getInstance(new Properties()),
                new ByteArrayInputStream(eml.getBytes(StandardCharsets.US_ASCII)));
        Assert.assertArrayEquals(content, EmailUtils.getAttachmentBytes(0, new MessageContainer(msg, "Test", true)));

        OutlookMessage outlookMsg = new OutlookMessage();
        outlookMsg.addAttachment(outlookAttachment("smime.p7m", eml));
        Assert.assertArrayEquals(content, EmailUtils.getOutlookAttachmentList(outlookMsg).get(0).getValue());
    }

    @Test
    public void onlyTheSelectedAttachmentIsRemoved() throws Exception {
        MimeMessage second = EmailUtils.removeAttachmentsFromMessage(message(), Collections.singletonList(1));
        Assert.assertEquals(Arrays.asList("scan.pdf", "other.pdf"), EmailUtils.getAttachmentNames(second.getContent()));
        Assert.assertEquals("first", bytes(0, second));

        MimeMessage first = EmailUtils.removeAttachmentsFromMessage(message(), Collections.singletonList(0));
        Assert.assertEquals(Arrays.asList("scan.pdf", "other.pdf"), EmailUtils.getAttachmentNames(first.getContent()));
        Assert.assertEquals("second", bytes(0, first));
    }

    private static void set(OutlookFileAttachment att, String setter, Class<?> type, Object value) throws Exception {
        // the setters of the parser library are package-private
        Method m = OutlookFileAttachment.class.getDeclaredMethod(setter, type);
        m.setAccessible(true);
        m.invoke(att, value);
    }

    private static OutlookFileAttachment outlookAttachment(String name, String content) throws Exception {
        OutlookFileAttachment att = new OutlookFileAttachment();
        set(att, "setLongFilename", String.class, name);
        set(att, "setData", byte[].class, content.getBytes(StandardCharsets.US_ASCII));
        return att;
    }

    @Test
    public void outlookAttachmentsWithIdenticalNamesAreKept() throws Exception {
        OutlookMessage msg = new OutlookMessage();
        msg.addAttachment(outlookAttachment("scan.pdf", "first"));
        msg.addAttachment(outlookAttachment("scan.pdf", "second"));
        // a signed message wrapped as smime.p7m is replaced by its attachments
        msg.addAttachment(outlookAttachment("smime.p7m", eml()));

        List<Map.Entry<String, byte[]>> list = EmailUtils.getOutlookAttachmentList(msg);
        String[] names = {"scan.pdf", "scan.pdf", "scan.pdf", "scan.pdf", "other.pdf"};
        String[] contents = {"first", "second", "first", "second", "third"};
        Assert.assertEquals(names.length, list.size());
        for (int i = 0; i < names.length; i++) {
            Assert.assertEquals(names[i], list.get(i).getKey());
            Assert.assertEquals(contents[i], new String(list.get(i).getValue(), StandardCharsets.US_ASCII));
        }

        // the map used for forwarding still contains the first attachment of each name
        Map<String, byte[]> map = EmailUtils.getOutlookAttachments(msg);
        Assert.assertEquals(2, map.size());
        Assert.assertEquals("first", new String(map.get("scan.pdf"), StandardCharsets.US_ASCII));
    }
}
