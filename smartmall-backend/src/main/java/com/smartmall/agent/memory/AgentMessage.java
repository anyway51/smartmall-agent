package com.smartmall.agent.memory;

public record AgentMessage(Role role, String content) {

    public enum Role {
        USER,
        ASSISTANT
    }
}
