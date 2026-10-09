-- Preserve existing wellness data while adding ordered daily check-in vectors,
-- richer recommendations, and cloud-backed walking history.

CREATE OR REPLACE FUNCTION public.requesting_user_id()
RETURNS TEXT AS $$
SELECT COALESCE((auth.jwt() ->> 'sub'), (auth.uid())::text);
$$ LANGUAGE sql STABLE;

ALTER TABLE public.daily_checkins
    ADD COLUMN IF NOT EXISTS dimensions JSONB,
    ADD COLUMN IF NOT EXISTS dimension_names JSONB;

UPDATE public.daily_checkins
SET dimensions = to_jsonb(string_to_array(csv_dimensions, ',')::INTEGER[])
WHERE dimensions IS NULL
  AND csv_dimensions ~ '^([1-9]|10)(,([1-9]|10)){6}$';

UPDATE public.daily_checkins
SET dimension_names = to_jsonb(ARRAY[
    'happiness', 'anxiety_tension', 'physical_energy', 'focus_clarity',
    'food_nutrition', 'sleep', 'hydration'
])
WHERE dimension_names IS NULL AND dimensions IS NOT NULL
  AND CASE WHEN jsonb_typeof(dimensions) = 'array'
      THEN jsonb_array_length(dimensions) = 7 ELSE FALSE END;

ALTER TABLE public.ai_recommendations
    ADD COLUMN IF NOT EXISTS checkin_id UUID REFERENCES public.daily_checkins(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS identified_issue TEXT,
    ADD COLUMN IF NOT EXISTS remedy TEXT,
    ADD COLUMN IF NOT EXISTS practice_actions JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN IF NOT EXISTS color_state TEXT,
    ADD COLUMN IF NOT EXISTS youtube_song_url TEXT;

CREATE TABLE IF NOT EXISTS public.walking_step_history (
    user_id TEXT NOT NULL,
    activity_date DATE NOT NULL,
    steps INTEGER NOT NULL CHECK (steps >= 0),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT TIMEZONE('utc'::text, NOW()),
    PRIMARY KEY (user_id, activity_date)
);

ALTER TABLE public.walking_step_history ENABLE ROW LEVEL SECURITY;
GRANT SELECT, INSERT, UPDATE ON public.walking_step_history TO anon, authenticated;
GRANT SELECT, INSERT, UPDATE ON public.daily_checkins TO anon, authenticated;
GRANT SELECT, INSERT ON public.ai_recommendations TO anon, authenticated;

DROP POLICY IF EXISTS "Users can view own checkins" ON public.daily_checkins;
CREATE POLICY "Users can view own checkins"
    ON public.daily_checkins FOR SELECT
    USING (requesting_user_id() = user_id);

DROP POLICY IF EXISTS "Users can insert own checkins" ON public.daily_checkins;
CREATE POLICY "Users can insert own checkins"
    ON public.daily_checkins FOR INSERT
    WITH CHECK (requesting_user_id() = user_id);

DROP POLICY IF EXISTS "Users can view own walking history" ON public.walking_step_history;
CREATE POLICY "Users can view own walking history"
    ON public.walking_step_history FOR SELECT
    USING (requesting_user_id() = user_id);

DROP POLICY IF EXISTS "Users can insert own walking history" ON public.walking_step_history;
CREATE POLICY "Users can insert own walking history"
    ON public.walking_step_history FOR INSERT
    WITH CHECK (requesting_user_id() = user_id);

DROP POLICY IF EXISTS "Users can update own walking history" ON public.walking_step_history;
CREATE POLICY "Users can update own walking history"
    ON public.walking_step_history FOR UPDATE
    USING (requesting_user_id() = user_id)
    WITH CHECK (requesting_user_id() = user_id);

DROP POLICY IF EXISTS "Users can view own recommendations" ON public.ai_recommendations;
CREATE POLICY "Users can view own recommendations"
    ON public.ai_recommendations FOR SELECT
    USING (requesting_user_id() = user_id);

DROP POLICY IF EXISTS "Users can insert own recommendations" ON public.ai_recommendations;
CREATE POLICY "Users can insert own recommendations"
    ON public.ai_recommendations FOR INSERT
    WITH CHECK (requesting_user_id() = user_id);

DROP POLICY IF EXISTS "Users can update own checkins" ON public.daily_checkins;
CREATE POLICY "Users can update own checkins"
    ON public.daily_checkins FOR UPDATE
    USING (requesting_user_id() = user_id)
    WITH CHECK (requesting_user_id() = user_id);
