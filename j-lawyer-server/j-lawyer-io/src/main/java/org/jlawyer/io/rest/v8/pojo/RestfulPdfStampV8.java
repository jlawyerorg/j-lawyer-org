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
package org.jlawyer.io.rest.v8.pojo;

/** Request body of {@code POST /v8/pdf/documents/{id}/stamp} and a configured stamp. */
public class RestfulPdfStampV8 {

    private String text;
    /** 6 to 80. */
    private int fontSize = 50;
    /** #RRGGBB. */
    private String color = "#FF0000";
    /** TOPLEFT, TOPCENTER, TOPRIGHT, MIDDLE, BOTTOMLEFT, BOTTOMCENTER or BOTTOMRIGHT. */
    private String position = "TOPRIGHT";
    /** -90 to 90 degrees. */
    private int rotation;
    /** Name of the new document. */
    private String fileName;

    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
    public int getFontSize() { return fontSize; }
    public void setFontSize(int fontSize) { this.fontSize = fontSize; }
    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }
    public String getPosition() { return position; }
    public void setPosition(String position) { this.position = position; }
    public int getRotation() { return rotation; }
    public void setRotation(int rotation) { this.rotation = rotation; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
}
