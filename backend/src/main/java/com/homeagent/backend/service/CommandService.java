package com.homeagent.backend.service;

import com.homeagent.backend.domain.ConfirmPolicy;
import com.homeagent.backend.domain.RiskLevel;
import com.homeagent.backend.domain.TaskStatus;
import com.homeagent.backend.domain.UserDecision;
import com.homeagent.backend.dto.ConfirmExecuteRequest;
import com.homeagent.backend.dto.GenerateCommandRequest;
import com.homeagent.backend.model.CommandTask;
import com.homeagent.backend.model.CommandTaskItem;
import com.homeagent.backend.model.ServerInfo;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class CommandService {

    private final AtomicLong taskIdGenerator = new AtomicLong(10001);
    private final AtomicLong taskItemIdGenerator = new AtomicLong(20001);
    private final Map<Long, CommandTask> tasks = new LinkedHashMap<Long, CommandTask>();
    private final Map<String, ConfirmPolicy> sessionPolicies = new LinkedHashMap<String, ConfirmPolicy>();

    private final ServerService serverService;
    private final AgentFacade agentFacade;
    private final CommandRiskService commandRiskService;
    private final SshExecutor sshExecutor;

    public CommandService(ServerService serverService,
                          AgentFacade agentFacade,
                          CommandRiskService commandRiskService,
                          SshExecutor sshExecutor) {
        this.serverService = serverService;
        this.agentFacade = agentFacade;
        this.commandRiskService = commandRiskService;
        this.sshExecutor = sshExecutor;
    }

    public CommandTask generate(GenerateCommandRequest request) {
        List<ServerInfo> servers = serverService.getRequired(request.getServerIds());
        AgentFacade.AgentCommandResult agentResult = agentFacade.generateCommand(request.getMessage());

        if (agentResult.getCommands().isEmpty()) {
            throw new IllegalStateException("Agent 未返回可执行命令");
        }

        CommandTask task = new CommandTask();
        task.setId(taskIdGenerator.getAndIncrement());
        task.setSessionId(request.getSessionId());
        task.setUserRequest(request.getMessage());
        task.setStatus(TaskStatus.PENDING_GENERATE);
        task.setConfirmPolicy(getSessionPolicy(request.getSessionId()));

        List<CommandTaskItem> items = new ArrayList<CommandTaskItem>();
        RiskLevel maxRisk = RiskLevel.L0;
        boolean blocked = false;

        for (ServerInfo server : servers) {
            AgentFacade.AgentCommandItem generated = agentResult.getCommands().get(0);
            RiskCheckResult risk = commandRiskService.check(generated.getCommand());
            CommandTaskItem item = new CommandTaskItem();
            item.setId(taskItemIdGenerator.getAndIncrement());
            item.setServerId(server.getId());
            item.setServerName(server.getName());
            item.setHost(server.getHost());
            item.setCommand(generated.getCommand());
            item.setExplain(generated.getExplain());
            item.setRiskLevel(risk.getRiskLevel());
            item.setRiskReason(risk.getRiskReason());
            item.setNeedConfirm(true);
            item.setTimeoutSeconds(generated.getTimeoutSeconds());
            item.setStatus(risk.isBlocked() ? TaskStatus.BLOCKED : TaskStatus.WAITING_CONFIRM);
            items.add(item);

            if (risk.getRiskLevel().ordinal() > maxRisk.ordinal()) {
                maxRisk = risk.getRiskLevel();
            }
            if (risk.isBlocked()) {
                blocked = true;
            }
        }

        task.setItems(items);
        task.setMaxRiskLevel(maxRisk);
        task.setNeedConfirm(true);
        task.setStatus(blocked ? TaskStatus.BLOCKED : TaskStatus.WAITING_CONFIRM);
        task.setConfirmPolicy(blocked ? ConfirmPolicy.BLOCKED : getEffectivePolicy(request.getSessionId(), maxRisk));

        tasks.put(task.getId(), task);
        return task;
    }

    public CommandTask confirmAndExecute(Long taskId, ConfirmExecuteRequest request) {
        CommandTask task = getTask(taskId);
        UserDecision decision = UserDecision.valueOf(request.getDecision().toUpperCase());

        if (task.getStatus() == TaskStatus.BLOCKED) {
            return task;
        }
        if (task.getStatus() != TaskStatus.WAITING_CONFIRM) {
            throw new IllegalStateException("当前任务状态不允许确认执行: " + task.getStatus());
        }

        task.setUserDecision(decision);
        if (decision == UserDecision.REJECT) {
            task.setStatus(TaskStatus.CANCELED);
            for (CommandTaskItem item : task.getItems()) {
                item.setUserDecision(decision);
                item.setStatus(TaskStatus.CANCELED);
            }
            return task;
        }

        if (decision == UserDecision.EXECUTE_AND_SKIP_SESSION && task.getMaxRiskLevel().ordinal() <= RiskLevel.L2.ordinal()) {
            sessionPolicies.put(task.getSessionId(), ConfirmPolicy.SKIP_LOW_RISK);
            task.setConfirmPolicy(ConfirmPolicy.SKIP_LOW_RISK);
        }

        task.setStatus(TaskStatus.RUNNING);
        boolean anyFailed = false;

        for (CommandTaskItem item : task.getItems()) {
            item.setUserDecision(decision);
            item.setStatus(TaskStatus.RUNNING);

            RiskCheckResult risk = commandRiskService.check(item.getCommand());
            if (risk.isBlocked()) {
                item.setStatus(TaskStatus.BLOCKED);
                item.setRiskLevel(risk.getRiskLevel());
                item.setRiskReason(risk.getRiskReason());
                anyFailed = true;
                continue;
            }

            ServerInfo server = serverService.getRequired(item.getServerId());
            SshExecutor.ExecutionResult executionResult = sshExecutor.execute(server, item.getCommand(), item.getTimeoutSeconds());
            item.setStdout(executionResult.getStdout());
            item.setStderr(executionResult.getStderr());
            item.setExitCode(executionResult.getExitCode());
            item.setTruncated(executionResult.isTruncated());
            item.setResultExplain(agentFacade.explainResult(task.getUserRequest(), item.getCommand(), item.getStdout(), item.getStderr(), item.getExitCode()));
            item.setStatus(executionResult.isSuccess() ? TaskStatus.SUCCESS : TaskStatus.FAILED);
            if (!executionResult.isSuccess()) {
                anyFailed = true;
            }
        }

        task.setStatus(anyFailed ? TaskStatus.FAILED : TaskStatus.SUCCESS);
        return task;
    }

    public CommandTask getTask(Long taskId) {
        CommandTask task = tasks.get(taskId);
        if (task == null) {
            throw new IllegalArgumentException("任务不存在: " + taskId);
        }
        return task;
    }

    private ConfirmPolicy getSessionPolicy(String sessionId) {
        ConfirmPolicy policy = sessionPolicies.get(sessionId);
        return policy == null ? ConfirmPolicy.ALWAYS_PROMPT : policy;
    }

    private ConfirmPolicy getEffectivePolicy(String sessionId, RiskLevel riskLevel) {
        ConfirmPolicy base = getSessionPolicy(sessionId);
        if (riskLevel == RiskLevel.L4_BLOCKED) {
            return ConfirmPolicy.BLOCKED;
        }
        if (riskLevel == RiskLevel.L3) {
            return ConfirmPolicy.FORCE_PROMPT_DANGEROUS;
        }
        return base;
    }
}
