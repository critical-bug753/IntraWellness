package com.intra.wellness.music;

public class LofiTrack {
    private final String id;
    private final String title;
    private final String artist;
    private final long durationMs;
    private final String streamUrl;
    private final String thumbnailUrl;
    private final Mood mood;

    public LofiTrack(String id, String title, String artist, long durationMs, String streamUrl, String thumbnailUrl, Mood mood) {
        this.id = id;
        this.title = title;
        this.artist = artist;
        this.durationMs = durationMs;
        this.streamUrl = streamUrl;
        this.thumbnailUrl = thumbnailUrl;
        this.mood = mood;
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public String getArtist() { return artist; }
    public long getDurationMs() { return durationMs; }
    public String getStreamUrl() { return streamUrl; }
    public String getThumbnailUrl() { return thumbnailUrl; }
    public Mood getMood() { return mood; }
}
