package com.smartmall.agent.model;

import com.smartmall.agent.memory.AgentMessage;

import java.util.List;

public interface AgentModelClient {

    String chat(String systemPrompt, List<AgentMessage> history, String userMessage);
}
