package com.homeagent.backend.service;

import com.homeagent.backend.domain.ModelProviderType;
import com.homeagent.backend.model.AiModel;
import com.homeagent.backend.model.ModelProvider;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ContextLengthServiceTest {

    private final ContextLengthService service = new ContextLengthService();

    @Test
    void estimateUsesConfiguredTriggerAndFlagsLargeContexts() {
        AiModel model = new AiModel();
        Map<String, Object> extraParams = new LinkedHashMap<String, Object>();
        extraParams.put("contextWindowTokens", 200);
        extraParams.put("reservedOutputTokens", 50);
        extraParams.put("compressionTriggerTokens", 150);
        model.setExtraParams(extraParams);

        ModelProvider provider = new ModelProvider();
        provider.setType(ModelProviderType.OPENAI);

        List<Map<String, String>> messages = new ArrayList<Map<String, String>>();
        messages.add(message("system", repeat("中", 80)));
        messages.add(message("user", repeat("中", 80)));

        ContextLengthService.ContextLength length = service.estimate(model, provider, messages);

        assertThat(length.getLimitTokens()).isEqualTo(200);
        assertThat(length.getReservedOutputTokens()).isEqualTo(50);
        assertThat(length.getTriggerTokens()).isEqualTo(150);
        assertThat(length.isShouldCompress()).isTrue();
        assertThat(length.getEstimationMode()).isEqualTo("heuristic-openai-compatible");
    }

    @Test
    void estimateKeepsSmallContextsBelowDefaultThreshold() {
        AiModel model = new AiModel();
        ModelProvider provider = new ModelProvider();
        provider.setType(ModelProviderType.OLLAMA);

        List<Map<String, String>> messages = new ArrayList<Map<String, String>>();
        messages.add(message("system", "你是 Home Agent"));
        messages.add(message("user", "查看服务器状态"));

        ContextLengthService.ContextLength length = service.estimate(model, provider, messages);

        assertThat(length.getInputTokens()).isLessThan(length.getTriggerTokens());
        assertThat(length.isShouldCompress()).isFalse();
        assertThat(length.getEstimationMode()).isEqualTo("heuristic");
    }

    private Map<String, String> message(String role, String content) {
        Map<String, String> message = new LinkedHashMap<String, String>();
        message.put("role", role);
        message.put("content", content);
        return message;
    }

    private String repeat(String value, int count) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < count; i++) {
            builder.append(value);
        }
        return builder.toString();
    }
}
