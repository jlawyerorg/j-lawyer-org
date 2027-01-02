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

/**
 * Configuration of a single PDF stamp: its text plus the attributes that
 * determine how it is rendered onto a page.
 *
 * Stamps are persisted as plain option group entries (table server_options,
 * option group document.pdfstamps) which offer nothing but a single string
 * value. The rendering attributes are therefore encoded into that value:
 *
 * <pre>KOPIE|size=48|color=FF0000|pos=TOPRIGHT|rot=0</pre>
 *
 * Legacy entries carry the stamp text only; all attributes then fall back to
 * their defaults. The separator must not occur within the stamp text - use
 * {@link #validateText(java.lang.String)} before storing user input.
 *
 * @author jens
 */
public class PdfStampConfig {

    public static final String SEPARATOR = "|";

    public static final int DEFAULT_FONT_SIZE = 50;
    public static final int MIN_FONT_SIZE = 6;
    public static final int MAX_FONT_SIZE = 80;

    public static final int DEFAULT_ROTATION = 0;
    public static final int MIN_ROTATION = -90;
    public static final int MAX_ROTATION = 90;

    public static final Color DEFAULT_COLOR = Color.RED;
    public static final Position DEFAULT_POSITION = Position.TOPRIGHT;

    public static final int MAX_TEXT_LENGTH = 180;

    private static final String KEY_SIZE = "size";
    private static final String KEY_COLOR = "color";
    private static final String KEY_POSITION = "pos";
    private static final String KEY_ROTATION = "rot";

    /**
     * Where on the page a stamp is placed.
     */
    public enum Position {
        TOPLEFT("oben links"),
        TOPCENTER("oben Mitte"),
        TOPRIGHT("oben rechts"),
        MIDDLE("Mitte"),
        BOTTOMLEFT("unten links"),
        BOTTOMCENTER("unten Mitte"),
        BOTTOMRIGHT("unten rechts");

        private final String label;

        private Position(String label) {
            this.label = label;
        }

        public String getLabel() {
            return this.label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }

    private String text = "";
    private int fontSize = DEFAULT_FONT_SIZE;
    private Color color = DEFAULT_COLOR;
    private Position position = DEFAULT_POSITION;
    private int rotation = DEFAULT_ROTATION;

    public PdfStampConfig() {
        super();
    }

    public PdfStampConfig(String text) {
        this.text = text;
    }

    /**
     * Reads a stamp configuration from its stored representation. Never fails -
     * anything that cannot be interpreted falls back to the defaults.
     *
     * @param storedValue value of the option group entry, may be null
     * @return the stamp configuration
     */
    public static PdfStampConfig parse(String storedValue) {
        PdfStampConfig config = new PdfStampConfig();
        if (storedValue == null) {
            return config;
        }

        String[] segments = storedValue.split("\\" + SEPARATOR, -1);
        StringBuilder textBuffer = new StringBuilder(segments[0]);
        for (int i = 1; i < segments.length; i++) {
            if (!config.applyAttribute(segments[i])) {
                // no known attribute - legacy text that contained the separator
                textBuffer.append(SEPARATOR).append(segments[i]);
            }
        }
        config.text = textBuffer.toString();
        return config;
    }

    private boolean applyAttribute(String segment) {
        int equals = segment.indexOf('=');
        if (equals < 1) {
            return false;
        }

        String key = segment.substring(0, equals);
        String value = segment.substring(equals + 1);
        switch (key) {
            case KEY_SIZE:
                Integer size = toInt(value);
                if (size != null && size >= MIN_FONT_SIZE && size <= MAX_FONT_SIZE) {
                    this.fontSize = size;
                }
                return true;
            case KEY_COLOR:
                Color parsedColor = toColor(value);
                if (parsedColor != null) {
                    this.color = parsedColor;
                }
                return true;
            case KEY_POSITION:
                Position parsedPosition = toPosition(value);
                if (parsedPosition != null) {
                    this.position = parsedPosition;
                }
                return true;
            case KEY_ROTATION:
                Integer rot = toInt(value);
                if (rot != null && rot >= MIN_ROTATION && rot <= MAX_ROTATION) {
                    this.rotation = rot;
                }
                return true;
            default:
                return false;
        }
    }

    private static Integer toInt(String value) {
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException nfe) {
            return null;
        }
    }

    private static Color toColor(String value) {
        if (value == null || !value.matches("[0-9a-fA-F]{6}")) {
            return null;
        }
        return new Color(Integer.parseInt(value, 16));
    }

    private static Position toPosition(String value) {
        for (Position p : Position.values()) {
            if (p.name().equalsIgnoreCase(value)) {
                return p;
            }
        }
        return null;
    }

    /**
     * Renders this configuration into the string stored as the option group
     * value. All attributes are written, even if they equal the defaults.
     *
     * @return the stored representation
     */
    public String toStoredValue() {
        StringBuilder sb = new StringBuilder(this.text == null ? "" : this.text);
        sb.append(SEPARATOR).append(KEY_SIZE).append("=").append(this.fontSize);
        sb.append(SEPARATOR).append(KEY_COLOR).append("=").append(toHex(this.color));
        sb.append(SEPARATOR).append(KEY_POSITION).append("=").append(this.position.name());
        sb.append(SEPARATOR).append(KEY_ROTATION).append("=").append(this.rotation);
        return sb.toString();
    }

    private static String toHex(Color color) {
        return String.format("%06X", (color == null ? DEFAULT_COLOR : color).getRGB() & 0xFFFFFF);
    }

    /**
     * Checks whether a stamp text can be stored.
     *
     * @param text the stamp text
     * @return an error message ready to be displayed, or null if the text is valid
     */
    public static String validateText(String text) {
        if (text == null || text.trim().isEmpty()) {
            return "Der Stempeltext darf nicht leer sein.";
        }
        if (text.contains(SEPARATOR)) {
            return "Der Stempeltext darf kein '" + SEPARATOR + "' enthalten.";
        }
        if (text.length() > MAX_TEXT_LENGTH) {
            return "Der Stempeltext darf höchstens " + MAX_TEXT_LENGTH + " Zeichen lang sein.";
        }
        return null;
    }

    public static boolean isValidText(String text) {
        return validateText(text) == null;
    }

    @Override
    public String toString() {
        return this.text;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public int getFontSize() {
        return fontSize;
    }

    public void setFontSize(int fontSize) {
        this.fontSize = fontSize;
    }

    public Color getColor() {
        return color;
    }

    public void setColor(Color color) {
        this.color = color;
    }

    public Position getPosition() {
        return position;
    }

    public void setPosition(Position position) {
        this.position = position;
    }

    public int getRotation() {
        return rotation;
    }

    public void setRotation(int rotation) {
        this.rotation = rotation;
    }

}
