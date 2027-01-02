/*
 * Copyright (C) 2026 Jens Kutschke
 *
 * This file is part of j-lawyer.org.
 *
 * j-lawyer.org is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * j-lawyer.org is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with j-lawyer.org.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.jdimension.jlawyer.pdf;

import java.awt.Color;
import java.io.File;
import java.io.IOException;
import org.apache.log4j.Logger;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;

/**
 *
 * @author jens
 */
public class PdfStamper {

    private static final Logger log = Logger.getLogger(PdfStamper.class.getName());

    private static final PDType1Font FONT = PDType1Font.HELVETICA_BOLD;
    private static final float MARGIN = 20f;
    private static final float TOP_OFFSET = 50f;
    private static final float ALPHA = 0.3f;

    /**
     * Stamps all pages of a PDF in place.
     *
     * @param pdfPath path of the PDF to be modified
     * @param stamp text and rendering attributes of the stamp
     * @throws IOException if the document cannot be read, stamped or written
     */
    public static void stampPdf(String pdfPath, PdfStampConfig stamp) throws IOException {
        try (PDDocument document = PDDocument.load(new File(pdfPath))) {
            stamp(document, stamp);
            document.save(new File(pdfPath));
        } catch (IOException ex) {
            log.error("unable to stamp PDF " + pdfPath, ex);
            throw ex;
        } catch (RuntimeException ex) {
            // e.g. characters the fonts encoding cannot represent
            log.error("unable to stamp PDF " + pdfPath, ex);
            throw new IOException(ex.getMessage(), ex);
        }
    }

    /**
     * Stamps all pages of an open PDF.
     *
     * @param document the document to be modified
     * @param stamp text and rendering attributes of the stamp
     * @throws IOException if a page cannot be stamped
     */
    public static void stamp(PDDocument document, PdfStampConfig stamp) throws IOException {
        for (PDPage page : document.getPages()) {
            stampPage(document, page, stamp);
        }
    }

    private static void stampPage(PDDocument document, PDPage page, PdfStampConfig stamp) throws IOException {
        float pageWidth = page.getMediaBox().getWidth();
        float pageHeight = page.getMediaBox().getHeight();
        int fontSize = stamp.getFontSize();
        String stampText = stamp.getText();

        float textWidth = getTextWidth(stampText, FONT, fontSize);
        float capHeight = FONT.getFontDescriptor().getCapHeight() / 1000f * fontSize;
        double rotationAngle = Math.toRadians(stamp.getRotation());

        // horizontal extent shrinks when the text is rotated
        float effectiveWidth = (float) Math.abs(Math.cos(rotationAngle)) * textWidth;
        // vertical offset of the far end of the text relative to its baseline:
        // positive means it points upwards, negative means it drops below
        float rise = (float) Math.sin(rotationAngle) * textWidth;
        float above = Math.max(0f, rise);
        float below = Math.max(0f, -rise);

        float textX;
        switch (stamp.getPosition()) {
            case TOPLEFT:
            case BOTTOMLEFT:
                textX = MARGIN;
                break;
            case TOPCENTER:
            case BOTTOMCENTER:
            case MIDDLE:
                textX = (pageWidth - effectiveWidth) / 2f;
                break;
            default:
                textX = pageWidth - effectiveWidth - MARGIN;
                break;
        }

        float textY;
        switch (stamp.getPosition()) {
            case MIDDLE:
                textY = (pageHeight - capHeight - above - below) / 2f + below;
                break;
            case BOTTOMLEFT:
            case BOTTOMCENTER:
            case BOTTOMRIGHT:
                textY = MARGIN + below;
                break;
            default:
                textY = pageHeight - TOP_OFFSET - above;
                break;
        }

        textX = clamp(textX, MARGIN, Math.max(MARGIN, pageWidth - MARGIN));
        textY = clamp(textY, MARGIN, Math.max(MARGIN, pageHeight - MARGIN));

        Color color = stamp.getColor() == null ? PdfStampConfig.DEFAULT_COLOR : stamp.getColor();

        try (PDPageContentStream contentStream = new PDPageContentStream(document, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
            // Set transparency
            PDExtendedGraphicsState graphicsState = new PDExtendedGraphicsState();
            graphicsState.setNonStrokingAlphaConstant(ALPHA);
            contentStream.setGraphicsStateParameters(graphicsState);

            contentStream.beginText();
            contentStream.setFont(FONT, fontSize);
            contentStream.setNonStrokingColor(color);
            contentStream.setTextMatrix(Matrix.getRotateInstance(rotationAngle, textX, textY));
            contentStream.showText(stampText);
            contentStream.endText();
        }
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float getTextWidth(String text, PDType1Font font, float fontSize) {
        float textWidth = 0;
        try {
            textWidth = font.getStringWidth(text) / 1000 * fontSize;
        } catch (IOException e) {
            log.error(e);
        }
        return textWidth;
    }

}
