package com.homeagent.backend.dto;

import javax.validation.constraints.NotBlank;

public class McpConfirmRequest {

    @NotBlank
    private String confirmationId;

    private boolean approved;

    public String getConfirmationId() {
        return confirmationId;
    }

    public void setConfirmationId(String confirmationId) {
        this.confirmationId = confirmationId;
    }

    public boolean isApproved() {
        return approved;
    }

    public void setApproved(boolean approved) {
        this.approved = approved;
    }
}
