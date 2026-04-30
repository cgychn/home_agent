package com.homeagent.backend.dto;

import javax.validation.constraints.NotBlank;

public class ConfirmExecuteRequest {

    @NotBlank
    private String decision;

    public String getDecision() {
        return decision;
    }

    public void setDecision(String decision) {
        this.decision = decision;
    }
}
