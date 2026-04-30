package com.homeagent.backend.domain;

public enum ConfirmPolicy {
    ALWAYS_PROMPT,
    SKIP_LOW_RISK,
    FORCE_PROMPT_DANGEROUS,
    BLOCKED
}
