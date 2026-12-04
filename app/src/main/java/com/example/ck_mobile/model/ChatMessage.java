package com.example.ck_mobile.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class ChatMessage implements Serializable {
    private String messageId;
    private String text;
    private String timestamp;
    private boolean isUser;
    private boolean isTyping;
    private List<ChatAction> actions;

    public ChatMessage() {
        this.actions = new ArrayList<>();
    }

    public ChatMessage(String messageId, String text, String timestamp, boolean isUser) {
        this.messageId = messageId;
        this.text = text;
        this.timestamp = timestamp;
        this.isUser = isUser;
        this.isTyping = false;
        this.actions = new ArrayList<>();
    }

    public String getMessageId() {
        return messageId;
    }

    public void setMessageId(String messageId) {
        this.messageId = messageId;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(String timestamp) {
        this.timestamp = timestamp;
    }

    public boolean isUser() {
        return isUser;
    }

    public void setUser(boolean user) {
        isUser = user;
    }

    public boolean isTyping() {
        return isTyping;
    }

    public void setTyping(boolean typing) {
        isTyping = typing;
    }

    public List<ChatAction> getActions() {
        return actions;
    }

    public void setActions(List<ChatAction> actions) {
        this.actions = actions;
    }

    public void addAction(ChatAction action) {
        if (this.actions == null) {
            this.actions = new ArrayList<>();
        }
        this.actions.add(action);
    }
}
