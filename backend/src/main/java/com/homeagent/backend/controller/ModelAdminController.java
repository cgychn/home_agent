package com.homeagent.backend.controller;

import com.homeagent.backend.api.ApiResponse;
import com.homeagent.backend.dto.CreateModelProviderRequest;
import com.homeagent.backend.dto.CreateModelRequest;
import com.homeagent.backend.dto.UpdateModelProviderRequest;
import com.homeagent.backend.dto.UpdateModelRequest;
import com.homeagent.backend.model.AiModel;
import com.homeagent.backend.model.ModelCatalog;
import com.homeagent.backend.model.ModelProvider;
import com.homeagent.backend.service.ModelAdminService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

@Validated
@RestController
@RequestMapping("/api/admin/models")
public class ModelAdminController {

    private final ModelAdminService modelAdminService;

    public ModelAdminController(ModelAdminService modelAdminService) {
        this.modelAdminService = modelAdminService;
    }

    @GetMapping
    public ApiResponse<ModelCatalog> getCatalog() {
        return ApiResponse.ok(modelAdminService.getCatalog());
    }

    @GetMapping("/providers")
    public ApiResponse<List<ModelProvider>> listProviders() {
        return ApiResponse.ok(modelAdminService.listProviders());
    }

    @GetMapping("/items")
    public ApiResponse<List<AiModel>> listModels() {
        return ApiResponse.ok(modelAdminService.listModels());
    }

    @PostMapping("/providers")
    public ApiResponse<ModelProvider> createProvider(@Valid @RequestBody CreateModelProviderRequest request) {
        return ApiResponse.ok(modelAdminService.createProvider(request));
    }

    @PutMapping("/providers/{providerId}")
    public ApiResponse<ModelProvider> updateProvider(@PathVariable Long providerId,
                                                     @Valid @RequestBody UpdateModelProviderRequest request) {
        return ApiResponse.ok(modelAdminService.updateProvider(providerId, request));
    }

    @DeleteMapping("/providers/{providerId}")
    public ApiResponse<Void> deleteProvider(@PathVariable Long providerId) {
        modelAdminService.deleteProvider(providerId);
        return ApiResponse.ok(null);
    }

    @PostMapping("/providers/{providerId}/items")
    public ApiResponse<AiModel> createModel(@PathVariable Long providerId,
                                            @Valid @RequestBody CreateModelRequest request) {
        return ApiResponse.ok(modelAdminService.createModel(providerId, request));
    }

    @PutMapping("/items/{modelId}")
    public ApiResponse<AiModel> updateModel(@PathVariable Long modelId,
                                            @Valid @RequestBody UpdateModelRequest request) {
        return ApiResponse.ok(modelAdminService.updateModel(modelId, request));
    }

    @DeleteMapping("/items/{modelId}")
    public ApiResponse<Void> deleteModel(@PathVariable Long modelId) {
        modelAdminService.deleteModel(modelId);
        return ApiResponse.ok(null);
    }

    @PostMapping("/items/{modelId}/enable")
    public ApiResponse<AiModel> enableModel(@PathVariable Long modelId) {
        return ApiResponse.ok(modelAdminService.enableModel(modelId));
    }

    @PostMapping("/items/{modelId}/disable")
    public ApiResponse<AiModel> disableModel(@PathVariable Long modelId) {
        return ApiResponse.ok(modelAdminService.disableModel(modelId));
    }
}
