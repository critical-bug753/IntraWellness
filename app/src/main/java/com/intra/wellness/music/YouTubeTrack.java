package com.intra.wellness.music;

import com.google.gson.annotations.SerializedName;

public class YouTubeTrack {
    @SerializedName("id")
    private String id;

    @SerializedName("title")
    private String title;

    @SerializedName("artist")
    private String artist;

    @SerializedName("duration")
    private String duration;

    @SerializedName("thumbnail")
    private String thumbnail;

    public YouTubeTrack(String id, String title, String artist, String duration, String thumbnail) {
        this.id = id;
        this.title = title;
        this.artist = artist;
        this.duration = duration;
        this.thumbnail = thumbnail;
    }

    public String getId() { return id != null ? id : ""; }
    public String getTitle() { return title != null ? title : "Unknown Title"; }
    public String getArtist() { return artist != null ? artist : "Artist"; }
    public String getDuration() { return duration != null ? duration : ""; }
    public String getThumbnail() {
        if (thumbnail != null && !thumbnail.isEmpty()) return thumbnail;
        if (id != null && !id.isEmpty()) return "https://img.youtube.com/vi/" + id + "/hqdefault.jpg";
        return "https://picsum.photos/seed/track/400/400";
    }
}
