-- =============================================================================
-- INTRA WELLNESS SANCTUARY — SUPABASE POSTGRESQL SCHEMA
-- Project Ref: txihgtzhiovkkrqjziwf
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- 1. Helper function for RLS (Clerk 'sub' or Supabase 'auth.uid')
CREATE OR REPLACE FUNCTION public.requesting_user_id()
RETURNS TEXT AS $$
SELECT COALESCE(
    (auth.jwt() ->> 'sub'),
    (auth.uid())::text
);
$$ LANGUAGE sql STABLE;

-- 2. Drop old tables to apply updated schema
DROP TABLE IF EXISTS public.ai_recommendations CASCADE;
DROP TABLE IF EXISTS public.daily_checkins CASCADE;
DROP TABLE IF EXISTS public.profiles CASCADE;

-- 3. Profiles Table (Stores email, name, avatar Base64 in Supabase)
CREATE TABLE public.profiles (
    id TEXT PRIMARY KEY,
    email TEXT,
    name TEXT DEFAULT 'Intra Seeker',
    avatar_base64 TEXT,
    age INT DEFAULT 28,
    gender TEXT DEFAULT 'Non-binary',
    motivation TEXT DEFAULT 'Better Sleep & Rest',
    priorities TEXT[],
    created_at TIMESTAMPTZ DEFAULT TIMEZONE('utc'::text, NOW()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT TIMEZONE('utc'::text, NOW()) NOT NULL
);

-- 4. 9-Dimension Daily Check-ins with CSV Format
CREATE TABLE public.daily_checkins (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL, 
    csv_dimensions TEXT NOT NULL, 
    reflection_text TEXT,
    ai_color_hex TEXT DEFAULT '#10B981',
    ai_mood_gist TEXT DEFAULT 'Calm & Grounded',
    ai_song_title TEXT DEFAULT 'Ocean Breeze Lofi Drift',
    checkin_date DATE DEFAULT CURRENT_DATE NOT NULL,
    created_at TIMESTAMPTZ DEFAULT TIMEZONE('utc'::text, NOW()) NOT NULL
);

-- 5. AI Recommendations Table
CREATE TABLE public.ai_recommendations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    treatment_title TEXT NOT NULL,
    treatment_description TEXT NOT NULL,
    treatment_type TEXT DEFAULT 'breathing',
    music_genre TEXT DEFAULT 'Ambient Ocean Swells',
    music_vibe TEXT DEFAULT 'Calm',
    music_track_suggestion TEXT DEFAULT 'Ocean Breeze Lofi Drift',
    created_at TIMESTAMPTZ DEFAULT TIMEZONE('utc'::text, NOW()) NOT NULL
);

-- 6. Enable Row Level Security (RLS)
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.daily_checkins ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ai_recommendations ENABLE ROW LEVEL SECURITY;

-- 7. RLS Policies
CREATE POLICY "Users can view own profile" ON public.profiles FOR SELECT USING (requesting_user_id() = id::text OR auth.role() = 'anon');
CREATE POLICY "Users can upsert own profile" ON public.profiles FOR INSERT WITH CHECK (requesting_user_id() = id::text OR auth.role() = 'anon');
CREATE POLICY "Users can update own profile" ON public.profiles FOR UPDATE USING (requesting_user_id() = id::text OR auth.role() = 'anon');

CREATE POLICY "Users can view own checkins" ON public.daily_checkins FOR SELECT USING (requesting_user_id() = user_id::text OR auth.role() = 'anon');
CREATE POLICY "Users can insert own checkins" ON public.daily_checkins FOR INSERT WITH CHECK (requesting_user_id() = user_id::text OR auth.role() = 'anon');

CREATE POLICY "Users can view own recommendations" ON public.ai_recommendations FOR SELECT USING (requesting_user_id() = user_id::text OR auth.role() = 'anon');
CREATE POLICY "Users can insert own recommendations" ON public.ai_recommendations FOR INSERT WITH CHECK (requesting_user_id() = user_id::text OR auth.role() = 'anon');
