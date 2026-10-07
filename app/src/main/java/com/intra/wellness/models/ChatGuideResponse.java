package com.intra.wellness.models;

import com.google.gson.annotations.SerializedName;

public final class ChatGuideResponse {
    @SerializedName("answer")
    private String answer;

    public String getAnswer() { return answer; }
}
