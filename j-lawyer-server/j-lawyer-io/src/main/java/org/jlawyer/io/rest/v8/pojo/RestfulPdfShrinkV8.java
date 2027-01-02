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

/** Request body of {@code POST /v8/pdf/documents/{id}/shrink}. */
public class RestfulPdfShrinkV8 {

    /** JPEG quality of the images, 0.05 to 1. */
    private float quality = 0.5f;
    /** Factor for the size of the images, 0.1 to 1. */
    private float scale = 1f;
    /** COLOR, GRAY or BLACKWHITE. */
    private String colorMode = "COLOR";
    /** Name of the new document; empty to replace the content of the document. */
    private String fileName;

    public float getQuality() { return quality; }
    public void setQuality(float quality) { this.quality = quality; }
    public float getScale() { return scale; }
    public void setScale(float scale) { this.scale = scale; }
    public String getColorMode() { return colorMode; }
    public void setColorMode(String colorMode) { this.colorMode = colorMode; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
}
