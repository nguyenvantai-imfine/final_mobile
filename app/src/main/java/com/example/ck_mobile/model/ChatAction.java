package com.example.ck_mobile.model;

import java.io.Serializable;

public class ChatAction implements Serializable {
    private String title;
    private int iconResId;
    private Class<?> targetActivityClass;
    private String extraType;

    public ChatAction(String title, int iconResId, Class<?> targetActivityClass, String extraType) {
        this.title = title;
        this.iconResId = iconResId;
        this.targetActivityClass = targetActivityClass;
        this.extraType = extraType;
    }

    public String getTitle() {
        return title;
    }

    public int getIconResId() {
        return iconResId;
    }

    public Class<?> getTargetActivityClass() {
        return targetActivityClass;
    }

    public String getExtraType() {
        return extraType;
    }
}
