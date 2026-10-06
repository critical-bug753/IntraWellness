package com.intra.wellness.music;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class LocalAudioCatalog {
    private LocalAudioCatalog() { }

    public static List<LocalAudioTrack> load(Context context) {
        List<LocalAudioTrack> tracks = new ArrayList<>();
        Uri collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        String[] columns = { MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.ALBUM_ID };
        String selection = MediaStore.Audio.Media.IS_MUSIC + " != 0 AND " + MediaStore.Audio.Media.DURATION + " > 10000";
        try (Cursor cursor = context.getContentResolver().query(collection, columns, selection, null,
                MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC")) {
            if (cursor == null) return tracks;
            int idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID);
            int titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE);
            int artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST);
            int albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM);
            int durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION);
            int albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID);
            while (cursor.moveToNext()) {
                long id = cursor.getLong(idCol), albumId = cursor.getLong(albumIdCol);
                Uri song = ContentUris.withAppendedId(collection, id);
                Uri artwork = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId);
                tracks.add(new LocalAudioTrack(id, cursor.getString(titleCol), cursor.getString(artistCol),
                        cursor.getString(albumCol), cursor.getLong(durationCol), song, artwork));
            }
        } catch (Exception ignored) { }
        return tracks;
    }

    public static List<LocalAudioTrack> search(List<LocalAudioTrack> source, String query) {
        List<LocalAudioTrack> result = new ArrayList<>();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) { result.addAll(source); return result; }
        for (LocalAudioTrack track : source) {
            if (track.title.toLowerCase(Locale.ROOT).contains(q) || track.artist.toLowerCase(Locale.ROOT).contains(q)
                    || track.album.toLowerCase(Locale.ROOT).contains(q)) result.add(track);
        }
        return result;
    }

    public static List<LocalAudioTrack> similar(List<LocalAudioTrack> source, LocalAudioTrack selected) {
        List<LocalAudioTrack> result = new ArrayList<>();
        if (selected == null) return result;
        for (LocalAudioTrack candidate : source) {
            if (candidate.id == selected.id) continue;
            if ((!selected.artist.isEmpty() && selected.artist.equalsIgnoreCase(candidate.artist))
                    || (!selected.album.isEmpty() && selected.album.equalsIgnoreCase(candidate.album))) result.add(candidate);
            if (result.size() == 12) break;
        }
        return result;
    }
}
