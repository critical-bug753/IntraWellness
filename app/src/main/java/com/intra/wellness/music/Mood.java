package com.intra.wellness.music;

public enum Mood {
    HAPPY("Happy", "☀️ Warm, sunny beats with bright jazz chords"),
    CALM("Calm", "🌊 Ocean swells, slow tempo & warm pads"),
    FOCUSED("Focused", "🎯 Steady 75 BPM beats for deep study"),
    SAD("Sad", "🌧️ Gentle rain & slow emotional piano"),
    MELANCHOLIC("Melancholic", "🍂 Nostalgic electric piano & vinyl crackle"),
    SLEEPY("Sleepy", "🌙 Music boxes & soft night ambience"),
    ROMANTIC("Romantic", "💕 Pastel jazz chords & intimate melody"),
    ENERGETIC("Energetic", "⚡ Upbeat grooves to get you moving");

    private final String displayName;
    private final String description;

    Mood(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }

    public static Mood fromString(String name) {
        if (name == null) return CALM;
        for (Mood m : values()) {
            if (m.name().equalsIgnoreCase(name) || m.displayName.equalsIgnoreCase(name)) {
                return m;
            }
        }
        return CALM;
    }
}
