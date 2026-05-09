package com.homeagent.backend.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.List;

public class CreateServerRequest {

    @NotBlank
    private String name;

    @NotBlank
    private String host;

    @NotNull
    private Integer sshPort;

    @NotBlank
    private String sshUser;

    @NotBlank
    private String authType;

    private String agentServiceAuthToken;
    private List<String> tags = new ArrayList<String>();
    private String remark;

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
}
