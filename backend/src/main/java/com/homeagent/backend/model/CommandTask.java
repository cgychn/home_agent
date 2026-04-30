package com.homeagent.backend.model;

import com.homeagent.backend.domain.ConfirmPolicy;
import com.homeagent.backend.domain.RiskLevel;
import com.homeagent.backend.domain.TaskStatus;
import com.homeagent.backend.domain.UserDecision;

import java.util.ArrayList;
import java.util.List;

public class CommandTask {

    private Long id;
    private String sessionId;
    private String userRequest;
    private TaskStatus status;
    private RiskLevel maxRiskLevel;
    private boolean needConfirm;
    private ConfirmPolicy confirmPolicy;
    private UserDecision userDecision;
    private List<CommandTaskItem> items = new ArrayList<CommandTaskItem>();

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getUserRequest() {
        return userRequest;
    }

    public void setUserRequest(String userRequest) {
        this.userRequest = userRequest;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public void setStatus(TaskStatus status) {
        this.status = status;
    }

    public RiskLevel getMaxRiskLevel() {
        return maxRiskLevel;
    }

    public void setMaxRiskLevel(RiskLevel maxRiskLevel) {
        this.maxRiskLevel = maxRiskLevel;
    }

    public boolean isNeedConfirm() {
        return needConfirm;
    }

    public void setNeedConfirm(boolean needConfirm) {
        this.needConfirm = needConfirm;
    }

    public ConfirmPolicy getConfirmPolicy() {
        return confirmPolicy;
    }

    public void setConfirmPolicy(ConfirmPolicy confirmPolicy) {
        this.confirmPolicy = confirmPolicy;
    }

    public UserDecision getUserDecision() {
        return userDecision;
    }

    public void setUserDecision(UserDecision userDecision) {
        this.userDecision = userDecision;
    }

    public List<CommandTaskItem> getItems() {
        return items;
    }

    public void setItems(List<CommandTaskItem> items) {
        this.items = items;
    }
}
