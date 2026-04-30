package com.homeagent.backend.service;

import com.homeagent.backend.model.ServerInfo;

public interface SshExecutor {

    ExecutionResult execute(ServerInfo serverInfo, String command, int timeoutSeconds);

    class ExecutionResult {
        private boolean success;
        private String stdout;
        private String stderr;
        private Integer exitCode;
        private boolean truncated;

        public boolean isSuccess() {
            return success;
        }

        public void setSuccess(boolean success) {
            this.success = success;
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
    }
}
