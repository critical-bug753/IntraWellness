package com.intra.wellness.models;

public final class ChatMessage {
    public static final int TYPE_USER = 0;
    public static final int TYPE_ASSISTANT = 1;

    private final int type;
    private final String problem;
    private final String solution;
    private final boolean pending;

    private ChatMessage(int type, String problem, String solution, boolean pending) {
        this.type = type;
        this.problem = problem;
        this.solution = solution;
        this.pending = pending;
    }

    public static ChatMessage user(String message) {
        return new ChatMessage(TYPE_USER, message, null, false);
    }

    public static ChatMessage assistant(String problem, String solution) {
        return new ChatMessage(TYPE_ASSISTANT, problem, solution, false);
    }

    public static ChatMessage pending() {
        return new ChatMessage(TYPE_ASSISTANT, null, "Thinking…", true);
    }

    public int getType() { return type; }
    public String getProblem() { return problem; }
    public String getSolution() { return solution; }
    public boolean isPending() { return pending; }
}
