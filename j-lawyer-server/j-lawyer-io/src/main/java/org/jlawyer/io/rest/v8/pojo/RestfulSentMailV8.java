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

/**
 * Response of {@code POST /v8/email/mailboxes/{mailboxId}/send-and-return}: the message as it was
 * sent, as Base64-encoded RFC 822 bytes, so that a client can file it into a case.
 */
public class RestfulSentMailV8 {

    private String emlBase64;

    public RestfulSentMailV8() {
    }

    /**
     * @return the sent message as Base64-encoded .eml bytes
     */
    public String getEmlBase64() {
        return emlBase64;
    }

    /**
     * @param emlBase64 the sent message as Base64-encoded .eml bytes
     */
    public void setEmlBase64(String emlBase64) {
        this.emlBase64 = emlBase64;
    }
}
