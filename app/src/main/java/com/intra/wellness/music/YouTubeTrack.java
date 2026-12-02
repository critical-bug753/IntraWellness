package com.intra.wellness.music;

import com.google.gson.annotations.SerializedName;

public class YouTubeTrack {
    @SerializedName(value = "id", alternate = {"youtube_id"})
    private String id;

    @SerializedName("title")
    private String title;

    @SerializedName("artist")
    private String artist;

    @SerializedName("duration")
    private String duration;

    @SerializedName("thumbnail")
    private String thumbnail;

    @SerializedName("url")
    private String url;

    public YouTubeTrack(String id, String title, String artist, String duration, String thumbnail) {
        this(id, title, artist, duration, thumbnail, null);
    }

    public YouTubeTrack(String id, String title, String artist, String duration, String thumbnail, String url) {
        this.id = id;
        this.title = title;
        this.artist = artist;
        this.duration = duration;
        this.thumbnail = thumbnail;
        this.url = url;
    }

    public String getId() { return id != null ? id : ""; }
    public String getTitle() { return title != null ? title : "Unknown Title"; }
    public String getArtist() { return artist != null ? artist : "Artist"; }
    public String getDuration() { return duration != null ? duration : ""; }
    public String getUrl() {
        if (url != null && !url.isEmpty()) return url;
        return id != null && !id.isEmpty() ? "https://www.youtube.com/watch?v=" + id : "";
    }
    public String getThumbnail() {
        if (thumbnail != null && !thumbnail.isEmpty()) return thumbnail;
        if (id != null && !id.isEmpty()) return "https://img.youtube.com/vi/" + id + "/hqdefault.jpg";
        return "https://picsum.photos/seed/track/400/400";
    }

    public String getExtractedArtist() {
        if (artist != null && !artist.isEmpty() && !"YouTube".equalsIgnoreCase(artist) && !"Artist".equalsIgnoreCase(artist) && !artist.toLowerCase().contains("vevo") && !artist.toLowerCase().contains("channel")) {
            return artist;
        }
        if (title != null && title.contains(" - ")) {
            String[] parts = title.split(" - ", 2);
            return parts[0].trim();
        }
        return artist != null ? artist : "";
    }

    public String getExtractedTitle() {
        if (title != null && title.contains(" - ")) {
            String[] parts = title.split(" - ", 2);
            return parts[1].trim();
        }
        return getTitle();
    }
}
