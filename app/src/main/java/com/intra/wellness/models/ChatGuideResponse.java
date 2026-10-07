package com.intra.wellness.models;

import com.google.gson.annotations.SerializedName;

public final class ChatGuideResponse {
    @SerializedName("problem_identified")
    private String problemIdentified;

    @SerializedName("solution")
    private String solution;

    public String getProblemIdentified() { return problemIdentified; }
    public String getSolution() { return solution; }
}
