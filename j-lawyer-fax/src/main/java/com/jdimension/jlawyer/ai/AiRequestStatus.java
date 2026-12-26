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
public class AiRequestStatus implements Serializable {
    
    private static final long serialVersionUID = 1L;
    
    private String requestId;
    private String status;
    private String statusDetails="";
    private boolean async=false;
    private AiResponse response=null;
    private int httpStatus=0;

    /**
     * @return the requestId
     */
    public String getRequestId() {
        return requestId;
    }

    /**
     * @param requestId the requestId to set
     */
    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    /**
     * @return the status
     */
    public String getStatus() {
        return status;
    }

    /**
     * @param status the status to set
     */
    public void setStatus(String status) {
        this.status = status;
    }

    /**
     * @return the statusDetails
     */
    public String getStatusDetails() {
        return statusDetails;
    }

    /**
     * @param statusDetails the statusDetails to set
     */
    public void setStatusDetails(String statusDetails) {
        this.statusDetails = statusDetails;
    }

    /**
     * @return the response
     */
    public AiResponse getResponse() {
        return response;
    }

    /**
     * @param response the response to set
     */
    public void setResponse(AiResponse response) {
        this.response = response;
    }

    /**
     * @return the async
     */
    public boolean isAsync() {
        return async;
    }

    /**
     * @param async the async to set
     */
    public void setAsync(boolean async) {
        this.async = async;
    }

    /**
     * Returns true if the request status indicates an error (status is "ERROR" or "FAILED").
     * @return true if the request has failed
     */
    public boolean isError() {
        return status != null && (status.equalsIgnoreCase("error") || status.equalsIgnoreCase("failed"));
    }

    /**
     * @return the HTTP status code of a failed submission, or 0 if unknown / not applicable
     */
    public int getHttpStatus() {
        return httpStatus;
    }

    /**
     * @param httpStatus the HTTP status code to set
     */
    public void setHttpStatus(int httpStatus) {
        this.httpStatus = httpStatus;
    }

}
