package com.intra.wellness.music;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MusicRepository {

    private static final List<MusicTrack> ALL_TRACKS = new ArrayList<>();

    static {
        // Ocean & Calm
        ALL_TRACKS.add(new MusicTrack("m1", "Ocean Breeze Lofi Drift", "Lofi Room Sanctuary", "3:45",
                "https://picsum.photos/seed/oceanbreeze/400/400", "5qap5aO4i9A", "Calm"));
        ALL_TRACKS.add(new MusicTrack("m2", "Sunset Waves Lofi", "ChillBeats Studio", "4:12",
                "https://picsum.photos/seed/sunsetwaves/400/400", "WJ3-F02-F_Y", "Calm"));

        // Focus
        ALL_TRACKS.add(new MusicTrack("m3", "Sepia Steam Study", "Lofi Girl", "2:50",
                "https://picsum.photos/seed/sepiastudy/400/400", "jfKfPfyJRdk", "Focus"));
        ALL_TRACKS.add(new MusicTrack("m4", "Coffee Shop Focus Flow", "Lofi Room", "4:05",
                "https://picsum.photos/seed/coffeeshop/400/400", "e3L1PIY1lN8", "Focus"));

        // Rain & Tender
        ALL_TRACKS.add(new MusicTrack("m5", "Midnight Vinyl Rain", "Vagus Healing", "5:20",
                "https://picsum.photos/seed/vinylrain/400/400", "DWcJFNfaw9c", "Rain"));
        ALL_TRACKS.add(new MusicTrack("m6", "Gentle Rain Forest", "Nature Sounds", "8:10",
                "https://picsum.photos/seed/gentlerain/400/400", "mEQYk1Zp29k", "Rain"));

        // Sleep
        ALL_TRACKS.add(new MusicTrack("m7", "2AM Constellations (Delta Waves)", "Deep Sleep Sanctuary", "1:15:00",
                "https://picsum.photos/seed/constellations/400/400", "rUxyKA_-grg", "Sleep"));
        ALL_TRACKS.add(new MusicTrack("m8", "Celestial Piano Drift", "Lofi Room", "4:30",
                "https://picsum.photos/seed/celestialpiano/400/400", "1ZYbU82GVz4", "Sleep"));

        // Joy / Vitality
        ALL_TRACKS.add(new MusicTrack("m9", "Sunlit Breakers", "Morning Lofi", "3:10",
                "https://picsum.photos/seed/sunlit/400/400", "lTRiuFIWV54", "Vitality"));
        ALL_TRACKS.add(new MusicTrack("m10", "Golden Ember Walk", "Sunny Acoustic", "2:40",
                "https://picsum.photos/seed/goldenember/400/400", "CIfbwM1-s7k", "Vitality"));
    }

    public static List<MusicTrack> getAllTracks() {
        return Collections.unmodifiableList(ALL_TRACKS);
    }

    public static List<MusicTrack> getTracksByMood(String mood) {
        List<MusicTrack> filtered = new ArrayList<>();
        for (MusicTrack t : ALL_TRACKS) {
            if (t.getMoodCategory().equalsIgnoreCase(mood)) {
                filtered.add(t);
            }
        }
        return filtered;
    }

    public static List<MusicTrack> searchTracks(String query) {
        if (query == null || query.trim().isEmpty()) {
            return new ArrayList<>(ALL_TRACKS);
        }
        List<MusicTrack> filtered = new ArrayList<>();
        String q = query.toLowerCase().trim();
        for (MusicTrack t : ALL_TRACKS) {
            if (t.getTitle().toLowerCase().contains(q) || t.getArtist().toLowerCase().contains(q)) {
                filtered.add(t);
            }
        }
        return filtered;
    }

    public static MusicTrack getTrackByVideoId(String videoId) {
        for (MusicTrack t : ALL_TRACKS) {
            if (t.getYoutubeVideoId().equals(videoId)) return t;
        }
        return ALL_TRACKS.get(0);
    }
}
