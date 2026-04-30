package com.homeagent.backend.service;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class RuleBasedAgentFacade implements AgentFacade {

    @Override
    public AgentCommandResult generateCommand(String message) {
        String normalized = message == null ? "" : message.toLowerCase();
        AgentCommandResult result = new AgentCommandResult();
        List<AgentCommandItem> items = new ArrayList<AgentCommandItem>();
        AgentCommandItem item = new AgentCommandItem();
        item.setTimeoutSeconds(10);

        if (normalized.contains("端口") && normalized.contains("8003")) {
            item.setCommand("ss -lntp | grep ':8003'");
            item.setExplain("查看 8003 端口当前被哪个进程监听");
        } else if (normalized.contains("显存") || normalized.contains("gpu")) {
            item.setCommand("nvidia-smi");
            item.setExplain("查看 GPU 显存占用");
        } else if (normalized.contains("删除")) {
            item.setCommand("rm -f /tmp/test.log");
            item.setExplain("删除临时日志文件");
        } else if (normalized.contains("日志")) {
            item.setCommand("tail -n 100 /var/log/messages");
            item.setExplain("查看最近 100 行系统日志");
        } else {
            item.setCommand("echo 'command generation fallback'");
            item.setExplain("默认回退命令，表示未命中特定意图");
        }

        items.add(item);
        result.setCommands(items);
        return result;
    }

    @Override
    public String explainResult(String message, String command, String stdout, String stderr, Integer exitCode) {
        if (exitCode != null && exitCode == 0) {
            if (stdout != null && !stdout.trim().isEmpty()) {
                return "命令执行成功，已返回可读结果。";
            }
            return "命令执行成功，但没有输出内容。";
        }
        return "命令执行失败，请检查 stderr 或连接状态。";
    }
}
