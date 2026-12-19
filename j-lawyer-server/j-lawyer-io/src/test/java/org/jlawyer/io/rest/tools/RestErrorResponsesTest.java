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
package org.jlawyer.io.rest.tools;

import com.jdimension.jlawyer.services.CaseAccessDeniedException;
import com.jdimension.jlawyer.services.ResourceNotFoundException;
import javax.ejb.EJBAccessException;
import javax.ejb.EJBException;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * Checks that {@link RestErrorResponses} derives the HTTP status from the exception type.
 */
public class RestErrorResponsesTest {

    @Test
    public void deniedCaseAccessIsForbidden() {
        assertEquals(403, RestErrorResponses.statusFor(new CaseAccessDeniedException("Keine Berechtigung für diese Akte")));
    }

    @Test
    public void missingRoleIsForbidden() {
        assertEquals(403, RestErrorResponses.statusFor(new EJBAccessException("not allowed")));
    }

    @Test
    public void missingEntityIsNotFound() {
        assertEquals(404, RestErrorResponses.statusFor(new ResourceNotFoundException("Dokument mit ID x existiert nicht!")));
    }

    @Test
    public void deniedAccessAsCauseIsForbidden() {
        Exception wrapped = new EJBException(new Exception("wrapper", new CaseAccessDeniedException("denied")));
        assertEquals(403, RestErrorResponses.statusFor(wrapped));
    }

    @Test
    public void otherExceptionsAreServerErrors() {
        assertEquals(500, RestErrorResponses.statusFor(new Exception("boom")));
        assertEquals(500, RestErrorResponses.statusFor(null));
    }

    @Test
    public void envelopeCarriesTheStatus() {
        String body = RestErrorResponses.body(403, new CaseAccessDeniedException("Keine Berechtigung für diese Akte"));
        assertTrue(body, body.startsWith("{\"status\":403,\"error\":\"CaseAccessDeniedException\""));
        assertTrue(body, body.contains("Keine Berechtigung für diese Akte"));
        assertTrue(RestErrorResponses.body(new Exception("boom")).startsWith("{\"status\":500,"));
    }
}
