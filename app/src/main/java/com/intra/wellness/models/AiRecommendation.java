package com.intra.wellness.models;

import com.google.gson.annotations.SerializedName;

public class AiRecommendation {
    @SerializedName("treatment_title")
    public String treatmentTitle;

    @SerializedName("treatment_description")
    public String treatmentDescription;

    @SerializedName("treatment_type")
    public String treatmentType;

    @SerializedName("music_genre")
    public String musicGenre;

    @SerializedName("music_vibe")
    public String musicVibe;

    @SerializedName("music_track_suggestion")
    public String musicTrackSuggestion;
}
