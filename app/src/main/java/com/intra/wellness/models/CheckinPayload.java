package com.intra.wellness.models;

import com.google.gson.annotations.SerializedName;

public class CheckinPayload {
    @SerializedName("user_id")
    private String userId;

    @SerializedName("csv_dimensions")
    private String csvDimensions;

    @SerializedName("reflection_text")
    private String reflectionText;

    @SerializedName("ai_color_hex")
    private String aiColorHex;

    @SerializedName("ai_mood_gist")
    private String aiMoodGist;

    @SerializedName("ai_song_title")
    private String aiSongTitle;

    public CheckinPayload(String userId, String csvDimensions, String reflectionText,
                          String aiColorHex, String aiMoodGist, String aiSongTitle) {
        this.userId = userId;
        this.csvDimensions = csvDimensions;
        this.reflectionText = reflectionText;
        this.aiColorHex = aiColorHex;
        this.aiMoodGist = aiMoodGist;
        this.aiSongTitle = aiSongTitle;
    }

    public String getUserId() { return userId; }
    public String getCsvDimensions() { return csvDimensions; }
    public String getReflectionText() { return reflectionText; }
    public String getAiColorHex() { return aiColorHex; }
    public String getAiMoodGist() { return aiMoodGist; }
    public String getAiSongTitle() { return aiSongTitle; }
}
