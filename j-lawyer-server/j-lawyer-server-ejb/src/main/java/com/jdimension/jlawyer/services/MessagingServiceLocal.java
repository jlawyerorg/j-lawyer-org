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

import com.jdimension.jlawyer.persistence.InstantMessage;
import com.jdimension.jlawyer.persistence.InstantMessageMention;
import java.util.Date;
import java.util.List;
import java.util.Map;
import javax.ejb.Local;

/**
 *
 * @author jens
 */
@Local
public interface MessagingServiceLocal {
    
    InstantMessage submitMessage(InstantMessage message) throws Exception;
    
    boolean deleteMessage(String messageId) throws Exception;
    
    List<InstantMessage> getMessagesForCase(String caseId) throws Exception;
    
    Map<String, Integer> getMessageCountsForDocuments(String caseId) throws Exception;
    
    List<InstantMessage> getMessagesForDocument(String documentId) throws Exception;
    
    List<InstantMessage> getMessagesSince(Date since, int maxNumberOfMessages) throws Exception;
    
    boolean markMentionDone(String mentionId, boolean done) throws Exception;

    /**
     * Returns the caller's mentions that are not done yet, newest message first. Mentions in messages
     * of cases the caller may not access are left out.
     *
     * @return the open mentions of the caller, never null
     * @throws Exception if the mentions can not be loaded
     */
    List<InstantMessageMention> getOpenMentions() throws Exception;

    /**
     * Returns the messages the caller sent that others have not completed yet, newest first. Messages
     * with an open mention of the caller are left out, they belong to {@link #getOpenMentions()}, and
     * so are messages of cases the caller may not access.
     *
     * @param since only messages sent after this date
     * @return the messages, never null
     * @throws Exception if the messages can not be loaded
     */
    List<InstantMessage> getSentMessagesWithOpenMentions(Date since) throws Exception;
    

    // used by the server-side AI tools
    List<InstantMessage> getMessagesSince(Date since) throws Exception;

}
