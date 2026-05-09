package com.homeagent.backend.model;

import java.util.ArrayList;
import java.util.List;

public class ServerInfo {

    private Long id;
    private String name;
    private String host;
    private Integer sshPort;
    private String sshUser;
    private String authType;
    private String agentServiceAuthToken;
    private List<String> tags = new ArrayList<String>();
    private String remark;
    private String agentServiceStatus;
    private String agentServiceEndpoint;
    private String agentServiceLastError;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public Integer getSshPort() {
        return sshPort;
    }

    public void setSshPort(Integer sshPort) {
        this.sshPort = sshPort;
    }

    public String getSshUser() {
        return sshUser;
    }

    public void setSshUser(String sshUser) {
        this.sshUser = sshUser;
    }

    public String getAuthType() {
        return authType;
    }

    public void setAuthType(String authType) {
        this.authType = authType;
    }

    public String getAgentServiceAuthToken() {
        return agentServiceAuthToken;
    }

    public void setAgentServiceAuthToken(String agentServiceAuthToken) {
        this.agentServiceAuthToken = agentServiceAuthToken;
    }

    public List<String> getTags() {
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = tags;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }

    public String getAgentServiceStatus() {
        return agentServiceStatus;
    }

    public void setAgentServiceStatus(String agentServiceStatus) {
        this.agentServiceStatus = agentServiceStatus;
    }

    public String getAgentServiceEndpoint() {
        return agentServiceEndpoint;
    }

    public void setAgentServiceEndpoint(String agentServiceEndpoint) {
        this.agentServiceEndpoint = agentServiceEndpoint;
    }

    public String getAgentServiceLastError() {
        return agentServiceLastError;
    }

    public void setAgentServiceLastError(String agentServiceLastError) {
        this.agentServiceLastError = agentServiceLastError;
    }
}
