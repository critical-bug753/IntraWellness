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

-- 3. Profiles Table (Stores email, name, avatar Base64 in Supabase)
CREATE TABLE IF NOT EXISTS public.profiles (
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

-- 4. Seven-dimension check-ins. Keep csv_dimensions for existing app consumers;
-- dimensions stores the same values in the fixed order documented in the edge function.
CREATE TABLE IF NOT EXISTS public.daily_checkins (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL, 
    csv_dimensions TEXT NOT NULL, 
    dimensions JSONB,
    dimension_names JSONB,
    reflection_text TEXT,
    ai_color_hex TEXT DEFAULT '#10B981',
    ai_mood_gist TEXT DEFAULT 'Calm & Grounded',
    ai_song_title TEXT DEFAULT 'Ocean Breeze Lofi Drift',
    checkin_date DATE DEFAULT CURRENT_DATE NOT NULL,
    created_at TIMESTAMPTZ DEFAULT TIMEZONE('utc'::text, NOW()) NOT NULL
);

-- 5. AI Recommendations Table
CREATE TABLE IF NOT EXISTS public.ai_recommendations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    treatment_title TEXT NOT NULL,
    treatment_description TEXT NOT NULL,
    treatment_type TEXT DEFAULT 'breathing',
    music_genre TEXT DEFAULT 'Ambient Ocean Swells',
    music_vibe TEXT DEFAULT 'Calm',
    music_track_suggestion TEXT DEFAULT 'Ocean Breeze Lofi Drift',
    checkin_id UUID REFERENCES public.daily_checkins(id) ON DELETE SET NULL,
    identified_issue TEXT,
    remedy TEXT,
    practice_actions JSONB NOT NULL DEFAULT '[]'::jsonb,
    color_state TEXT,
    youtube_song_url TEXT,
    created_at TIMESTAMPTZ DEFAULT TIMEZONE('utc'::text, NOW()) NOT NULL
);

-- Upgrade already-created projects without dropping check-ins or recommendations.
ALTER TABLE public.daily_checkins ADD COLUMN IF NOT EXISTS dimensions JSONB;
ALTER TABLE public.daily_checkins ADD COLUMN IF NOT EXISTS dimension_names JSONB;
ALTER TABLE public.ai_recommendations ADD COLUMN IF NOT EXISTS checkin_id UUID REFERENCES public.daily_checkins(id) ON DELETE SET NULL;
ALTER TABLE public.ai_recommendations ADD COLUMN IF NOT EXISTS identified_issue TEXT;
ALTER TABLE public.ai_recommendations ADD COLUMN IF NOT EXISTS remedy TEXT;
ALTER TABLE public.ai_recommendations ADD COLUMN IF NOT EXISTS practice_actions JSONB NOT NULL DEFAULT '[]'::jsonb;
ALTER TABLE public.ai_recommendations ADD COLUMN IF NOT EXISTS color_state TEXT;
ALTER TABLE public.ai_recommendations ADD COLUMN IF NOT EXISTS youtube_song_url TEXT;

UPDATE public.daily_checkins
SET dimensions = to_jsonb(string_to_array(csv_dimensions, ',')::INTEGER[])
WHERE dimensions IS NULL AND csv_dimensions ~ '^([1-9]|10)(,([1-9]|10)){6}$';
UPDATE public.daily_checkins
SET dimension_names = to_jsonb(ARRAY[
    'happiness', 'anxiety_tension', 'physical_energy', 'focus_clarity',
    'food_nutrition', 'sleep', 'hydration'
])
WHERE dimension_names IS NULL AND dimensions IS NOT NULL
  AND CASE WHEN jsonb_typeof(dimensions) = 'array'
      THEN jsonb_array_length(dimensions) = 7 ELSE FALSE END;

-- One row per user and activity date; step totals are merged on subsequent updates.
CREATE TABLE IF NOT EXISTS public.walking_step_history (
    user_id TEXT NOT NULL,
    activity_date DATE NOT NULL,
    steps INTEGER NOT NULL CHECK (steps >= 0),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT TIMEZONE('utc'::text, NOW()),
    PRIMARY KEY (user_id, activity_date)
);
COMMENT ON COLUMN public.daily_checkins.dimensions IS
    'Ordered integer array: happiness, anxiety_tension, physical_energy, focus_clarity, food_nutrition, sleep, hydration.';

-- 6. Enable Row Level Security (RLS)
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.daily_checkins ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ai_recommendations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.walking_step_history ENABLE ROW LEVEL SECURITY;
GRANT SELECT, INSERT, UPDATE ON public.walking_step_history TO anon, authenticated;
GRANT SELECT, INSERT, UPDATE ON public.daily_checkins TO anon, authenticated;
GRANT SELECT, INSERT ON public.ai_recommendations TO anon, authenticated;

-- 7. RLS Policies
DROP POLICY IF EXISTS "Users can view own profile" ON public.profiles;
CREATE POLICY "Users can view own profile" ON public.profiles FOR SELECT USING (requesting_user_id() = id::text OR auth.role() = 'anon');
DROP POLICY IF EXISTS "Users can upsert own profile" ON public.profiles;
CREATE POLICY "Users can upsert own profile" ON public.profiles FOR INSERT WITH CHECK (requesting_user_id() = id::text OR auth.role() = 'anon');
DROP POLICY IF EXISTS "Users can update own profile" ON public.profiles;
CREATE POLICY "Users can update own profile" ON public.profiles FOR UPDATE USING (requesting_user_id() = id::text OR auth.role() = 'anon');

DROP POLICY IF EXISTS "Users can view own checkins" ON public.daily_checkins;
CREATE POLICY "Users can view own checkins" ON public.daily_checkins FOR SELECT USING (requesting_user_id() = user_id::text);
DROP POLICY IF EXISTS "Users can insert own checkins" ON public.daily_checkins;
CREATE POLICY "Users can insert own checkins" ON public.daily_checkins FOR INSERT WITH CHECK (requesting_user_id() = user_id::text);
DROP POLICY IF EXISTS "Users can update own checkins" ON public.daily_checkins;
CREATE POLICY "Users can update own checkins" ON public.daily_checkins FOR UPDATE USING (requesting_user_id() = user_id::text) WITH CHECK (requesting_user_id() = user_id::text);

DROP POLICY IF EXISTS "Users can view own recommendations" ON public.ai_recommendations;
CREATE POLICY "Users can view own recommendations" ON public.ai_recommendations FOR SELECT USING (requesting_user_id() = user_id::text);
DROP POLICY IF EXISTS "Users can insert own recommendations" ON public.ai_recommendations;
CREATE POLICY "Users can insert own recommendations" ON public.ai_recommendations FOR INSERT WITH CHECK (requesting_user_id() = user_id::text);

DROP POLICY IF EXISTS "Users can view own walking history" ON public.walking_step_history;
CREATE POLICY "Users can view own walking history" ON public.walking_step_history FOR SELECT USING (requesting_user_id() = user_id::text);
DROP POLICY IF EXISTS "Users can insert own walking history" ON public.walking_step_history;
CREATE POLICY "Users can insert own walking history" ON public.walking_step_history FOR INSERT WITH CHECK (requesting_user_id() = user_id::text);
DROP POLICY IF EXISTS "Users can update own walking history" ON public.walking_step_history;
CREATE POLICY "Users can update own walking history" ON public.walking_step_history FOR UPDATE USING (requesting_user_id() = user_id::text) WITH CHECK (requesting_user_id() = user_id::text);
