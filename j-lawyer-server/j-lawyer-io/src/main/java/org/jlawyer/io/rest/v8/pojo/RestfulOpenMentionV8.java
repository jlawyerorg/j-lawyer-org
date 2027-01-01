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

import com.jdimension.jlawyer.persistence.InstantMessage;
import com.jdimension.jlawyer.persistence.InstantMessageMention;

/**
 * A mention of the caller in an instant message that is not done yet.
 */
public class RestfulOpenMentionV8 {

    private String id;
    private String messageId;
    private String sender;
    private String content;
    private Long sent;
    private String caseId;
    private String caseFileNumber;
    private String caseName;

    /**
     * @param mention the mention, with its message
     * @return the REST representation
     */
    public static RestfulOpenMentionV8 fromMention(InstantMessageMention mention) {
        RestfulOpenMentionV8 r = new RestfulOpenMentionV8();
        InstantMessage message = mention.getMessage();
        r.id = mention.getId();
        r.messageId = message.getId();
        r.sender = message.getSender();
        r.content = message.getContent();
        r.sent = message.getSent() == null ? null : message.getSent().getTime();
        if (message.getCaseContext() != null) {
            r.caseId = message.getCaseContext().getId();
            r.caseFileNumber = message.getCaseContext().getFileNumber();
            r.caseName = message.getCaseContext().getName();
        }
        return r;
    }

    /**
     * @return id of the mention, as expected by {@code PUT /v7/messages/mentions/{id}/done}
     */
    public String getId() {
        return id;
    }

    /**
     * @return id of the message containing the mention
     */
    public String getMessageId() {
        return messageId;
    }

    /**
     * @return principal id of the sender
     */
    public String getSender() {
        return sender;
    }

    /**
     * @return text of the message
     */
    public String getContent() {
        return content;
    }

    /**
     * @return time the message was sent, in epoch milliseconds
     */
    public Long getSent() {
        return sent;
    }

    /**
     * @return id of the case the message belongs to, null if none
     */
    public String getCaseId() {
        return caseId;
    }

    /**
     * @return file number of the case, null if none
     */
    public String getCaseFileNumber() {
        return caseFileNumber;
    }

    /**
     * @return name of the case, null if none
     */
    public String getCaseName() {
        return caseName;
    }
}
