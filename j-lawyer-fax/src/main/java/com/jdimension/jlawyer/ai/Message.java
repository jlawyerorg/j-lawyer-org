/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package com.jdimension.jlawyer.ai;

import java.io.Serializable;

/**
 *
 * @author jens
 */
public class Message implements Serializable {
    
    private static final long serialVersionUID = 1L;
    
    public static final String ROLE_USER="user";
    public static final String ROLE_ASSISTANT="assistant";
    public static final String ROLE_SYSTEM="system";
    public static final String ROLE_TOOL="tool";
    
    private String content=null;
    private String role=ROLE_USER;
    private String toolCallId=null;
    private String toolName=null;
    private String modelRef=null;
    // author of a stored chat message; j-lawyer only, never sent to the AI backend
    private String principalId=null;

    public Message() {
    }

    /**
     * @return the content
     */
    public String getContent() {
        return content;
    }

    /**
     * @param content the content to set
     */
    public void setContent(String content) {
        this.content = content;
    }

    /**
     * @return the role
     */
    public String getRole() {
        return role;
    }

    /**
     * @param role the role to set
     */
    public void setRole(String role) {
        this.role = role;
    }

    /**
     * @return the toolCallId
     */
    public String getToolCallId() {
        return toolCallId;
    }

    /**
     * @param toolCallId the toolCallId to set
     */
    public void setToolCallId(String toolCallId) {
        this.toolCallId = toolCallId;
    }

    /**
     * @return the toolName
     */
    public String getToolName() {
        return toolName;
    }

    /**
     * @param toolName the toolName to set
     */
    public void setToolName(String toolName) {
        this.toolName = toolName;
    }

    /**
     * @return the modelRef
     */
    public String getModelRef() {
        return modelRef;
    }

    /**
     * @param modelRef the modelRef to set
     */
    public void setModelRef(String modelRef) {
        this.modelRef = modelRef;
    }


    /**
     * @return principal id of the user whose request produced this message, as stored with a chat;
     * null for messages that are not stored yet. Not sent to the AI backend.
     */
    public String getPrincipalId() {
        return principalId;
    }

    /**
     * @param principalId principal id of the user whose request produced this message
     */
    public void setPrincipalId(String principalId) {
        this.principalId = principalId;
    }

}
