import { serve } from "https://deno.land/std@0.168.0/http/server.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers":
    "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: corsHeaders });
}

serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST") return json({ error: "Method not allowed." }, 405);

  try {
    let payload: unknown;
    try {
      payload = await req.json();
    } catch {
      return json({ error: "Request body must be valid JSON." }, 400);
    }

    const userMessage = (payload as { user_message?: unknown } | null)
      ?.user_message;
    if (
      typeof userMessage !== "string" || userMessage.trim().length < 2 ||
      userMessage.length > 4000
    ) {
      return json({
        error: "user_message must be between 2 and 4000 characters.",
      }, 400);
    }

    const apiKey = Deno.env.get("GEMINI_API_KEY");
    if (!apiKey) {
      return json({ error: "The chat guide is not configured." }, 500);
    }

    const upstream = await fetch(
      `https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=${apiKey}`,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        signal: AbortSignal.timeout(30_000),
        body: JSON.stringify({
          systemInstruction: {
            parts: [{
              text:
                `You are Intra, a warm, practical wellness guide. Reply to the user's concern with one brief, accurate summary and a few concrete, gentle next steps. Do not diagnose, claim to replace professional care, or promise a health outcome. Respect the user's context, avoid judgment, and do not repeat private details unnecessarily. If the user describes imminent danger or intent to harm themselves or someone else, prioritize immediate safety: encourage contacting local emergency services or a trusted person now and moving to a safer place; do not invent hotline numbers. Return only the required JSON fields.`,
            }],
          },
          contents: [{ role: "user", parts: [{ text: userMessage.trim() }] }],
          generationConfig: {
            responseMimeType: "application/json",
            responseSchema: {
              type: "OBJECT",
              properties: {
                problem_identified: { type: "STRING" },
                solution: { type: "STRING" },
              },
              required: ["problem_identified", "solution"],
            },
          },
        }),
      },
    );

    if (!upstream.ok) {
      // Keep the user message and upstream payload out of logs and client errors.
      return json({ error: "The chat guide could not answer right now." }, 502);
    }

    const upstreamData = await upstream.json();
    const candidateText = upstreamData?.candidates?.[0]?.content?.parts?.[0]
      ?.text;
    if (typeof candidateText !== "string") {
      return json({ error: "The chat guide returned no answer." }, 502);
    }

    let answer: { problem_identified?: unknown; solution?: unknown };
    try {
      answer = JSON.parse(candidateText);
    } catch {
      return json(
        { error: "The chat guide returned an unreadable answer." },
        502,
      );
    }

    if (
      typeof answer.problem_identified !== "string" ||
      typeof answer.solution !== "string" ||
      !answer.problem_identified.trim() || !answer.solution.trim() ||
      answer.problem_identified.length > 500 || answer.solution.length > 3000
    ) {
      return json(
        { error: "The chat guide returned an incomplete answer." },
        502,
      );
    }

    return json({
      problem_identified: answer.problem_identified.trim(),
      solution: answer.solution.trim(),
    });
  } catch (error) {
    const isTimeout = error instanceof DOMException &&
      error.name === "TimeoutError";
    return json({
      error: isTimeout
        ? "The chat guide timed out. Please try again."
        : "The chat guide is temporarily unavailable.",
    }, 502);
  }
});
