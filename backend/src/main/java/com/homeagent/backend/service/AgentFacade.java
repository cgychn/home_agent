package com.homeagent.backend.service;

import java.util.ArrayList;
import java.util.List;

public interface AgentFacade {

    AgentCommandResult generateCommand(String message);

    String explainResult(String message, String command, String stdout, String stderr, Integer exitCode);

    class AgentCommandResult {
        private List<AgentCommandItem> commands = new ArrayList<AgentCommandItem>();

        public List<AgentCommandItem> getCommands() {
            return commands;
        }

        public void setCommands(List<AgentCommandItem> commands) {
            this.commands = commands;
        }
    }

    class AgentCommandItem {
        private String command;
        private String explain;
        private int timeoutSeconds;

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

        public int getTimeoutSeconds() {
            return timeoutSeconds;
        }

        public void setTimeoutSeconds(int timeoutSeconds) {
            this.timeoutSeconds = timeoutSeconds;
        }
    }
}
