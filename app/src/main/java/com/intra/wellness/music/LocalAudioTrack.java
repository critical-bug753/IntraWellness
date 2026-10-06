package com.intra.wellness.music;

import android.net.Uri;
import android.os.Parcel;
import android.os.Parcelable;

public class LocalAudioTrack implements Parcelable {
    public final long id;
    public final String title;
    public final String artist;
    public final String album;
    public final long durationMs;
    public final Uri uri;
    public final Uri artworkUri;
    public final String streamUrl;
    public final String lyrics;
    public final String licenseUrl;
    public final boolean remote;

    public LocalAudioTrack(long id, String title, String artist, String album, long durationMs, Uri uri, Uri artworkUri) {
        this.id = id;
        this.title = title == null || title.isEmpty() ? "Unknown title" : title;
        this.artist = artist == null || artist.isEmpty() ? "Unknown artist" : artist;
        this.album = album == null ? "" : album;
        this.durationMs = durationMs;
        this.uri = uri;
        this.artworkUri = artworkUri;
        this.streamUrl = null;
        this.lyrics = null;
        this.licenseUrl = null;
        this.remote = false;
    }

    public LocalAudioTrack(long id, String title, String artist, String album, long durationMs,
                           Uri artworkUri, String streamUrl, String lyrics, String licenseUrl) {
        this.id = id;
        this.title = title == null || title.isEmpty() ? "Unknown title" : title;
        this.artist = artist == null || artist.isEmpty() ? "Unknown artist" : artist;
        this.album = album == null ? "" : album;
        this.durationMs = durationMs;
        this.uri = null;
        this.artworkUri = artworkUri;
        this.streamUrl = streamUrl;
        this.lyrics = lyrics;
        this.licenseUrl = licenseUrl;
        this.remote = true;
    }

    protected LocalAudioTrack(Parcel in) {
        id = in.readLong(); title = in.readString(); artist = in.readString(); album = in.readString();
        durationMs = in.readLong(); uri = in.readParcelable(Uri.class.getClassLoader());
        artworkUri = in.readParcelable(Uri.class.getClassLoader());
        streamUrl = in.readString(); lyrics = in.readString(); licenseUrl = in.readString(); remote = in.readByte() != 0;
    }

    public static final Creator<LocalAudioTrack> CREATOR = new Creator<LocalAudioTrack>() {
        @Override public LocalAudioTrack createFromParcel(Parcel in) { return new LocalAudioTrack(in); }
        @Override public LocalAudioTrack[] newArray(int size) { return new LocalAudioTrack[size]; }
    };

    @Override public void writeToParcel(Parcel dest, int flags) {
        dest.writeLong(id); dest.writeString(title); dest.writeString(artist); dest.writeString(album);
        dest.writeLong(durationMs); dest.writeParcelable(uri, flags); dest.writeParcelable(artworkUri, flags);
        dest.writeString(streamUrl); dest.writeString(lyrics); dest.writeString(licenseUrl); dest.writeByte((byte) (remote ? 1 : 0));
    }
    @Override public int describeContents() { return 0; }
}
