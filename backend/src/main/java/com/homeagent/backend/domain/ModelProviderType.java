package com.homeagent.backend.domain;

public enum ModelProviderType {
    OLLAMA,
    OPENAI;

    public static ModelProviderType fromValue(String value) {
        if (value == null) {
            return null;
        }
        return ModelProviderType.valueOf(value.trim().toUpperCase());
    }

    public String toValue() {
        return name().toLowerCase();
    }

    @Override
    public String toString() {
        return toValue();
    }
}
