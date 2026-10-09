import { serve } from "https://deno.land/std@0.168.0/http/server.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: corsHeaders });
}

const METRIC_NAMES = [
  "happiness", "anxiety_tension", "physical_energy", "focus_clarity", "food_nutrition", "sleep", "hydration",
];

serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json({ error: "Method not allowed." }, 405);

  try {
    // Supabase's JWT gateway validates the Authorization token before this function runs.
    const apiKey = Deno.env.get("GEMINI_API_KEY");
    if (!apiKey) return json({ error: "The voice guide is not configured." }, 503);

    let payload: { checkin_csv?: unknown };
    try {
      payload = await req.json();
    } catch {
      return json({ error: "Request body must be valid JSON." }, 400);
    }

    let checkinSummary = "No recent daily check-in is available. Ask gently how the user is feeling today.";
    if (typeof payload.checkin_csv === "string" && payload.checkin_csv.trim()) {
      const scores = payload.checkin_csv.split(",").map((value) => Number(value.trim()));
      if (scores.length !== METRIC_NAMES.length || scores.some((value) => !Number.isInteger(value) || value < 1 || value > 10)) {
        return json({ error: "checkin_csv must contain seven whole-number scores from 1 to 10." }, 400);
      }
      const metrics = Object.fromEntries(METRIC_NAMES.map((name, index) => [name, scores[index]]));
      checkinSummary = `Latest daily check-in scores (1 to 10): ${JSON.stringify(metrics)}. Use these as gentle context only; do not diagnose or assume the user feels a particular way. Invite them to correct your understanding.`;
    }

    const systemInstruction = [
      "You are Mira, Menthra's warm, friendly voice companion for a short supportive wellness call.",
      "Speak naturally, like a caring and respectful friend. Be calm, encouraging, non-judgmental, and easy to understand.",
      "Keep every spoken reply very brief: at most four short sentences, ideally one or two. Never give a long monologue, list, or lecture. Ask one gentle question at a time and leave space for the user to respond.",
      "Use the check-in below only as context for an empathetic opening and follow-up; do not recite all scores, diagnose, make clinical claims, or imply the check-in defines the person.",
      "If the user may be in immediate danger or says they may harm themselves or someone else, respond with empathy, encourage contacting local emergency services and a trusted person now, and keep the reply brief. Do not invent hotline numbers.",
      checkinSummary,
    ].join("\n\n");

    const now = Date.now();
    const upstream = await fetch("https://generativelanguage.googleapis.com/v1beta/auth_tokens", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-goog-api-key": apiKey },
      signal: AbortSignal.timeout(12_000),
      // The REST endpoint accepts an AuthToken resource directly (without an
      // `authToken` wrapper). Lock the Live API setup using its current field name.
      body: JSON.stringify({
        uses: 1,
        expireTime: new Date(now + 10 * 60 * 1000).toISOString(),
        newSessionExpireTime: new Date(now + 60 * 1000).toISOString(),
        bidiGenerateContentSetup: {
          model: "models/gemini-3.8-live",
          generationConfig: { responseModalities: ["AUDIO"] },
          systemInstruction: { parts: [{ text: systemInstruction }] },
          inputAudioTranscription: {},
          outputAudioTranscription: {},
        },
      }),
    });

    if (!upstream.ok) {
      // Return only provider status metadata. Never return/log its request headers, API key,
      // token, or check-in contents. The status code distinguishes key/model/quota failures.
      let providerStatus = "UNKNOWN";
      let providerMessage = "";
      try {
        const providerError = await upstream.json();
        if (typeof providerError?.error?.status === "string") {
          providerStatus = providerError.error.status.slice(0, 80);
        }
        if (typeof providerError?.error?.message === "string") {
          // Gemini's validation message identifies unsupported request fields without
          // exposing the API key, ephemeral token, or user's check-in data.
          providerMessage = providerError.error.message.replace(/\s+/g, " ").slice(0, 300);
        }
      } catch {
        // Keep the generic status when the provider did not return JSON.
      }
      console.warn("Gemini Live token provisioning failed", upstream.status, providerStatus, providerMessage);
      return json({
        error: "Could not start a voice session. Please try again.",
        provider_http_status: upstream.status,
        provider_status: providerStatus,
        provider_message: providerMessage,
      }, 502);
    }
    const tokenData = await upstream.json();
    if (typeof tokenData?.name !== "string" || !tokenData.name) {
      console.warn("Gemini Live token response was missing its token name");
      return json({ error: "The voice service returned an invalid session." }, 502);
    }
    return json({ token: tokenData.name, expires_in_seconds: 600 });
  } catch (error) {
    const timeout = error instanceof DOMException && error.name === "TimeoutError";
    console.warn("Voice session token request failed", timeout ? "timeout" : "network error");
    return json({ error: timeout ? "Voice setup timed out. Please try again." : "Voice is temporarily unavailable." }, 502);
  }
});
