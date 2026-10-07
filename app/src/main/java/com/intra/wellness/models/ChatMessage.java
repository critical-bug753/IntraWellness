package com.intra.wellness.models;

public final class ChatMessage {
    public static final int TYPE_USER = 0;
    public static final int TYPE_ASSISTANT = 1;

    private final int type;
    private final String text;
    private final boolean pending;

    private ChatMessage(int type, String text, boolean pending) {
        this.type = type;
        this.text = text;
        this.pending = pending;
    }

    public static ChatMessage user(String message) {
        return new ChatMessage(TYPE_USER, message, false);
    }

    public static ChatMessage assistant(String message) {
        return new ChatMessage(TYPE_ASSISTANT, message, false);
    }

    public static ChatMessage pending() {
        return new ChatMessage(TYPE_ASSISTANT, "Typing…", true);
    }

    public int getType() { return type; }
    public String getText() { return text; }
    public boolean isPending() { return pending; }
}
