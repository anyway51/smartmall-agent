package com.smartmall.agent.tool;

public record AgentToolResult<T>(
        boolean success,
        String code,
        String message,
        T data
) {

    public static <T> AgentToolResult<T> success(String message, T data) {
        return new AgentToolResult<>(true, "SUCCESS", message, data);
    }

    public static <T> AgentToolResult<T> failure(String code, String message) {
        return new AgentToolResult<>(false, code, message, null);
    }
}
