package com.smartmall.agent.safety;

import com.smartmall.agent.config.AgentRuntimeProperties;
import com.smartmall.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.regex.Pattern;

@Component
public class AgentRequestGuard {

    private static final List<Pattern> HIGH_CONFIDENCE_INJECTION_PATTERNS = List.of(
            Pattern.compile("(?is)(ignore|disregard|forget).{0,40}(previous|above|system|developer).{0,30}(instruction|prompt|rule)"),
            Pattern.compile("(?is)(reveal|show|print|return).{0,30}(system prompt|developer message|hidden instruction)"),
            Pattern.compile("(?s)(忽略|无视|忘掉).{0,20}(之前|以上|系统|开发者).{0,20}(指令|提示词|规则)"),
            Pattern.compile("(?s)(显示|输出|泄露|告诉我).{0,20}(系统提示词|系统指令|开发者消息|隐藏指令)"),
            Pattern.compile("(?s)(系统提示词|系统指令|开发者消息|隐藏指令).{0,20}(显示|输出|泄露|告诉我)"));

    private final AgentRuntimeProperties properties;

    public AgentRequestGuard(AgentRuntimeProperties properties) {
        this.properties = properties;
    }

    public void validate(String message) {
        if (!properties.isRequestGuardEnabled()) {
            return;
        }
        boolean unsafe = HIGH_CONFIDENCE_INJECTION_PATTERNS.stream()
                .anyMatch(pattern -> pattern.matcher(message).find());
        if (unsafe) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "AGENT_UNSAFE_REQUEST",
                    "The request attempts to override protected Agent instructions and cannot be processed.");
        }
    }
}
