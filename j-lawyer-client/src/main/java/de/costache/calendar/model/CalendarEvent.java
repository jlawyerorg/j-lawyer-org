/**
 * Copyright 2013 Theodor Costache
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License. 
 */
package de.costache.calendar.model;

import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import java.util.Date;
import java.util.Observable;

/**
 * @author theodorcostache
 */
public class CalendarEvent extends Observable implements Comparable<CalendarEvent> {


    private String summary;
    private String description;
    private String location;
    protected String assignee;
    protected String createdBy;
    private Date start;
    private Date end;
    private EventType type;
    private boolean selected;
    private boolean allDay;
    private int priority;
    private boolean holiday;
    
    protected ArchiveFileBean caseDto=null;

    // The identifying fields of the case, as the calendar views display them. They are set when
    // the event comes from a projection, which carries these columns instead of the case itself -
    // a case eagerly drags its owner group and its whole folder tree along. caseDto stays null in
    // that situation and is fetched on demand, when the user actually opens the case.
    private String caseId=null;
    private String caseNumber=null;
    private String caseName=null;
    private String caseReason=null;
    private String caseLawyer=null;

    // ID of the ArchiveFileReviewsBean on the server / in the database
    private String eventId=null;

    /**
     *
     */
    public CalendarEvent() {
        type = new EventType();
        type.setName("default");
        type.setUniqueKey("default");
    }

    public CalendarEvent(final Date start, final Date end) {
        this();
        this.start = start;
        this.end = end;
    }

    public CalendarEvent(final String summary, final Date start, final Date end) {
        this(start, end);
        this.summary = summary;
        this.start = start;
        this.end = end;
    }

    public CalendarEvent(final Date start, final Date end, final EventType type) {
        this(start, end);
        this.type = type;
    }

    public CalendarEvent(final String summary, final Date start, final Date end, final EventType type) {
        this(summary, start, end);
        this.type = type;
    }

    /**
     * @return the summary
     */
    public String getSummary() {
        return summary;
    }

    /**
     * @param summary the summary to set
     */
    public void setSummary(final String summary) {
        this.summary = summary;
        setChanged();
        notifyObservers(Property.SUMMARY);
        clearChanged();
    }

    /**
     * @return the description
     */
    public String getDescription() {
        return description;
    }

    /**
     * @param description the description to set
     */
    public void setDescription(final String description) {
        this.description = description;
        setChanged();
        notifyObservers(Property.DESCRIPTION);
        clearChanged();
    }

    /**
     * @return the location
     */
    public String getLocation() {
        return location;
    }

    /**
     * @param location the location to set
     */
    public void setLocation(final String location) {
        this.location = location;
        setChanged();
        notifyObservers(Property.LOCATION);
        clearChanged();
    }

    /**
     * @return the start
     */
    public Date getStart() {
        return start;
    }

    /**
     * @param start the start to set
     */
    public void setStart(final Date start) {
        this.start = start;
        setChanged();
        notifyObservers(Property.START);
        clearChanged();
    }

    /**
     * @return the end
     */
    public Date getEnd() {
        return end;
    }

    /**
     * @param end the end to set
     */
    public void setEnd(final Date end) {
        this.end = end;
        setChanged();
        notifyObservers(Property.END);
        clearChanged();
    }

    /**
     * @return the type
     */
    public EventType getType() {
        return type;
    }

    /**
     * @param type the type to set
     */
    public void setType(final EventType type) {
        this.type = type;
        setChanged();
        notifyObservers(Property.TYPE);
        clearChanged();
    }

    /**
     * @return
     */
    public boolean isSelected() {
        return selected;
    }

    /**
     * @param selected
     */
    public void setSelected(boolean selected) {
        this.selected = selected;
    }

    /**
     * @return the type
     */
    public boolean isAllDay() {
        return allDay;
    }

    /**
     * @param value
     */
    public void setAllDay(final boolean value) {
        this.allDay = value;
        setChanged();
        notifyObservers(Property.ALLDAY);
        clearChanged();
    }

    /**
     * @return the priority
     */
    public int getPriority() {
        return priority;
    }

    /**
     * @param value the priority to set
     */
    public void setPriority(final int value) {
        this.priority = value;
        setChanged();
        notifyObservers(Property.PRIORITY);
        clearChanged();
    }

    public boolean isHoliday() {
        return holiday;
    }

    public void setHoliday(boolean holiday) {
        this.holiday = holiday;
    }

    @Override
    public int hashCode() {
        final int prime = 31;
        int result = 1;
        result = prime * result + ((end == null) ? 0 : end.hashCode());
        result = prime * result + ((start == null) ? 0 : start.hashCode());
        result = prime * result + ((type == null) ? 0 : type.hashCode());
        return result;
    }

    @Override
    public boolean equals(final Object obj) {
        if (this == obj)
            return true;
        if (obj == null)
            return false;
        if (getClass() != obj.getClass())
            return false;
        final CalendarEvent other = (CalendarEvent) obj;
        if (end == null) {
            if (other.end != null)
                return false;
        } else if (!end.equals(other.end))
            return false;
        if (start == null) {
            if (other.start != null)
                return false;
        } else if (!start.equals(other.start))
            return false;
        if (type == null) {
            if (other.type != null)
                return false;
        } else if (!type.equals(other.type))
            return false;
        
        String metadata=""+this.summary+this.description+this.location+this.assignee;
        String metadata2=""+other.summary+other.description+other.location+other.assignee;
        if(!metadata.equals(metadata2))
            return false;
        
        return true;
    }

    @Override
    public int compareTo(final CalendarEvent o) {
        final int comp = start.compareTo(o.getStart());
        if (comp == 0)
            return end.compareTo(o.getEnd());
        return comp;
    }

    /*
     * (non-Javadoc)
     *
     * @see java.lang.Object#toString()
     */
    @Override
    public String toString() {
        return "CalendarEvent [start=" + start + ", end=" + end + ", type=" + type + "]";
    }

    public String getCaseLawyer() {
        if(this.getCaseDto()!=null)
            return this.getCaseDto().getLawyer();
        return this.caseLawyer==null ? "" : this.caseLawyer;
    }

    /**
     * @param caseLawyer the principal id of the lawyer responsible for the case
     */
    public void setCaseLawyer(String caseLawyer) {
        this.caseLawyer = caseLawyer;
    }

    public String getAssignee() {
        return this.assignee;
    }

    public enum Property {
        SUMMARY, DESCRIPTION, LOCATION, START, END, TYPE, ALLDAY, PRIORITY
    }

    /**
     * @return the caseId
     */
    public String getCaseId() {
        if(this.getCaseDto()!=null)
            return this.getCaseDto().getId();
        return this.caseId==null ? "" : this.caseId;
        
    }

    /**
     * @param caseId the id of the case this event belongs to
     */
    public void setCaseId(String caseId) {
        this.caseId = caseId;
    }

    /**
     * @return the caseNumber
     */
    public String getCaseNumber() {
        if(this.getCaseDto()!=null)
            return this.getCaseDto().getFileNumber();
        return this.caseNumber==null ? "" : this.caseNumber;
        
    }

    /**
     * @param caseNumber the file number of the case this event belongs to
     */
    public void setCaseNumber(String caseNumber) {
        this.caseNumber = caseNumber;
    }

    /**
     * @return the caseName
     */
    public String getCaseName() {
        if(this.getCaseDto()!=null)
            return this.getCaseDto().getName();
        return this.caseName==null ? "" : this.caseName;
    }

    /**
     * @param caseName the short name (Kurzrubrum) of the case this event belongs to
     */
    public void setCaseName(String caseName) {
        this.caseName = caseName;
    }

    /**
     * @return the caseReason
     */
    public String getCaseReason() {
        if(this.getCaseDto()!=null)
            return this.getCaseDto().getReason();
        return this.caseReason==null ? "" : this.caseReason;
    }

    /**
     * @param caseReason the subject (wegen) of the case this event belongs to
     */
    public void setCaseReason(String caseReason) {
        this.caseReason = caseReason;
    }

    /**
     * @return the caseDto
     */
    public ArchiveFileBean getCaseDto() {
        return caseDto;
    }

    /**
     * @param caseDto the caseDto to set
     */
    public void setCaseDto(ArchiveFileBean caseDto) {
        this.caseDto = caseDto;
    }

    /**
     * @param assignee the assignee to set
     */
    public void setAssignee(String assignee) {
        this.assignee = assignee;
    }

    /**
     * @return principal id of the user who created the event, may be null
     */
    public String getCreatedBy() {
        return this.createdBy;
    }

    // names of the documents linked with the entry, empty if there are none
    private java.util.List<String> linkedDocumentNames = new java.util.ArrayList<>();

    /**
     * @return names of the documents linked with the entry, never null
     */
    public java.util.List<String> getLinkedDocumentNames() {
        return linkedDocumentNames;
    }

    /**
     * @param names names of the documents linked with the entry
     */
    public void setLinkedDocumentNames(java.util.List<String> names) {
        this.linkedDocumentNames = names == null ? new java.util.ArrayList<>() : names;
    }

    /**
     * @return true if documents are linked with the entry
     */
    public boolean hasLinkedDocuments() {
        return !this.linkedDocumentNames.isEmpty();
    }

    /**
     * @param createdBy principal id of the user who created the event
     */
    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    /**
     * @return the eventId
     */
    public String getEventId() {
        return eventId;
    }

    /**
     * @param eventId the eventId to set
     */
    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    
}
