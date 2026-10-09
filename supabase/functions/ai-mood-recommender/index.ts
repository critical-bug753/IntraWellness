import { serve } from "https://deno.land/std@0.168.0/http/server.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers":
    "authorization, x-client-info, apikey, content-type",
};

serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  try {
    const requestBody = await req.json();
    const { user_id, reflection_text } = requestBody;
    const apiKey = Deno.env.get("GEMINI_API_KEY");

    if (!apiKey) {
      return new Response(
        JSON.stringify({
          error: "GEMINI_API_KEY is not configured for this Edge Function.",
        }),
        {
          headers: { ...corsHeaders, "Content-Type": "application/json" },
          status: 500,
        },
      );
    }

    const metricNames = [
      "happiness",
      "anxiety_tension",
      "physical_energy",
      "focus_clarity",
      "food_nutrition",
      "sleep",
      "hydration",
    ];
    const metricValues = Array.isArray(requestBody.dimensions)
      ? requestBody.dimensions.map((value: unknown) =>
        typeof value === "number" ? value : Number.NaN
      )
      : typeof requestBody.csv_dimensions === "string"
      ? requestBody.csv_dimensions.split(",").map((value: string) =>
        Number(value.trim())
      )
      : [];
    if (
      metricValues.length !== metricNames.length ||
      metricValues.some((value: number) =>
        !Number.isInteger(value) || value < 1 || value > 10
      )
    ) {
      return new Response(
        JSON.stringify({
          error:
            "dimensions must contain seven ordered whole-number scores from 1 to 10.",
        }),
        {
          headers: { ...corsHeaders, "Content-Type": "application/json" },
          status: 400,
        },
      );
    }
    if (
      requestBody.dimension_names !== undefined &&
      (!Array.isArray(requestBody.dimension_names) ||
        JSON.stringify(requestBody.dimension_names) !==
          JSON.stringify(metricNames))
    ) {
      return jsonResponse({
        error: "dimension_names must use the supported seven-dimension order.",
        expected_order: metricNames,
      }, 400);
    }
    if (
      typeof requestBody.csv_dimensions === "string" &&
      requestBody.csv_dimensions.split(",").map((value: string) =>
          Number(value.trim())
        ).join(",") !== metricValues.join(",")
    ) {
      return jsonResponse({
        error:
          "csv_dimensions and dimensions must contain the same ordered values.",
      }, 400);
    }
    const metrics = Object.fromEntries(
      metricNames.map((name, index) => [name, metricValues[index]]),
    );
    if (
      typeof user_id !== "string" || user_id.trim().length < 2 ||
      user_id.length > 255
    ) {
      return jsonResponse({
        error: "A valid user_id is required to save the check-in.",
      }, 400);
    }
    const authorization = req.headers.get("Authorization");
    const authenticatedUserId = jwtSubject(authorization);
    if (!authenticatedUserId || authenticatedUserId !== user_id) {
      return jsonResponse({
        error: "The authenticated user does not match user_id.",
      }, 403);
    }

    const supabaseUrl = Deno.env.get("SUPABASE_URL");
    const supabaseAnonKey = Deno.env.get("SUPABASE_ANON_KEY");
    if (!supabaseUrl || !supabaseAnonKey || !authorization) {
      return jsonResponse(
        { error: "Supabase storage is not configured." },
        500,
      );
    }

    const csvDimensions = metricValues.join(",");
    const checkinResponse = await fetch(
      `${supabaseUrl}/rest/v1/daily_checkins?select=id`,
      {
        method: "POST",
        headers: {
          apikey: supabaseAnonKey,
          Authorization: authorization,
          "Content-Type": "application/json",
          Prefer: "return=representation",
        },
        body: JSON.stringify([{
          user_id,
          csv_dimensions: csvDimensions,
          dimensions: metricValues,
          dimension_names: metricNames,
          reflection_text: typeof reflection_text === "string"
            ? reflection_text.slice(0, 2000)
            : null,
        }]),
      },
    );
    const checkinResponseText = await checkinResponse.text();
    let checkinResponseBody: any = null;
    try {
      checkinResponseBody = checkinResponseText
        ? JSON.parse(checkinResponseText)
        : null;
    } catch {
      checkinResponseBody = null;
    }
    const checkinRows = checkinResponse.ok ? checkinResponseBody : null;
    const checkinId =
      Array.isArray(checkinRows) && typeof checkinRows[0]?.id === "string"
        ? checkinRows[0].id
        : null;
    if (!checkinResponse.ok || !checkinId) {
      console.error(
        "Could not persist daily check-in",
        checkinResponse.status,
        checkinResponseBody ?? checkinResponseText.slice(0, 500),
      );
      return jsonResponse(
        {
          error: "The daily check-in could not be saved.",
          database_status: checkinResponse.status,
          database_code: typeof checkinResponseBody?.code === "string"
            ? checkinResponseBody.code
            : undefined,
          database_message: typeof checkinResponseBody?.message === "string"
            ? checkinResponseBody.message.slice(0, 240)
            : undefined,
        },
        502,
      );
    }

    const systemPrompt =
      `You are Intra's supportive wellness check-in practice planner. Analyze these seven 1-10 metrics: ${
        JSON.stringify(metrics)
      }.

Available practices from the Practices page (choose only from this catalog):
- BREATHING: “Breathe, Calm, Repeat” guided breathing; recommend for anxiety or tension.
- MEDITATION: “5 Minutes Meditate” guided five-minute settling practice; recommend for focus, sleep, or overload.
- WALKING: “Walking” gentle movement practice; recommend for low energy or to reset attention.
- MIRA_CALL: “MIRA” voice companion; recommend for a supportive spoken check-in.
- MENTHRA_CHAT: “MENTHRA” chat companion; recommend for reflection, low happiness, or food/nutrition concerns.
- ALARM: “Alarm” reminder setup; recommend only when a gentle routine or hydration reminder would help.

Return a prioritized plan of one to three distinct, relevant practices, not every practice by default. A score of 8-10 in anxiety_tension is an urgent support need; a score of 1-3 in happiness, physical_energy, focus_clarity, food_nutrition, sleep, or hydration is a strong support need. Address the strongest need first. Use contiguous priority numbers starting at 1, where 1 is the first and highest priority, and order the array by ascending priority. Do not recommend a practice outside the listed Practices page. Use MENTHRA_CHAT or MIRA_CALL for supportive check-ins where no direct practice fits. If no metric stands out, offer one MENTHRA_CHAT action as a gentle check-in.

Each practice must have a concise title, identify the metric need it addresses, and give a short, actionable invitation consistent with that in-app activity. Also choose one real, calming or focus-oriented YouTube music video that fits the plan and return its canonical watch URL (https://www.youtube.com/watch?v=VIDEO_ID). Do not invent an ID; use a well-known video only when you are confident the URL is valid. The top-level identified_issue and remedy should summarize the prioritized plan. Do not diagnose, promise a health outcome, or invent practice types. Set color_state to exactly one of flourishing, calm, steady, tender, sleepy.`;

    const geminiPayload = {
      contents: [{ parts: [{ text: systemPrompt }] }],
      generationConfig: {
        responseMimeType: "application/json",
        responseSchema: {
          type: "OBJECT",
          properties: {
            identified_issue: { type: "STRING" },
            remedy: { type: "STRING" },
            youtube_song_url: {
              type: "STRING",
              description:
                "Valid YouTube URL for a calming/focus song matching the remedy",
            },
            color_state: {
              type: "STRING",
              enum: ["flourishing", "calm", "steady", "tender", "sleepy"],
            },
            practices: {
              type: "ARRAY",
              items: {
                type: "OBJECT",
                properties: {
                  priority: { type: "INTEGER" },
                  title: { type: "STRING" },
                  issue: { type: "STRING" },
                  remedy: { type: "STRING" },
                  practice_type: {
                    type: "STRING",
                    enum: [
                      "BREATHING",
                      "MEDITATION",
                      "WALKING",
                      "MIRA_CALL",
                      "MENTHRA_CHAT",
                      "ALARM",
                    ],
                  },
                },
                required: [
                  "priority",
                  "title",
                  "issue",
                  "remedy",
                  "practice_type",
                ],
              },
            },
          },
          required: [
            "identified_issue",
            "remedy",
            "youtube_song_url",
            "color_state",
            "practices",
          ],
        },
      },
    };

    // Gemini can temporarily return 429/503 when a model is overloaded.
    // Retry once using Google's lower-latency stable Flash-Lite model.
    const modelIds = ["gemini-3.8-flash", "gemini-3.5-flash-lite"];
    let data: any = null;
    let lastUpstreamStatus = 502;
    let lastUpstreamResponse: unknown = null;
    for (const modelId of modelIds) {
      let response: Response;
      try {
        response = await fetch(
          `https://generativelanguage.googleapis.com/v1beta/models/${modelId}:generateContent?key=${apiKey}`,
          {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(geminiPayload),
          },
        );
      } catch (error) {
        lastUpstreamResponse = { error: String(error) };
        continue;
      }

      const responseText = await response.text();
      lastUpstreamStatus = response.status;
      try {
        data = JSON.parse(responseText);
      } catch {
        lastUpstreamResponse = responseText;
        data = null;
      }
      if (
        response.ok && Array.isArray(data?.candidates) &&
        data.candidates[0]?.content?.parts?.[0]?.text
      ) break;

      lastUpstreamResponse = data ?? responseText;
      // Retry only transient capacity/rate-limit errors or a missing candidate.
      if (response.status !== 429 && response.status !== 503 && response.ok) {
        break;
      }
    }

    if (
      !Array.isArray(data?.candidates) ||
      !data.candidates[0]?.content?.parts?.[0]?.text
    ) {
      console.error(
        "Gemini models unavailable",
        lastUpstreamStatus,
        lastUpstreamResponse,
      );
      return new Response(
        JSON.stringify({
          error:
            "AI service is temporarily unavailable. Please try again shortly.",
          upstream_status: lastUpstreamStatus,
        }),
        {
          headers: { ...corsHeaders, "Content-Type": "application/json" },
          status: 503,
        },
      );
    }

    const aiResponse = JSON.parse(data.candidates[0].content.parts[0].text);
    const songUrl = normalizeYouTubeUrl(aiResponse.youtube_song_url);
    // Music is optional; a bad or unavailable link should not invalidate a check-in.
    aiResponse.youtube_song_url = songUrl ?? "";
    const practiceCatalog: Record<string, string> = {
      BREATHING: "Breathe, Calm, Repeat",
      MEDITATION: "5 Minutes Meditate",
      WALKING: "Walking",
      MIRA_CALL: "MIRA",
      MENTHRA_CHAT: "MENTHRA",
      ALARM: "Alarm",
    };
    if (!Array.isArray(aiResponse.practices)) {
      return new Response(
        JSON.stringify({
          error: "Gemini response is missing its prioritized practices list.",
          upstream_response: aiResponse,
        }),
        {
          headers: { ...corsHeaders, "Content-Type": "application/json" },
          status: 502,
        },
      );
    }
    const seenPracticeTypes = new Set<string>();
    aiResponse.practices = aiResponse.practices
      .filter((practice: any) => {
        if (
          !Object.hasOwn(practiceCatalog, practice?.practice_type) ||
          seenPracticeTypes.has(practice.practice_type)
        ) return false;
        seenPracticeTypes.add(practice.practice_type);
        return true;
      })
      .sort((first: any, second: any) =>
        Number(first.priority) - Number(second.priority)
      )
      .slice(0, 3)
      .map((practice: any, index: number) => ({
        ...practice,
        priority: index + 1,
        title: practiceCatalog[practice.practice_type],
        issue: String(
          practice.issue ?? aiResponse.identified_issue ??
            "Daily wellness check-in",
        ).slice(0, 240),
        remedy: String(
          practice.remedy ?? aiResponse.remedy ??
            "Open this practice for a gentle next step.",
        ).slice(0, 500),
      }));
    if (aiResponse.practices.length === 0) {
      return new Response(
        JSON.stringify({
          error: "Gemini response did not contain a supported practice.",
        }),
        {
          headers: { ...corsHeaders, "Content-Type": "application/json" },
          status: 502,
        },
      );
    }

    aiResponse.checkin_id = checkinId;
    const stateHex: Record<string, string> = {
      flourishing: "#10B981",
      calm: "#06B6D4",
      steady: "#2563EB",
      tender: "#F97316",
      sleepy: "#8B5CF6",
    };
    const firstPractice = aiResponse.practices[0];
    const recommendationResponse = await fetch(
      `${supabaseUrl}/rest/v1/ai_recommendations`,
      {
        method: "POST",
        headers: {
          apikey: supabaseAnonKey,
          Authorization: authorization,
          "Content-Type": "application/json",
          Prefer: "return=minimal",
        },
        body: JSON.stringify([{
          user_id,
          checkin_id: checkinId,
          treatment_title: firstPractice.title,
          treatment_description: firstPractice.remedy,
          treatment_type: firstPractice.practice_type,
          music_track_suggestion: aiResponse.youtube_song_url || "",
          identified_issue: String(
            aiResponse.identified_issue ?? "Daily wellness check-in",
          ).slice(0, 500),
          remedy: String(aiResponse.remedy ?? firstPractice.remedy).slice(
            0,
            1000,
          ),
          practice_actions: aiResponse.practices,
          color_state: aiResponse.color_state,
          youtube_song_url: aiResponse.youtube_song_url,
        }]),
      },
    );
    if (!recommendationResponse.ok) {
      console.error(
        "Could not persist AI recommendation",
        recommendationResponse.status,
        await recommendationResponse.text(),
      );
      return jsonResponse(
        { error: "The recommendation could not be saved." },
        502,
      );
    }

    await fetch(
      `${supabaseUrl}/rest/v1/daily_checkins?id=eq.${
        encodeURIComponent(checkinId)
      }`,
      {
        method: "PATCH",
        headers: {
          apikey: supabaseAnonKey,
          Authorization: authorization,
          "Content-Type": "application/json",
          Prefer: "return=minimal",
        },
        body: JSON.stringify({
          ai_color_hex: stateHex[aiResponse.color_state] ?? "#10B981",
          ai_mood_gist: String(
            aiResponse.identified_issue ?? "Daily wellness check-in",
          ).slice(0, 240),
        }),
      },
    );

    return jsonResponse(aiResponse, 200);
  } catch (error) {
    console.error("AI check-in processing failed", error);
    return jsonResponse(
      { error: "Unable to process this check-in right now." },
      500,
    );
  }
});

function jsonResponse(body: unknown, status: number): Response {
  return new Response(JSON.stringify(body), {
    headers: { ...corsHeaders, "Content-Type": "application/json" },
    status,
  });
}

function jwtSubject(authorization: string | null): string | null {
  const token = authorization?.match(/^Bearer\s+(.+)$/i)?.[1];
  if (!token) return null;
  try {
    const payload = token.split(".")[1];
    if (!payload) return null;
    const decoded = atob(payload.replace(/-/g, "+").replace(/_/g, "/"));
    const claims = JSON.parse(decoded);
    return typeof claims.sub === "string" ? claims.sub : null;
  } catch {
    return null;
  }
}

function normalizeYouTubeUrl(value: unknown): string | null {
  if (typeof value !== "string") return null;
  try {
    const url = new URL(value);
    const hostname = url.hostname.toLowerCase();
    const allowedHosts = new Set([
      "youtube.com",
      "www.youtube.com",
      "m.youtube.com",
      "music.youtube.com",
      "youtu.be",
      "youtube-nocookie.com",
      "www.youtube-nocookie.com",
    ]);
    if (url.protocol !== "https:" || !allowedHosts.has(hostname)) return null;
    const videoId = hostname === "youtu.be"
      ? url.pathname.split("/").filter(Boolean)[0]
      : url.searchParams.get("v") ??
        url.pathname.match(/^\/(?:embed|shorts)\/([^/?]+)/)?.[1];
    if (!videoId || !/^[A-Za-z0-9_-]{11}$/.test(videoId)) return null;
    return `https://www.youtube.com/watch?v=${videoId}`;
  } catch {
    return null;
  }
}
