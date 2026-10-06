package com.intra.wellness.models;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public class UserProfile {
    @SerializedName("id")
    public String id;

    @SerializedName("email")
    public String email;

    @SerializedName("age")
    public int age;

    @SerializedName("gender")
    public String gender;

    @SerializedName("motivation")
    public String motivation;

    @SerializedName("priorities")
    public List<String> priorities;
}
