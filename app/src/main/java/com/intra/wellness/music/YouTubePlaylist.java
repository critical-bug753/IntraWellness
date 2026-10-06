package com.intra.wellness.music;

public class YouTubePlaylist {
    private final String id;
    private final String title;
    private final String trackCount;
    private final String thumbnail;

    public YouTubePlaylist(String id, String title, String trackCount, String thumbnail) {
        this.id = id;
        this.title = title;
        this.trackCount = trackCount;
        this.thumbnail = thumbnail;
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public String getTrackCount() { return trackCount; }
    public String getThumbnail() {
        if (thumbnail != null && !thumbnail.isEmpty()) return thumbnail;
        return "https://picsum.photos/seed/playlist/400/400";
    }
}
