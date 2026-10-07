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
    const { csv_dimensions } = await req.json();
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
      "mood",
      "anxiety",
      "energy",
      "focus",
      "appetite",
      "motivation",
      "stress",
      "creativity",
      "hydration",
    ];
    const metricValues = typeof csv_dimensions === "string"
      ? csv_dimensions.split(",").map((value: string) => Number(value.trim()))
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
            "csv_dimensions must contain nine whole-number metrics from 1 to 10.",
        }),
        {
          headers: { ...corsHeaders, "Content-Type": "application/json" },
          status: 400,
        },
      );
    }
    const metrics = Object.fromEntries(
      metricNames.map((name, index) => [name, metricValues[index]]),
    );

    const systemPrompt =
      `You are Intra's supportive wellness check-in practice planner. Analyze these 1-10 metrics: ${
        JSON.stringify(metrics)
      }.

Available in-app practices (choose only from this catalog):
- ANXIETY_BREATHE: guided 4-7-8 breathing for elevated anxiety.
- STRESS_GROUNDING: sensory grounding paired with slow breathing for elevated stress.
- ENERGY_BOOST: a gentle five-minute micro-task for low energy or motivation.
- FOCUS_TIMER: a five-minute single-task focus session for low focus.
- HYDRATION_RITUAL: mindful water-glass logging for low hydration.
- MOOD_REFLECT: a private reflection for low mood, appetite, or creativity.

Return a prioritized plan of one to three distinct, relevant practices, not every practice by default. A score of 8-10 in anxiety or stress is an urgent support need; a score of 1-3 in mood, energy, focus, appetite, motivation, creativity, or hydration is a strong support need; scores 4-5 in those dimensions and 6-7 in anxiety/stress may be included when they are among the user's strongest needs. Address the strongest need first (for example, high anxiety before low motivation). Use contiguous priority numbers starting at 1, where 1 is the first and highest priority, and order the array by ascending priority. Combine related low mood/appetite/creativity needs into one MOOD_REFLECT action. If no metric stands out, offer one MOOD_REFLECT action as a gentle check-in.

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
                      "ANXIETY_BREATHE",
                      "STRESS_GROUNDING",
                      "ENERGY_BOOST",
                      "FOCUS_TIMER",
                      "HYDRATION_RITUAL",
                      "MOOD_REFLECT",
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
    const allowedPracticeTypes = new Set([
      "ANXIETY_BREATHE",
      "STRESS_GROUNDING",
      "ENERGY_BOOST",
      "FOCUS_TIMER",
      "HYDRATION_RITUAL",
      "MOOD_REFLECT",
    ]);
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
          !allowedPracticeTypes.has(practice?.practice_type) ||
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

    return new Response(JSON.stringify(aiResponse), {
      headers: { ...corsHeaders, "Content-Type": "application/json" },
      status: 200,
    });
  } catch (error) {
    return new Response(JSON.stringify({ error: error.message }), {
      headers: { ...corsHeaders, "Content-Type": "application/json" },
      status: 500,
    });
  }
});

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
