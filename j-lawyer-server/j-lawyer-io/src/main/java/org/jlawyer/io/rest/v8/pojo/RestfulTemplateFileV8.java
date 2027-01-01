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

/** A write request for a template, a letterhead or a template folder. Which fields apply depends on the operation. */
public class RestfulTemplateFileV8 {

    /** Folder path starting with "/"; "/" is the top level. */
    private String folder;
    /** File name including its extension. */
    private String name;
    /** New name; only for renaming. */
    private String newName;
    /** Target folder; only for moving. Empty: the folder stays the same. */
    private String newFolder;
    /** File name of an existing template to copy; only for creating. */
    private String copyOf;
    /** Folder of copyOf. Empty: same as folder. */
    private String copyFromFolder;
    /** File content; only for uploading and replacing. */
    private String base64content;

    public String getFolder() {
        return folder;
    }

    public void setFolder(String folder) {
        this.folder = folder;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getNewName() {
        return newName;
    }

    public void setNewName(String newName) {
        this.newName = newName;
    }

    public String getNewFolder() {
        return newFolder;
    }

    public void setNewFolder(String newFolder) {
        this.newFolder = newFolder;
    }

    public String getCopyOf() {
        return copyOf;
    }

    public void setCopyOf(String copyOf) {
        this.copyOf = copyOf;
    }

    public String getCopyFromFolder() {
        return copyFromFolder;
    }

    public void setCopyFromFolder(String copyFromFolder) {
        this.copyFromFolder = copyFromFolder;
    }

    public String getBase64content() {
        return base64content;
    }

    public void setBase64content(String base64content) {
        this.base64content = base64content;
    }
}
