package com.homeagent.backend.domain;

public enum TaskStatus {
    PENDING_GENERATE,
    GENERATED,
    WAITING_CONFIRM,
    RUNNING,
    SUCCESS,
    FAILED,
    BLOCKED,
    CANCELED
}
