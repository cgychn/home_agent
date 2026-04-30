package com.homeagent.backend.model;

import com.homeagent.backend.domain.ModelType;

import java.util.List;
import java.util.Map;

public class ModelCatalog {

    private List<ModelProvider> providers;
    private Map<ModelType, AiModel> activeModels;

    public List<ModelProvider> getProviders() {
        return providers;
    }

    public void setProviders(List<ModelProvider> providers) {
        this.providers = providers;
    }

    public Map<ModelType, AiModel> getActiveModels() {
        return activeModels;
    }

    public void setActiveModels(Map<ModelType, AiModel> activeModels) {
        this.activeModels = activeModels;
    }
}
