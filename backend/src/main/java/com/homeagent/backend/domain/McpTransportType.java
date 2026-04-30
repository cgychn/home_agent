package com.homeagent.backend.domain;

public enum McpTransportType {
    STDIO,
    SSE,
    STREAMABLE_HTTP,
    HTTP;

    public static McpTransportType fromValue(String value) {
        if (value == null) {
            return null;
        }
        return McpTransportType.valueOf(value.trim().toUpperCase().replace('-', '_'));
    }

    public String toValue() {
        return name().toLowerCase();
    }

    @Override
    public String toString() {
        return toValue();
    }
}
