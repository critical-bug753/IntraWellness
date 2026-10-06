package com.intra.wellness.music;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class LofiMusicClient {

    private static final String BASE_GITHUB = "https://raw.githubusercontent.com/SamirSaad786/lofi-room/main";

    private static String githubUrl(String filename) {
        try {
            return BASE_GITHUB + "/" + URLEncoder.encode(filename, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            return BASE_GITHUB + "/" + filename.replace(" ", "%20");
        }
    }

    private static final List<LofiTrack> ALL_TRACKS = new ArrayList<>();

    static {
        // HAPPY — Warm, sunny, feel-good lofi
        ALL_TRACKS.add(new LofiTrack("h1", "Sunlit Breakers", "Lofi Room", 210000, githubUrl("Sunlit Breakers.mp3"), "https://picsum.photos/seed/sunlit/400/400", Mood.HAPPY));
        ALL_TRACKS.add(new LofiTrack("h2", "Golden Ember Walk", "Lofi Room", 185000, githubUrl("Golden Ember Walk.mp3"), "https://picsum.photos/seed/ember/400/400", Mood.HAPPY));
        ALL_TRACKS.add(new LofiTrack("h3", "Tideglass Afternoon", "Lofi Room", 230000, githubUrl("Tideglass Afternoon.mp3"), "https://picsum.photos/seed/tideglass/400/400", Mood.HAPPY));
        ALL_TRACKS.add(new LofiTrack("h4", "Morning Coffee", "Lofi Dreamer", 281000, "https://cdn.pixabay.com/audio/2022/05/27/audio_1808fbf07a.mp3", "https://picsum.photos/seed/coffee/400/400", Mood.HAPPY));

        // CALM — Peaceful, oceanic, gentle pads
        ALL_TRACKS.add(new LofiTrack("c1", "Ocean Breeze Lofi Drift", "Lofi Room", 245000, githubUrl("Ocean_Breeze_Lofi_Drift.mp3"), "https://picsum.photos/seed/ocean/400/400", Mood.CALM));
        ALL_TRACKS.add(new LofiTrack("c2", "Sunset Saltwater Drift", "Lofi Room", 260000, githubUrl("Sunset Saltwater Drift.mp3"), "https://picsum.photos/seed/saltwater/400/400", Mood.CALM));
        ALL_TRACKS.add(new LofiTrack("c3", "Sepia Steam", "Lofi Room", 255000, githubUrl("Sepia Steam.mp3"), "https://picsum.photos/seed/steam/400/400", Mood.CALM));
        ALL_TRACKS.add(new LofiTrack("c4", "Easy Going", "Lofi Collective", 362000, "https://cdn.pixabay.com/audio/2022/08/02/audio_884fe92c21.mp3", "https://picsum.photos/seed/easy/400/400", Mood.CALM));

        // FOCUSED — Steady study beats, coffee-shop tape hiss
        ALL_TRACKS.add(new LofiTrack("f1", "Sepia Steam Study", "Lofi Room", 215000, githubUrl("Sepia Steam Study.mp3"), "https://picsum.photos/seed/study/400/400", Mood.FOCUSED));
        ALL_TRACKS.add(new LofiTrack("f2", "Sepia Steam Study Jam", "Lofi Room", 240000, githubUrl("Sepia Steam Study Jam.mp3"), "https://picsum.photos/seed/studyjam/400/400", Mood.FOCUSED));
        ALL_TRACKS.add(new LofiTrack("f3", "Crackling Coffee Cups", "Lofi Room", 190000, githubUrl("Crackling Coffee Cups.mp3"), "https://picsum.photos/seed/cups/400/400", Mood.FOCUSED));
        ALL_TRACKS.add(new LofiTrack("f4", "Chill Study Beats", "ChillBeats Studio", 304000, "https://cdn.pixabay.com/audio/2022/08/04/audio_2dde668d05.mp3", "https://picsum.photos/seed/chillstudy/400/400", Mood.FOCUSED));

        // SAD — Rainfall, slow emotional piano chords
        ALL_TRACKS.add(new LofiTrack("s1", "Midnight Through Wet Glass", "Lofi Room", 380000, githubUrl("Midnight Through Wet Glass.mp3"), "https://picsum.photos/seed/wetglass/400/400", Mood.SAD));
        ALL_TRACKS.add(new LofiTrack("s2", "Midnight Vinyl Rain", "Lofi Room", 270000, githubUrl("Midnight Vinyl Rain.mp3"), "https://picsum.photos/seed/vinylrain/400/400", Mood.SAD));
        ALL_TRACKS.add(new LofiTrack("s3", "Clouds On The Windowsill", "Lofi Room", 220000, githubUrl("Clouds On The Windowsill.mp3"), "https://picsum.photos/seed/clouds/400/400", Mood.SAD));

        // MELANCHOLIC — Nostalgic electric piano, warm tape hiss
        ALL_TRACKS.add(new LofiTrack("m1", "Midnight Purple Raindrops", "Lofi Room", 290000, githubUrl("Midnight_Purple_Raindrops.mp3"), "https://picsum.photos/seed/purplerain/400/400", Mood.MELANCHOLIC));
        ALL_TRACKS.add(new LofiTrack("m2", "Embers in Slow Time", "Lofi Room", 235000, githubUrl("Embers_in_Slow_Time.mp3"), "https://picsum.photos/seed/embers/400/400", Mood.MELANCHOLIC));
        ALL_TRACKS.add(new LofiTrack("m3", "Steam on the Window", "Lofi Room", 280000, githubUrl("Steam_on_the_Window.mp3"), "https://picsum.photos/seed/steamwindow/400/400", Mood.MELANCHOLIC));

        // SLEEPY — Music boxes, ultra-slow tempo, night sky vibes
        ALL_TRACKS.add(new LofiTrack("sl1", "2AM Constellations", "Lofi Room", 310000, githubUrl("2AM Constellations.mp3"), "https://picsum.photos/seed/constellations/400/400", Mood.SLEEPY));
        ALL_TRACKS.add(new LofiTrack("sl2", "Rain-Drunk Music Box", "Lofi Room", 295000, githubUrl("Rain-Drunk_Music_Box.mp3"), "https://picsum.photos/seed/musicbox/400/400", Mood.SLEEPY));
        ALL_TRACKS.add(new LofiTrack("sl3", "Rainy Room Music Box", "Lofi Room", 300000, githubUrl("Rainy Room Music Box.mp3"), "https://picsum.photos/seed/rainyroom/400/400", Mood.SLEEPY));

        // ROMANTIC — Soft pastel chords, intimate guitar
        ALL_TRACKS.add(new LofiTrack("r1", "Pastel Rain Windows", "Lofi Room", 360000, githubUrl("Pastel Rain Windows.mp3"), "https://picsum.photos/seed/pastelrain/400/400", Mood.ROMANTIC));
        ALL_TRACKS.add(new LofiTrack("r2", "Midnight Window Glow", "Lofi Room", 250000, githubUrl("Midnight Window Glow.mp3"), "https://picsum.photos/seed/windowglow/400/400", Mood.ROMANTIC));
        ALL_TRACKS.add(new LofiTrack("r3", "Sunset Saltwater Drift", "Lofi Room", 260000, githubUrl("Sunset Saltwater Drift.mp3"), "https://picsum.photos/seed/sunsetdrift/400/400", Mood.ROMANTIC));

        // ENERGETIC — Upbeat groove, rhythmic guitar, brisk tempo
        ALL_TRACKS.add(new LofiTrack("e1", "Sepia Steam Study Jam", "Lofi Room", 240000, githubUrl("Sepia Steam Study Jam.mp3"), "https://picsum.photos/seed/studyjam2/400/400", Mood.ENERGETIC));
        ALL_TRACKS.add(new LofiTrack("e2", "Golden Ember Walk", "Lofi Room", 185000, githubUrl("Golden Ember Walk.mp3"), "https://picsum.photos/seed/emberwalk/400/400", Mood.ENERGETIC));
        ALL_TRACKS.add(new LofiTrack("e3", "Sunlit Breakers", "Lofi Room", 210000, githubUrl("Sunlit Breakers.mp3"), "https://picsum.photos/seed/sunlit2/400/400", Mood.ENERGETIC));
    }

    public static List<LofiTrack> getAllTracks() {
        return Collections.unmodifiableList(ALL_TRACKS);
    }

    public static List<LofiTrack> getTracksForMood(Mood mood) {
        List<LofiTrack> result = new ArrayList<>();
        for (LofiTrack track : ALL_TRACKS) {
            if (track.getMood() == mood) {
                result.add(track);
            }
        }
        return result;
    }

    public static LofiTrack getFirstTrackForMood(Mood mood) {
        List<LofiTrack> tracks = getTracksForMood(mood);
        return tracks.isEmpty() ? ALL_TRACKS.get(0) : tracks.get(0);
    }
}
