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
package com.jdimension.jlawyer.services;

import com.jdimension.jlawyer.persistence.ArchiveFileDocumentsBean;
import javax.ejb.Local;

/**
 *
 * @author jens
 */
@Local
public interface DocUtilityServiceLocal {

    ArchiveFileDocumentsBean convertToPdf(String docId) throws Exception;

    /**
     * Returns the current content of a case document as PDF without storing it: PDF documents
     * unchanged, other formats converted by StirlingPDF.
     *
     * @param docId the id of the document
     * @return the PDF
     * @throws InvalidRequestException if the format is not supported or StirlingPDF is not configured
     * @throws Exception if the caller has no access to the document or the conversion fails
     */
    byte[] getAsPdf(String docId) throws Exception;
    
}
