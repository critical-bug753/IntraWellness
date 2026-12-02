package com.intra.wellness.music;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MusicRepository {

    private static final List<MusicTrack> ALL_TRACKS = new ArrayList<>();

    static {
        // Ocean & Calm & Relaxing
        ALL_TRACKS.add(new MusicTrack("m1", "Ocean Breeze Lofi Drift", "Lofi Room Sanctuary", "3:45",
                "https://picsum.photos/seed/oceanbreeze/400/400", "5qap5aO4i9A", "Calm"));
        ALL_TRACKS.add(new MusicTrack("m2", "Sunset Waves Lofi", "ChillBeats Studio", "4:12",
                "https://picsum.photos/seed/sunsetwaves/400/400", "WJ3-F02-F_Y", "Calm"));
        ALL_TRACKS.add(new MusicTrack("m11", "Tideglass Afternoon Piano", "Acoustic Sanctuary", "3:30",
                "https://picsum.photos/seed/tideglass/400/400", "2OEL4P5uJJ4", "Calm"));
        ALL_TRACKS.add(new MusicTrack("m12", "Saltwater Horizon", "Ambient Drift", "4:15",
                "https://picsum.photos/seed/saltwater/400/400", "CoZf_1YyMxs", "Calm"));

        // Focus & Study & Lofi
        ALL_TRACKS.add(new MusicTrack("m3", "Sepia Steam Study", "Lofi Girl", "2:50",
                "https://picsum.photos/seed/sepiastudy/400/400", "jfKfPfyJRdk", "Focus"));
        ALL_TRACKS.add(new MusicTrack("m4", "Coffee Shop Focus Flow", "Lofi Room", "4:05",
                "https://picsum.photos/seed/coffeeshop/400/400", "e3L1PIY1lN8", "Focus"));
        ALL_TRACKS.add(new MusicTrack("m13", "1 AM Study Session", "ChilledCow", "3:20",
                "https://picsum.photos/seed/studysession/400/400", "TURbeWK-MvA", "Focus"));
        ALL_TRACKS.add(new MusicTrack("m14", "Deep Work Concentration", "Focus Beats", "4:45",
                "https://picsum.photos/seed/deepwork/400/400", "lTRiuFIWV54", "Focus"));

        // Rain & Nature & Thunder
        ALL_TRACKS.add(new MusicTrack("m5", "Midnight Vinyl Rain", "Vagus Healing", "5:20",
                "https://picsum.photos/seed/vinylrain/400/400", "DWcJFNfaw9c", "Rain"));
        ALL_TRACKS.add(new MusicTrack("m6", "Gentle Rain Forest", "Nature Sounds", "8:10",
                "https://picsum.photos/seed/gentlerain/400/400", "mEQYk1Zp29k", "Rain"));
        ALL_TRACKS.add(new MusicTrack("m15", "Cozy Rain on Window Glass", "Storm Sanctuary", "6:15",
                "https://picsum.photos/seed/rainwindow/400/400", "q76bMs-NwR8", "Rain"));

        // Sleep & Delta Waves & Piano
        ALL_TRACKS.add(new MusicTrack("m7", "2AM Constellations (Delta Waves)", "Deep Sleep Sanctuary", "1:15:00",
                "https://picsum.photos/seed/constellations/400/400", "rUxyKA_-grg", "Sleep"));
        ALL_TRACKS.add(new MusicTrack("m8", "Celestial Piano Drift", "Lofi Room", "4:30",
                "https://picsum.photos/seed/celestialpiano/400/400", "1ZYbU82GVz4", "Sleep"));
        ALL_TRACKS.add(new MusicTrack("m16", "Moonlit Slumber Meditation", "Sleep Soundscapes", "5:50",
                "https://picsum.photos/seed/moonlit/400/400", "1ZYbU82GVz4", "Sleep"));

        // Acoustic & Songs & Pop & Indian & Bollywood
        ALL_TRACKS.add(new MusicTrack("m17", "Acoustic Guitar Serenade", "Sunset Chill", "3:40",
                "https://picsum.photos/seed/acousticguitar/400/400", "CIfbwM1-s7k", "Songs"));
        ALL_TRACKS.add(new MusicTrack("m18", "Melodic Flute & Strings", "Sufi Peaceful", "4:20",
                "https://picsum.photos/seed/flutestrings/400/400", "2OEL4P5uJJ4", "Songs"));
        ALL_TRACKS.add(new MusicTrack("m19", "Soulful Acoustic Medley", "Sanctuary Sessions", "5:10",
                "https://picsum.photos/seed/soulfulmedley/400/400", "lTRiuFIWV54", "Songs"));

        // Joy / Vitality / Morning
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
            if (t.getTitle().toLowerCase().contains(q) || t.getArtist().toLowerCase().contains(q) || t.getMoodCategory().toLowerCase().contains(q)) {
                filtered.add(t);
            }
        }
        if (filtered.isEmpty()) {
            return new ArrayList<>(ALL_TRACKS);
        }
        return filtered;
    }

    public static List<YouTubeTrack> searchFallbackYouTubeTracks(String query) {
        List<MusicTrack> matches = searchTracks(query);
        List<YouTubeTrack> tracks = new ArrayList<>();
        for (MusicTrack m : matches) {
            tracks.add(new YouTubeTrack(
                    m.getYoutubeVideoId(),
                    m.getTitle(),
                    m.getArtist(),
                    m.getDuration(),
                    m.getThumbnailUrl()
            ));
        }
        return tracks;
    }

    public static MusicTrack getTrackByVideoId(String videoId) {
        for (MusicTrack t : ALL_TRACKS) {
            if (t.getYoutubeVideoId().equals(videoId)) return t;
        }
        return ALL_TRACKS.get(0);
    }
}
