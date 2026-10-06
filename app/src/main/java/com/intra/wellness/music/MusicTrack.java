package com.intra.wellness.music;

public class MusicTrack {
    private final String id;
    private final String title;
    private final String artist;
    private final String duration;
    private final String thumbnailUrl;
    private final String streamUrl;
    private final String moodCategory;

    public MusicTrack(String id, String title, String artist, String duration,
                      String thumbnailUrl, String streamUrl, String moodCategory) {
        this.id = id;
        this.title = title;
        this.artist = artist;
        this.duration = duration;
        this.thumbnailUrl = thumbnailUrl;
        this.streamUrl = streamUrl;
        this.moodCategory = moodCategory;
    }

    public String getId() { return id != null ? id : ""; }
    public String getYoutubeVideoId() { return getId(); }
    public String getTitle() { return title != null ? title : "Unknown Title"; }
    public String getArtist() { return artist != null ? artist : "Artist"; }
    public String getDuration() { return duration != null ? duration : ""; }
    public String getThumbnailUrl() {
        if (thumbnailUrl != null && !thumbnailUrl.isEmpty()) return thumbnailUrl;
        return "https://picsum.photos/seed/" + id + "/400/400";
    }
    public String getStreamUrl() { return streamUrl; }
    public String getMoodCategory() { return moodCategory != null ? moodCategory : "Vocal"; }
}
