/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package com.jdimension.jlawyer.ai;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 *
 * @author jens
 */
public class AiCapability implements Serializable {
    
    private static final long serialVersionUID = 1L;
    
    public static final String REQUESTTYPE_TRANSCRIBE="transcribe";
    public static final String REQUESTTYPE_TRANSLATE="translate";
    public static final String REQUESTTYPE_SUMMARIZE="summarize";
    public static final String REQUESTTYPE_EXPLAIN="explain";
    public static final String REQUESTTYPE_CHAT="chat";
    public static final String REQUESTTYPE_VISION="vision";
    public static final String REQUESTTYPE_GENERATE="generate";
    public static final String REQUESTTYPE_EXTRACT="extract";
    
    public static final String USAGETYPE_INTERACTIVE="interactive";
    public static final String USAGETYPE_AUTOMATED="automated";
    // only offered through dedicated entry points (e.g. the help button), never in the general Ingo menus
    public static final String USAGETYPE_SUPPORT="support";
    
    public static final String INPUTTYPE_STRING="STRING";
    public static final String INPUTTYPE_FILE="FILE";
    public static final String INPUTTYPE_NONE="NONE";
    
    private String name;
    private String description;
    private String requestType;
    private String usageTypes;
    private String modelType;
    private boolean async=false;
    private boolean customPrompts=false;

    private String actionId;
    private boolean asyncRecommended=false;
    private String modelRef;
    
    private String configurationValues;
    private String systemPrompt;
    private String subMenu;
    private boolean anonymize=false;
    private boolean loadToolsOnDemand=false;

    private Prompt defaultPrompt=null;

    private List<Configuration> configurations=new ArrayList<>();
    
    private List<Parameter> parameters=new ArrayList<>();
    
    private List<Input> input=new ArrayList<>();
    
    private List<Output> output=new ArrayList<>();

    private static final List<String> capabilities=new ArrayList<>();
    
    static {
        capabilities.add(REQUESTTYPE_CHAT);
        capabilities.add(REQUESTTYPE_EXPLAIN);
        capabilities.add(REQUESTTYPE_EXTRACT);
        capabilities.add(REQUESTTYPE_GENERATE);
        capabilities.add(REQUESTTYPE_SUMMARIZE);
        capabilities.add(REQUESTTYPE_TRANSCRIBE);
        capabilities.add(REQUESTTYPE_TRANSLATE);
        capabilities.add(REQUESTTYPE_VISION);
        
    }
    
    public static List<String> capabilities() {
        return capabilities;
    }

    @Override
    public Object clone() throws CloneNotSupportedException {
        AiCapability clone=new AiCapability();
        clone.async=async;
        clone.customPrompts=customPrompts;
        clone.defaultPrompt=defaultPrompt;
        clone.description=description;
        clone.input=input;
        clone.modelType=modelType;
        clone.name=name;
        clone.output=output;
        clone.parameters=parameters;
        clone.requestType=requestType;
        clone.actionId=actionId;
        clone.asyncRecommended=asyncRecommended;
        clone.modelRef=modelRef;
        clone.configurationValues=configurationValues;
        clone.systemPrompt=systemPrompt;
        clone.subMenu=subMenu;
        clone.anonymize=anonymize;
        clone.loadToolsOnDemand=loadToolsOnDemand;
        return clone;
    }
    
    /**
     * @return the name
     */
    public String getName() {
        return name;
    }

    /**
     * @param name the name to set
     */
    public void setName(String name) {
        this.name = name;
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
    public void setDescription(String description) {
        this.description = description;
    }

    /**
     * @return the requestType
     */
    public String getRequestType() {
        return requestType;
    }

    /**
     * @param requestType the requestType to set
     */
    public void setRequestType(String requestType) {
        this.requestType = requestType;
    }

    /**
     * @return the modelType
     */
    public String getModelType() {
        return modelType;
    }

    /**
     * @param modelType the modelType to set
     */
    public void setModelType(String modelType) {
        this.modelType = modelType;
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
     * @return the defaultPrompt
     */
    public Prompt getDefaultPrompt() {
        return defaultPrompt;
    }

    /**
     * @param defaultPrompt the defaultPrompt to set
     */
    public void setDefaultPrompt(Prompt defaultPrompt) {
        this.defaultPrompt = defaultPrompt;
    }

    /**
     * @return the parameters
     */
    public List<Parameter> getParameters() {
        return parameters;
    }
    
    public boolean hasParameters() {
        return parameters!=null && !parameters.isEmpty();
    }

    /**
     * @param parameters the parameters to set
     */
    public void setParameters(List<Parameter> parameters) {
        this.parameters = parameters;
    }

    /**
     * @return the input
     */
    public List<Input> getInput() {
        return input;
    }

    /**
     * @param input the input to set
     */
    public void setInput(List<Input> input) {
        this.input = input;
    }

    /**
     * @return the output
     */
    public List<Output> getOutput() {
        return output;
    }

    /**
     * @param output the output to set
     */
    public void setOutput(List<Output> output) {
        this.output = output;
    }

    /**
     * @return the customPrompts
     */
    public boolean isCustomPrompts() {
        return customPrompts;
    }

    /**
     * @param customPrompts the customPrompts to set
     */
    public void setCustomPrompts(boolean customPrompts) {
        this.customPrompts = customPrompts;
    }

    /**
     * @return the configurations
     */
    public List<Configuration> getConfigurations() {
        return configurations;
    }

    /**
     * @param configurations the configurations to set
     */
    public void setConfigurations(List<Configuration> configurations) {
        this.configurations = configurations;
    }

    /**
     * @return the usageTypes
     */
    public String getUsageTypes() {
        return usageTypes;
    }

    /**
     * @param usageTypes the usageTypes to set
     */
    public void setUsageTypes(String usageTypes) {
        this.usageTypes = usageTypes;
    }

    /**
     * @return the actionId
     */
    public String getActionId() {
        return actionId;
    }

    /**
     * @param actionId the actionId to set
     */
    public void setActionId(String actionId) {
        this.actionId = actionId;
    }

    /**
     * @return the asyncRecommended
     */
    public boolean isAsyncRecommended() {
        return asyncRecommended;
    }

    /**
     * @param asyncRecommended the asyncRecommended to set
     */
    public void setAsyncRecommended(boolean asyncRecommended) {
        this.asyncRecommended = asyncRecommended;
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
     * @return the configurationValues
     */
    public String getConfigurationValues() {
        return configurationValues;
    }

    /**
     * @param configurationValues the configurationValues to set
     */
    public void setConfigurationValues(String configurationValues) {
        this.configurationValues = configurationValues;
    }

    /**
     * @return the systemPrompt
     */
    public String getSystemPrompt() {
        return systemPrompt;
    }

    /**
     * @param systemPrompt the systemPrompt to set
     */
    public void setSystemPrompt(String systemPrompt) {
        this.systemPrompt = systemPrompt;
    }

    /**
     * @return the submenu label this entry is shown in, or null for the top level. Only set
     * for entries derived from a custom prompt; multiple submenus are separated by semicolons.
     */
    public String getSubMenu() {
        return subMenu;
    }

    /**
     * @param subMenu the subMenu to set
     */
    public void setSubMenu(String subMenu) {
        this.subMenu = subMenu;
    }

    /**
     * @return true if personal data is to be anonymized before a request of this capability is
     * sent to the AI provider. Only set for entries derived from a custom prompt.
     */
    public boolean isAnonymize() {
        return anonymize;
    }

    /**
     * @param anonymize the anonymize to set
     */
    public void setAnonymize(boolean anonymize) {
        this.anonymize = anonymize;
    }

    /**
     * @return true if a chat of this capability sends only the core AI tools and lets the model
     * load further tool groups on demand. Only set for entries derived from a custom prompt.
     */
    public boolean isLoadToolsOnDemand() {
        return loadToolsOnDemand;
    }

    /**
     * @param loadToolsOnDemand whether a chat of this capability loads AI tool groups on demand
     */
    public void setLoadToolsOnDemand(boolean loadToolsOnDemand) {
        this.loadToolsOnDemand = loadToolsOnDemand;
    }

    /**
     * Returns true if this capability takes file inputs (audio, images, PDF documents). File
     * inputs cannot be anonymized.
     * @return true if one of the inputs is of type FILE
     */
    public boolean hasFileInput() {
        if (input == null) {
            return false;
        }
        for (Input i : input) {
            if (i != null && i.getId() != null && i.getId().contains(INPUTTYPE_FILE)) {
                return true;
            }
        }
        return false;
    }

}
