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
package org.jlawyer.io.rest.v8;

import javax.ejb.Local;
import javax.ws.rs.core.Response;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfEncryptV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfMergeV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfRedactV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfReorderV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfShrinkV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfSplitV8;
import org.jlawyer.io.rest.v8.pojo.RestfulPdfStampV8;

/** Local interface of the PDF tools endpoint. */
@Local
public interface PdfEndpointLocalV8 {

    Response getPages(String id, int from, int count, int width);

    Response reorder(String id, RestfulPdfReorderV8 body);

    Response split(String id, RestfulPdfSplitV8 body);

    Response merge(RestfulPdfMergeV8 body, boolean preview);

    Response getStamps();

    Response stamp(String id, RestfulPdfStampV8 body, boolean preview);

    Response getRedactionTerms(String id);

    Response redact(String id, RestfulPdfRedactV8 body, boolean preview);

    Response shrink(String id, RestfulPdfShrinkV8 body, boolean preview);

    Response encrypt(String id, RestfulPdfEncryptV8 body);
}
