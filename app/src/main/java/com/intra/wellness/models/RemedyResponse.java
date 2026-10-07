package com.intra.wellness.models;

import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.List;

public class RemedyResponse {
    @SerializedName("identified_issue")
    private String identifiedIssue;
    
    @SerializedName("remedy")
    private String remedy;

    @SerializedName("youtube_song_url")
    private String youtubeSongUrl;
    
    @SerializedName("color_state")
    private String colorState;

    @SerializedName("practice_type")
    private String practiceType;

    @SerializedName("practices")
    private List<PracticeAction> practices = new ArrayList<>();

    public String getIdentifiedIssue() { return identifiedIssue; }
    public String getRemedy() { return remedy; }
    public String getYoutubeSongUrl() { return youtubeSongUrl; }
    public String getColorState() { return colorState; }
    public String getPracticeType() { return practiceType; }
    public List<PracticeAction> getPractices() { return practices == null ? new ArrayList<>() : practices; }

    public static class PracticeAction {
        @SerializedName("priority")
        private int priority;
        @SerializedName("title")
        private String title;
        @SerializedName("issue")
        private String issue;
        @SerializedName("remedy")
        private String remedy;
        @SerializedName("practice_type")
        private String practiceType;

        public PracticeAction(int priority, String title, String issue, String remedy, String practiceType) {
            this.priority = priority;
            this.title = title;
            this.issue = issue;
            this.remedy = remedy;
            this.practiceType = practiceType;
        }

        public int getPriority() { return priority; }
        public String getTitle() { return title; }
        public String getIssue() { return issue; }
        public String getRemedy() { return remedy; }
        public String getPracticeType() { return practiceType; }
    }
}
