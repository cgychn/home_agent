package com.homeagent.backend.service;

import com.homeagent.backend.model.ServerInfo;
import org.springframework.stereotype.Component;

@Component
public class MockSshExecutor implements SshExecutor {

    @Override
    public ExecutionResult execute(ServerInfo serverInfo, String command, int timeoutSeconds) {
        ExecutionResult result = new ExecutionResult();
        result.setSuccess(true);
        result.setExitCode(0);
        result.setTruncated(false);

        if (command.contains("8003")) {
            result.setStdout("LISTEN 0 128 *:8003 users:(('java',pid=1234,fd=23))");
            result.setStderr("");
            return result;
        }
        if (command.contains("nvidia-smi")) {
            result.setStdout("GPU 0 8192MiB / 24576MiB");
            result.setStderr("");
            return result;
        }
        if (command.startsWith("rm ")) {
            result.setStdout("");
            result.setStderr("");
            return result;
        }
        if (command.startsWith("tail ")) {
            result.setStdout("Apr 24 11:00:01 server app started");
            result.setStderr("");
            return result;
        }

        result.setStdout("mock execution on " + serverInfo.getHost() + ": " + command);
        result.setStderr("");
        return result;
    }
}
