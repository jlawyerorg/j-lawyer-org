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

import java.util.List;
import java.util.Map;

/**
 * Response of {@code GET /v8/notifications}. A part that could not be determined is null.
 */
public class RestfulNotificationsV8 {

    private Map<String, Integer> inboxUnread;
    private List<RestfulOpenMentionV8> openMentions;
    private String systemStatus;

    /**
     * @return number of unread messages in the inbox, by mailbox id
     */
    public Map<String, Integer> getInboxUnread() {
        return inboxUnread;
    }

    /**
     * @param inboxUnread number of unread messages in the inbox, by mailbox id
     */
    public void setInboxUnread(Map<String, Integer> inboxUnread) {
        this.inboxUnread = inboxUnread;
    }

    /**
     * @return the caller's mentions that are not done yet, newest first
     */
    public List<RestfulOpenMentionV8> getOpenMentions() {
        return openMentions;
    }

    /**
     * @param openMentions the caller's mentions that are not done yet, newest first
     */
    public void setOpenMentions(List<RestfulOpenMentionV8> openMentions) {
        this.openMentions = openMentions;
    }

    /**
     * @return {@code normal}, {@code warning} or {@code error}
     */
    public String getSystemStatus() {
        return systemStatus;
    }

    /**
     * @param systemStatus {@code normal}, {@code warning} or {@code error}
     */
    public void setSystemStatus(String systemStatus) {
        this.systemStatus = systemStatus;
    }
}
