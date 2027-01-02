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
import java.util.ArrayList;
import java.util.List;

/**
 * A message sent by the caller with mentions of others that are not done yet.
 */
public class RestfulSentMentionsV8 {

    private String messageId;
    private String content;
    private Long sent;
    private String caseId;
    private String caseFileNumber;
    private String caseName;
    private final List<String> openFor = new ArrayList<>();

    /**
     * @param message the message, with its mentions
     * @return the REST representation
     */
    public static RestfulSentMentionsV8 fromMessage(InstantMessage message) {
        RestfulSentMentionsV8 r = new RestfulSentMentionsV8();
        r.messageId = message.getId();
        r.content = message.getContent();
        r.sent = message.getSent() == null ? null : message.getSent().getTime();
        if (message.getCaseContext() != null) {
            r.caseId = message.getCaseContext().getId();
            r.caseFileNumber = message.getCaseContext().getFileNumber();
            r.caseName = message.getCaseContext().getName();
        }
        for (InstantMessageMention m : message.getMentions()) {
            if (!m.isDone()) {
                r.openFor.add(m.getPrincipal());
            }
        }
        return r;
    }

    /**
     * @return id of the message
     */
    public String getMessageId() {
        return messageId;
    }

    /**
     * @return text of the message
     */
    public String getContent() {
        return content;
    }

    /**
     * @return time the message was sent as epoch milliseconds
     */
    public Long getSent() {
        return sent;
    }

    /**
     * @return id of the case the message belongs to, null if there is none
     */
    public String getCaseId() {
        return caseId;
    }

    /**
     * @return file number of the case, null if there is none
     */
    public String getCaseFileNumber() {
        return caseFileNumber;
    }

    /**
     * @return name of the case, null if there is none
     */
    public String getCaseName() {
        return caseName;
    }

    /**
     * @return principal ids of the users whose mention is not done yet
     */
    public List<String> getOpenFor() {
        return openFor;
    }
}
