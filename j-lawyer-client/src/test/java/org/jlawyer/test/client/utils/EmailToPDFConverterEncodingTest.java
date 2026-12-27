package org.jlawyer.test.client.utils;

import com.jdimension.jlawyer.client.utils.EmailToPDFConverter;
import java.io.File;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * The intermediate HTML of a mail must be UTF-8 and declared as such, whatever
 * the platform default and the charset of the mail are (#3891). The build runs
 * this test twice: with the platform default and with Cp1252 as on Windows.
 */
public class EmailToPDFConverterEncodingTest {

    private static final String SUBJECT = "Gr\u00fc\u00dfe";
    private static final String BODY = "sch\u00f6n aus K\u00f6ln";
    // not representable in Cp1252 / ISO-8859-1
    private static final String ATTACHMENT = "\u0141\u00f3d\u017a.txt";

    @Test
    public void utf8HtmlWithMeta() throws Exception {
        assertConverted("text/html; charset=UTF-8",
                "<html><head><meta charset=\"utf-8\"></head><body>" + BODY + "</body></html>", StandardCharsets.UTF_8, BODY);
    }

    @Test
    public void utf8HtmlWithoutMeta() throws Exception {
        assertConverted("text/html; charset=UTF-8", "<p>" + BODY + "</p>", StandardCharsets.UTF_8, BODY);
    }

    @Test
    public void utf8PlainText() throws Exception {
        assertConverted("text/plain; charset=UTF-8", BODY, StandardCharsets.UTF_8, BODY);
    }

    @Test
    public void latin1HtmlWithHttpEquiv() throws Exception {
        assertConverted("text/html; charset=ISO-8859-1",
                "<html><head><meta http-equiv=\"content-type\" content=\"text/html; charset=iso-8859-1\"></head><body>" + BODY + "</body></html>",
                StandardCharsets.ISO_8859_1, BODY);
    }

    @Test
    public void windows1252PlainText() throws Exception {
        assertConverted("text/plain; charset=windows-1252", BODY, Charset.forName("windows-1252"), BODY);
    }

    @Test
    public void missingCharset() throws Exception {
        assertConverted("text/plain", "plain ascii", StandardCharsets.US_ASCII, "plain ascii");
        assertConverted("text/html", "<p>plain ascii</p>", StandardCharsets.US_ASCII, "plain ascii");
    }

    @Test
    public void unknownCharset() throws Exception {
        assertConverted("text/html; charset=foo-1", "<p>" + BODY + "</p>", StandardCharsets.UTF_8, BODY);
    }

    private void assertConverted(String contentType, String body, Charset mailCharset, String expectedBody) throws Exception {
        String eml = "From: a@example.org\r\n"
                + "To: b@example.org\r\n"
                + "Subject: =?UTF-8?Q?Gr=C3=BC=C3=9Fe?=\r\n"
                + "MIME-Version: 1.0\r\n"
                + "Content-Type: multipart/mixed; boundary=\"b1\"\r\n\r\n"
                + "--b1\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Transfer-Encoding: 8bit\r\n\r\n"
                + body + "\r\n"
                + "--b1\r\n"
                + "Content-Type: application/octet-stream\r\n"
                + "Content-Disposition: attachment; filename=\"=?UTF-8?Q?=C5=81=C3=B3d=C5=BA.txt?=\"\r\n\r\n"
                + "x\r\n"
                + "--b1--\r\n";
        File emlFile = File.createTempFile("encoding-test", ".eml");
        File htmlFile = null;
        try {
            Files.write(emlFile.toPath(), eml.getBytes(mailCharset));
            htmlFile = EmailToPDFConverter.convertToHtmlFile(emlFile.getAbsolutePath());

            String html = new String(Files.readAllBytes(htmlFile.toPath()), StandardCharsets.UTF_8);
            Document doc = Jsoup.parse(html);
            assertEquals("exactly one charset declaration", 1, doc.select("meta[charset], meta[http-equiv=Content-Type]").size());
            assertEquals("UTF-8", doc.select("meta[charset]").attr("charset").toUpperCase());
            assertTrue("subject: " + html, doc.text().contains(SUBJECT));
            assertTrue("body: " + html, doc.text().contains(expectedBody));
            assertTrue("attachment: " + html, doc.text().contains(ATTACHMENT));
        } finally {
            emlFile.delete();
            if (htmlFile != null) {
                htmlFile.delete();
            }
        }
    }
}
