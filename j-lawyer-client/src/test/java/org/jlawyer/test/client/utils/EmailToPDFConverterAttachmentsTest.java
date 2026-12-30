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
package org.jlawyer.test.client.utils;

import com.jdimension.jlawyer.client.utils.EmailToPDFConverter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Base64;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.Assert;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class EmailToPDFConverterAttachmentsTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private static String pdfPart(int pages) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream bOut = new ByteArrayOutputStream()) {
            for (int i = 0; i < pages; i++) {
                doc.addPage(new PDPage());
            }
            doc.save(bOut);
            return "--b\r\nContent-Type: application/pdf\r\nContent-Transfer-Encoding: base64\r\n"
                    + "Content-Disposition: attachment; filename=\"scan.pdf\"\r\n\r\n"
                    + Base64.getMimeEncoder().encodeToString(bOut.toByteArray()) + "\r\n";
        }
    }

    private static int pages(String file) throws Exception {
        try (PDDocument doc = PDDocument.load(new File(file))) {
            return doc.getNumberOfPages();
        }
    }

    @Test
    public void attachmentsWithIdenticalNamesAreAllConverted() throws Exception {
        String eml = "Subject: Test\r\nMIME-Version: 1.0\r\nContent-Type: multipart/mixed; boundary=\"b\"\r\n\r\n"
                + "--b\r\nContent-Type: text/plain\r\n\r\nText\r\n" + pdfPart(1) + pdfPart(2) + "--b--\r\n";
        File emlFile = folder.newFile("identical-names.eml");
        Files.write(emlFile.toPath(), eml.getBytes(StandardCharsets.US_ASCII));

        List<String> pdfs = EmailToPDFConverter.convertAttachmentsToPdf(emlFile.getAbsolutePath());

        Assert.assertEquals(2, pdfs.size());
        Assert.assertEquals(1, pages(pdfs.get(0)));
        Assert.assertEquals(2, pages(pdfs.get(1)));
    }
}
