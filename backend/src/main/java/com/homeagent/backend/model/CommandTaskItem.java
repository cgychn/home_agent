package com.homeagent.backend.model;

import com.homeagent.backend.domain.RiskLevel;
import com.homeagent.backend.domain.TaskStatus;
import com.homeagent.backend.domain.UserDecision;

public class CommandTaskItem {

    private Long id;
    private Long serverId;
    private String serverName;
    private String host;
    private String command;
    private String explain;
    private RiskLevel riskLevel;
    private String riskReason;
    private boolean needConfirm;
    private Integer timeoutSeconds;
    private UserDecision userDecision;
    private TaskStatus status;
    private String stdout;
    private String stderr;
    private Integer exitCode;
    private boolean truncated;
    private String resultExplain;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getServerId() {
        return serverId;
    }

    public void setServerId(Long serverId) {
        this.serverId = serverId;
    }

    public String getServerName() {
        return serverName;
    }

    public void setServerName(String serverName) {
        this.serverName = serverName;
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public String getCommand() {
        return command;
    }

    public void setCommand(String command) {
        this.command = command;
    }

    public String getExplain() {
        return explain;
    }

    public void setExplain(String explain) {
        this.explain = explain;
    }

    public RiskLevel getRiskLevel() {
        return riskLevel;
    }

    public void setRiskLevel(RiskLevel riskLevel) {
        this.riskLevel = riskLevel;
    }

    public String getRiskReason() {
        return riskReason;
    }

    public void setRiskReason(String riskReason) {
        this.riskReason = riskReason;
    }

    public boolean isNeedConfirm() {
        return needConfirm;
    }

    public void setNeedConfirm(boolean needConfirm) {
        this.needConfirm = needConfirm;
    }

    public Integer getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public void setTimeoutSeconds(Integer timeoutSeconds) {
        this.timeoutSeconds = timeoutSeconds;
    }

    public UserDecision getUserDecision() {
        return userDecision;
    }

    public void setUserDecision(UserDecision userDecision) {
        this.userDecision = userDecision;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public void setStatus(TaskStatus status) {
        this.status = status;
    }

    public String getStdout() {
        return stdout;
    }

    public void setStdout(String stdout) {
        this.stdout = stdout;
    }

    public String getStderr() {
        return stderr;
    }

    public void setStderr(String stderr) {
        this.stderr = stderr;
    }

    public Integer getExitCode() {
        return exitCode;
    }

    public void setExitCode(Integer exitCode) {
        this.exitCode = exitCode;
    }

    public boolean isTruncated() {
        return truncated;
    }

    public void setTruncated(boolean truncated) {
        this.truncated = truncated;
    }

    public String getResultExplain() {
        return resultExplain;
    }

    public void setResultExplain(String resultExplain) {
        this.resultExplain = resultExplain;
    }
}
