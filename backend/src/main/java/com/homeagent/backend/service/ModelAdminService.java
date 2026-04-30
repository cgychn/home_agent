package com.homeagent.backend.service;

import com.homeagent.backend.domain.ModelType;
import com.homeagent.backend.dto.CreateModelProviderRequest;
import com.homeagent.backend.dto.CreateModelRequest;
import com.homeagent.backend.dto.UpdateModelProviderRequest;
import com.homeagent.backend.dto.UpdateModelRequest;
import com.homeagent.backend.model.AiModel;
import com.homeagent.backend.model.ModelCatalog;
import com.homeagent.backend.model.ModelProvider;
import com.homeagent.backend.repository.AiModelRepository;
import com.homeagent.backend.repository.ModelProviderRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ModelAdminService {

    private final ModelProviderRepository modelProviderRepository;
    private final AiModelRepository aiModelRepository;

    public ModelAdminService(ModelProviderRepository modelProviderRepository,
                             AiModelRepository aiModelRepository) {
        this.modelProviderRepository = modelProviderRepository;
        this.aiModelRepository = aiModelRepository;
    }

    @Transactional
    public ModelProvider createProvider(CreateModelProviderRequest request) {
        Long providerId = modelProviderRepository.insert(
                request.getName(), request.getType(), request.getCode(), request.getBaseUrl(), request.getApiKey(), request.getRemark());
        return getRequiredProvider(providerId);
    }

    public List<ModelProvider> listProviders() {
        List<ModelProvider> providers = modelProviderRepository.findAll();
        Map<Long, ModelProvider> providerMap = new LinkedHashMap<Long, ModelProvider>();
        for (ModelProvider provider : providers) {
            providerMap.put(provider.getId(), provider);
        }
        for (AiModel model : listModels()) {
            ModelProvider provider = providerMap.get(model.getProviderId());
            if (provider != null) {
                provider.getModels().add(model);
            }
        }
        return providers;
    }

    public ModelProvider getRequiredProvider(Long providerId) {
        ModelProvider provider = modelProviderRepository.findById(providerId);
        if (provider == null) {
            throw new IllegalArgumentException("模型提供商不存在: " + providerId);
        }
        return provider;
    }

    @Transactional
    public AiModel createModel(Long providerId, CreateModelRequest request) {
        ModelProvider provider = getRequiredProvider(providerId);
        boolean enabled = Boolean.TRUE.equals(request.getEnabled());
        if (enabled) {
            disableActiveByType(request.getType());
        }

        try {
            Long modelId = aiModelRepository.insert(
                    provider.getId(), request.getName(), request.getModelKey(), request.getType(), enabled,
                    request.getExtraParams(), request.getRemark());
            return getRequiredModel(modelId);
        } catch (DataIntegrityViolationException ex) {
            throw new IllegalArgumentException("同一提供商下模型标识不能重复，且同类型只能启用一个模型");
        }
    }

    @Transactional
    public ModelProvider updateProvider(Long providerId, UpdateModelProviderRequest request) {
        getRequiredProvider(providerId);
        modelProviderRepository.update(
                providerId, request.getName(), request.getType(), request.getCode(), request.getBaseUrl(), request.getApiKey(), request.getRemark());
        return getRequiredProvider(providerId);
    }

    @Transactional
    public AiModel updateModel(Long modelId, UpdateModelRequest request) {
        getRequiredModel(modelId);
        boolean enabled = Boolean.TRUE.equals(request.getEnabled());
        if (enabled) {
            disableActiveByType(request.getType());
        }
        try {
            aiModelRepository.update(modelId, request.getName(), request.getModelKey(), request.getType(), enabled,
                    request.getExtraParams(), request.getRemark());
        } catch (DataIntegrityViolationException ex) {
            throw new IllegalArgumentException("同一提供商下模型标识不能重复，且同类型只能启用一个模型");
        }
        return getRequiredModel(modelId);
    }

    @Transactional
    public AiModel enableModel(Long modelId) {
        AiModel model = getRequiredModel(modelId);
        disableActiveByType(model.getType());
        aiModelRepository.enable(modelId);
        return getRequiredModel(modelId);
    }

    @Transactional
    public AiModel disableModel(Long modelId) {
        getRequiredModel(modelId);
        aiModelRepository.disable(modelId);
        return getRequiredModel(modelId);
    }

    @Transactional
    public void deleteProvider(Long providerId) {
        getRequiredProvider(providerId);
        modelProviderRepository.delete(providerId);
    }

    @Transactional
    public void deleteModel(Long modelId) {
        getRequiredModel(modelId);
        aiModelRepository.delete(modelId);
    }

    public ModelCatalog getCatalog() {
        ModelCatalog catalog = new ModelCatalog();
        catalog.setProviders(listProviders());
        catalog.setActiveModels(buildActiveModels());
        return catalog;
    }

    public List<AiModel> listModels() {
        return aiModelRepository.findAll();
    }

    public AiModel getRequiredModel(Long modelId) {
        AiModel model = aiModelRepository.findById(modelId);
        if (model == null) {
            throw new IllegalArgumentException("模型不存在: " + modelId);
        }
        return model;
    }

    public AiModel getRequiredActiveModel(ModelType type) {
        AiModel model = aiModelRepository.findEnabledByType(type);
        if (model == null) {
            throw new IllegalArgumentException("未配置启用的" + type.name() + "模型");
        }
        return model;
    }

    private void disableActiveByType(ModelType type) {
        aiModelRepository.disableByType(type);
    }

    private Map<ModelType, AiModel> buildActiveModels() {
        Map<ModelType, AiModel> activeModels = new EnumMap<ModelType, AiModel>(ModelType.class);
        for (ModelType modelType : ModelType.values()) {
            activeModels.put(modelType, null);
        }
        for (AiModel model : listModels()) {
            if (model.isEnabled()) {
                activeModels.put(model.getType(), model);
            }
        }
        return activeModels;
    }
}
