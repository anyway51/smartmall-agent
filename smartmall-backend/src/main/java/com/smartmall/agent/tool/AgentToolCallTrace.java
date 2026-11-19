package com.smartmall.agent.tool;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record AgentToolCallTrace(
        String name,
        Map<String, Object> arguments) {

    public AgentToolCallTrace {
        arguments = arguments == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(arguments));
    }
}
