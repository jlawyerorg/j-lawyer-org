package com.jdimension.jlawyer.client.utils.convert;

import static com.jdimension.jlawyer.client.utils.convert.Helper.EMAIL_HEADER_ID;
import com.lowagie.text.DocumentException;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import javax.mail.MessagingException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.apache.commons.lang3.StringUtils.isNotBlank;

/**
 * Convert eml to HTML and PDF
 * <p>
 * If you want you can download the email attachments to and add header to the
 * generated pdf file (for example: sender, recipients, subject)
 *
 * @author nickdale
 * @version 1.0.2
 */
public class ParserUtil {

    private final MimeMessageParser messageParser;
    private final boolean downloadAttachments;
    private final StringBuilder bodyBuilder;
    private final ConvertedFile convertedFile;
    private final boolean addEmailHeaders;

    public ParserUtil(byte[] email) throws Exception {
        this(email, Boolean.FALSE, Boolean.FALSE);
    }

    public ParserUtil(byte[] email, boolean addEmailHeadersToPdf) throws Exception {
        this(email, Boolean.FALSE, addEmailHeadersToPdf);
    }

    public ParserUtil(byte[] email, boolean downloadAttachments, boolean addEmailHeadersToPdf) throws Exception {
        this(MimeMessageParser.instance(email), downloadAttachments, addEmailHeadersToPdf);
    }

    public ParserUtil(String emailFilePath) throws Exception {
        this(emailFilePath, Boolean.FALSE, Boolean.FALSE);
    }

    public ParserUtil(String emailFilePath, boolean addEmailHeadersToPdf) throws Exception {
        this(emailFilePath, Boolean.FALSE, addEmailHeadersToPdf);
    }

    public ParserUtil(String emailFilePath, boolean downloadAttachments, boolean addEmailHeadersToPdf) throws Exception {
        this(MimeMessageParser.instance(emailFilePath), downloadAttachments, addEmailHeadersToPdf);
    }

    public ParserUtil(InputStream emailInputStream) throws Exception {
        this(emailInputStream, Boolean.FALSE, Boolean.FALSE);
    }

    public ParserUtil(InputStream emailInputStream, boolean addEmailHeadersToPdf) throws Exception {
        this(emailInputStream, Boolean.FALSE, addEmailHeadersToPdf);
    }

    public ParserUtil(InputStream emailInputStream, boolean downloadAttachments, boolean addEmailHeadersToPdf) throws Exception {
        this(MimeMessageParser.instance(emailInputStream), downloadAttachments, addEmailHeadersToPdf);
    }

    private ParserUtil(MimeMessageParser messageParser, boolean downloadAttachments, boolean addEmailHeadersToPdf) {
        this.messageParser = messageParser;
        this.downloadAttachments = downloadAttachments;
        this.addEmailHeaders = addEmailHeadersToPdf;
        this.bodyBuilder = new StringBuilder();
        this.convertedFile = new ConvertedFile();
    }

    /**
     * This method is using the default directory and file names.
     *
     * @return
     * @throws IOException
     * @throws MessagingException
     * @throws DocumentException
     */
//    public ConvertedFile createFile() throws IOException, MessagingException, DocumentException {
//        return createFile(null, null, null);
//    }
    /**
     * @param tempDir your directory
     * @param htmlName generated html file name
     * @param pdfName generated pdf file name
     * @return instance of ConvertedFile
     * @throws IOException
     * @throws MessagingException
     * @throws MimeTypeException
     * @throws DocumentException
     * @see ConvertedFile
     */
//    public ConvertedFile createFile(Path tempDir, String htmlName, String pdfName) throws IOException, MessagingException, DocumentException {
//        if (isNull(tempDir)) {
//            tempDir = Files.createTempDirectory(TEMP_DIR);
//        }
//        if (isBlank(htmlName)) {
//            htmlName = DEFAULT_HTML_NAME;
//        }
//        if (isBlank(pdfName)) {
//            pdfName = DEFAULT_PDF_NAME;
//        }
//        File emailFile = Files.createFile(tempDir.resolve(htmlName)).toFile();
//        String htmlBody = messageParser.getMimeMessageObject().getHtmlBody();
//
//        writeToFile(htmlBody.getBytes(ofNullable(messageParser.getMimeMessageObject().getCharset()).orElse(UTF_8)), emailFile);
//        convertedFile.setEmailInHtml(emailFile);
//
//        File pdfFile = Files.createFile(tempDir.resolve(pdfName)).toFile();
//        convertToPdf(htmlBody, pdfFile);
//        convertedFile.setPdf(pdfFile);
//        if (downloadAttachments) {
//            attachments(messageParser, tempDir);
//        }
//        return convertedFile;
//    }
    public String convertToFullHtml(List<String> attachments) throws Exception {
        String htmlBody = messageParser.getMimeMessageObject().getHtmlBody();
        final Document document = Jsoup.parse(htmlBody);
        //document.outputSettings() .syntax(Document.OutputSettings.Syntax.xml);
        if (addEmailHeaders) {
            messageParser.getHeaderData().forEach(this::append);
            document.body().prepend("<table id=\"header_fields\"\n"
                    + "       style=\"background: white; margin: auto; border: 1px solid #DDD; border-radius: 3px; padding: 8px; width: 90%; box-sizing: border-box;\">\n"
                    + "</table>\n"
                    + "");
            document.getElementById(EMAIL_HEADER_ID).append(bodyBuilder.toString());
        }
        
        if(attachments!=null && !attachments.isEmpty()) {
            document.body().append("<p>&nbsp;</p><b>Anlagen:</b><br/>");
            // build rows via the DOM: body().append() parses each fragment on its own, so rows appended
            // separately would end up outside the table; text() also escapes the attachment names
            Element attachmentTable = document.body().appendElement("table")
                    .attr("style", "background: white; margin: auto; border: 1px solid #DDD; border-radius: 3px; padding: 8px; width: 90%; box-sizing: border-box;");
            for(String att: attachments) {
                attachmentTable.appendElement("tr").appendElement("td").text(att);
            }
        }

        
        // the result is always written as UTF-8, regardless of the charset of the mail
        document.select("meta[http-equiv=Content-Type], meta[charset]").remove();
        document.charset(StandardCharsets.UTF_8);

        //renderer.setDocumentFromString(document.html());
        return document.html();
    }

//    private void convertToPdf(final String htmlBody, final File pdfFile) throws IOException, DocumentException, MessagingException {
//        ITextRenderer renderer = new ITextRenderer(20f * 4.5f / 3f, 20);
//        OutputStream outputStream = new FileOutputStream(pdfFile);
//
//        final Document document = Jsoup.parse(htmlBody);
//        document.outputSettings().syntax(Document.OutputSettings.Syntax.xml);
//        if (addEmailHeaders) {
//            messageParser.getHeaderData().forEach(this::append);
//            document.body().prepend(readTemplate(HEADER_TEMPLATE_CONTAINER));
//            document.getElementById(EMAIL_HEADER_ID).append(bodyBuilder.toString());
//        }
//        renderer.setDocumentFromString(document.html());
//        renderer.layout();
//        renderer.createPDF(outputStream);
//    }
    private void append(final HeaderPart headerPart) {
        if (isNotBlank(headerPart.getData())) {
            bodyBuilder.append(String.format(headerPart.getTemplate(), headerPart.getName(), headerPart.getData()));
        }
    }

//    private void attachments(final MimeMessageParser messageParser, final Path dir) throws MimeTypeException, IOException {
//        List<AttachmentResource> attachments = EmailConverter.mimeMessageToEmail(messageParser.getMimeMessage()).getAttachments();
//        if (isEmpty(attachments)) return;
//        for (AttachmentResource resource : attachments) {
//            String attachmentFilename = resource.getDataSource().getName();
//            if (isBlank(attachmentFilename)) {
//                attachmentFilename = UNKNOWN + MimeTypes.getDefaultMimeTypes().forName(resource.getDataSource().getContentType()).getExtension();
//            }
//            File file = Files.createFile(dir.resolve(attachmentFilename)).toFile();
//            writeToFile(resource.getDataSource().getInputStream(), file);
//            this.convertedFile.addAttachment(file);
//        }
//    }
}
