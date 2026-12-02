import { serve } from "https://deno.land/std@0.168.0/http/server.ts";
import { authorizeAIRequest } from "../_shared/ai-security.ts";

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
    const auth = await authorizeAIRequest(req, "chat-guide");
    if (auth instanceof Response) return auth;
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

    const geminiPayload = {
      systemInstruction: {
        parts: [{
          text:
            `You are Menthra, Intra's warm, practical wellness chatbot. Talk naturally, like a thoughtful person in a conversation. Answer the user's actual message directly and keep the response clear, empathetic, and appropriately concise. Do not format the reply as a report, and do not use labels such as Problem, Solution, or Summary, or bullet points unless the user asks for them. Do not diagnose, claim to replace professional care, or promise a health outcome. Respect the user's context and avoid repeating private details unnecessarily. If the user describes imminent danger or intent to harm themselves or someone else, prioritize immediate safety: encourage contacting local emergency services or a trusted person now and moving to a safer place; do not invent hotline numbers. Put the complete natural-language reply in the answer field.`,
        }],
      },
      contents: [{ role: "user", parts: [{ text: userMessage.trim() }] }],
      generationConfig: {
        responseMimeType: "application/json",
        responseSchema: {
          type: "OBJECT",
          properties: {
            answer: { type: "STRING" },
          },
          required: ["answer"],
        },
      },
    };

    // Use the low-cost stable model first. Fall back if a model is unavailable,
    // rate-limited, overloaded, times out, or returns malformed structured JSON.
    const modelIds = ["gemini-3.5-flash-lite", "gemini-3.1-flash-lite"];
    let answer: string | null = null;
    let lastFailure = "unavailable";

    for (const modelId of modelIds) {
      try {
        const upstream = await fetch(
          `https://generativelanguage.googleapis.com/v1beta/models/${modelId}:generateContent`,
          {
            method: "POST",
            headers: { "Content-Type": "application/json", "x-goog-api-key": apiKey },
            signal: AbortSignal.timeout(18_000),
            body: JSON.stringify(geminiPayload),
          },
        );

        if (!upstream.ok) {
          // Never log prompts, API keys, or raw upstream bodies.
          console.warn("Gemini model request failed", modelId, upstream.status);
          lastFailure = `upstream_${upstream.status}`;
          continue;
        }

        const upstreamData = await upstream.json();
        const candidateText = upstreamData?.candidates?.[0]?.content?.parts?.[0]
          ?.text;
        if (typeof candidateText !== "string") {
          lastFailure = "empty_candidate";
          continue;
        }

        let parsed: { answer?: unknown };
        try {
          parsed = JSON.parse(candidateText);
        } catch {
          lastFailure = "invalid_json";
          continue;
        }

        if (
          typeof parsed.answer === "string" &&
          parsed.answer.trim() && parsed.answer.length <= 3500
        ) {
          answer = parsed.answer.trim();
          break;
        }
        lastFailure = "invalid_schema";
      } catch (error) {
        lastFailure = error instanceof DOMException &&
            error.name === "TimeoutError"
          ? "timeout"
          : "network_error";
        console.warn("Gemini model attempt failed", modelId, lastFailure);
      }
    }

    if (!answer) {
      console.warn("All Gemini chat models failed", lastFailure);
      return json({
        error: "The AI guide is temporarily busy. Please try again shortly.",
      }, 503);
    }

    return json({
      answer,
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
