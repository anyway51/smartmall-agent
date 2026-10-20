package com.smartmall.agent.tool;

public class AgentToolCallLimitExceededException extends RuntimeException {

    public AgentToolCallLimitExceededException(int maximum) {
        super("The Agent exceeded the maximum of " + maximum + " tool calls in one turn.");
    }
}
