package com.homeagent.backend.service;

import com.homeagent.backend.domain.ModelProviderType;
import com.homeagent.backend.model.AiModel;
import com.homeagent.backend.model.ModelProvider;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class ContextLengthService {

    public static final int DEFAULT_CONTEXT_WINDOW_TOKENS = 65536;
    public static final int DEFAULT_RESERVED_OUTPUT_TOKENS = 4096;
    public static final int DEFAULT_COMPRESSION_TRIGGER_TOKENS = 61440;
    private static final int MESSAGE_OVERHEAD_TOKENS = 6;

    public ContextLength estimate(AiModel model, ModelProvider provider, List<Map<String, String>> messages) {
        int inputTokens = estimateMessages(messages);
        int limitTokens = intParam(model, "contextWindowTokens", DEFAULT_CONTEXT_WINDOW_TOKENS);
        int reservedOutputTokens = intParam(model, "reservedOutputTokens", DEFAULT_RESERVED_OUTPUT_TOKENS);
        int configuredTrigger = intParam(model, "compressionTriggerTokens", DEFAULT_COMPRESSION_TRIGGER_TOKENS);
        int budgetTrigger = Math.max(1, limitTokens - reservedOutputTokens);
        int triggerTokens = Math.min(configuredTrigger, budgetTrigger);
        String mode = provider != null && provider.getType() == ModelProviderType.OPENAI
                ? "heuristic-openai-compatible"
                : "heuristic";
        return new ContextLength(inputTokens, limitTokens, reservedOutputTokens, triggerTokens,
                inputTokens >= triggerTokens, mode);
    }

    public int estimateMessages(List<Map<String, String>> messages) {
        if (messages == null || messages.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (Map<String, String> message : messages) {
            if (message == null) {
                continue;
            }
            total += MESSAGE_OVERHEAD_TOKENS;
            total += estimateText(message.get("role"));
            total += estimateText(message.get("content"));
        }
        return total;
    }

    public int estimateText(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int tokens = 0;
        int latinRun = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (isCjk(ch)) {
                tokens += flushLatinRun(latinRun);
                latinRun = 0;
                tokens += 1;
            } else if (isDenseSyntax(ch)) {
                tokens += flushLatinRun(latinRun);
                latinRun = 0;
                tokens += 1;
            } else if (Character.isWhitespace(ch)) {
                tokens += flushLatinRun(latinRun);
                latinRun = 0;
            } else {
                latinRun++;
            }
        }
        tokens += flushLatinRun(latinRun);
        return Math.max(1, tokens);
    }

    private int flushLatinRun(int length) {
        if (length <= 0) {
            return 0;
        }
        return Math.max(1, (length + 3) / 4);
    }

    private boolean isCjk(char ch) {
        Character.UnicodeBlock block = Character.UnicodeBlock.of(ch);
        return Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS.equals(block)
                || Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A.equals(block)
                || Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS.equals(block)
                || Character.UnicodeBlock.HIRAGANA.equals(block)
                || Character.UnicodeBlock.KATAKANA.equals(block)
                || Character.UnicodeBlock.HANGUL_SYLLABLES.equals(block);
    }

    private boolean isDenseSyntax(char ch) {
        return "{}[]():,.;/\\|<>=\"'`$#@".indexOf(ch) >= 0;
    }

    private int intParam(AiModel model, String key, int defaultValue) {
        if (model == null || model.getExtraParams() == null) {
            return defaultValue;
        }
        Object value = model.getExtraParams().get(key);
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value instanceof String) {
            try {
                return Integer.parseInt(((String) value).trim());
            } catch (NumberFormatException ignored) {
                return defaultValue;
            }
        }
        return defaultValue;
    }

    public static class ContextLength {
        private final int inputTokens;
        private final int limitTokens;
        private final int reservedOutputTokens;
        private final int triggerTokens;
        private final boolean shouldCompress;
        private final String estimationMode;

        public ContextLength(int inputTokens, int limitTokens, int reservedOutputTokens, int triggerTokens,
                             boolean shouldCompress, String estimationMode) {
            this.inputTokens = inputTokens;
            this.limitTokens = limitTokens;
            this.reservedOutputTokens = reservedOutputTokens;
            this.triggerTokens = triggerTokens;
            this.shouldCompress = shouldCompress;
            this.estimationMode = estimationMode;
        }

        public int getInputTokens() {
            return inputTokens;
        }

        public int getLimitTokens() {
            return limitTokens;
        }

        public int getReservedOutputTokens() {
            return reservedOutputTokens;
        }

        public int getTriggerTokens() {
            return triggerTokens;
        }

        public boolean isShouldCompress() {
            return shouldCompress;
        }

        public String getEstimationMode() {
            return estimationMode;
        }
    }
}
