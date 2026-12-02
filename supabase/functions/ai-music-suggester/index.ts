import { serve } from "https://deno.land/std@0.168.0/http/server.ts";
import { authorizeAIRequest } from "../_shared/ai-security.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers":
    "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, GET, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};

interface SongSuggestion {
  title: string;
  artist: string;
  url: string;
  youtube_id: string;
  thumbnail: string;
}

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: corsHeaders });
}

function getQueryValue(value: unknown): string {
  if (typeof value === "string") return value.trim();
  return value == null ? "" : String(value).trim();
}

async function readQuery(req: Request): Promise<string> {
  const url = new URL(req.url);
  for (const key of ["query", "q", "song"]) {
    const value = url.searchParams.get(key)?.trim();
    if (value) return value;
  }

  const raw = await req.text();
  if (!raw.trim()) return "";
  try {
    const payload: unknown = JSON.parse(raw);
    if (typeof payload === "string") return payload.trim();
    if (!payload || typeof payload !== "object") return "";
    const body = payload as Record<string, unknown>;
    for (const key of ["query", "song", "q", "search", "user_message", "text"]) {
      const value = getQueryValue(body[key]);
      if (value) return value;
    }
    return "";
  } catch {
    return raw.trim();
  }
}

function normalizeSong(value: unknown): SongSuggestion | null {
  if (!value || typeof value !== "object") return null;
  const song = value as Record<string, unknown>;
  const title = typeof song.title === "string" ? song.title.trim() : "";
  const artist = typeof song.artist === "string" ? song.artist.trim() : "";
  const youtubeId = typeof song.youtube_id === "string" ? song.youtube_id.trim() : "";
  if (!title || !artist || title.length > 240 || artist.length > 160) return null;
  if (!/^[A-Za-z0-9_-]{11}$/.test(youtubeId)) return null;

  const rawUrl = typeof song.url === "string" ? song.url.trim() : "";
  if (rawUrl) {
    try {
      const url = new URL(rawUrl);
      const host = url.hostname.toLowerCase();
      const allowedHosts = new Set(["youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be"]);
      const idFromUrl = host === "youtu.be"
        ? url.pathname.split("/").filter(Boolean)[0]
        : url.searchParams.get("v") ?? url.pathname.match(/^\/(?:embed|shorts)\/([^/?]+)/)?.[1];
      if (url.protocol !== "https:" || !allowedHosts.has(host) || idFromUrl !== youtubeId) return null;
    } catch {
      return null;
    }
  }

  return {
    title,
    artist,
    url: `https://www.youtube.com/watch?v=${youtubeId}`,
    youtube_id: youtubeId,
    thumbnail: `https://img.youtube.com/vi/${youtubeId}/hqdefault.jpg`,
  };
}

serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "GET" && req.method !== "POST") {
    return json({ error: "Method not allowed. Use GET or POST." }, 405);
  }

  try {
    const auth = await authorizeAIRequest(req, "ai-music-suggester");
    if (auth instanceof Response) return auth;
    const query = await readQuery(req);
    if (!query || query.length > 160) {
      return json({ error: "Please provide a song query between 1 and 160 characters." }, 400);
    }
    const apiKey = Deno.env.get("GEMINI_API_KEY");
    if (!apiKey) {
      return json({ error: "GEMINI_API_KEY is not configured on the Supabase Edge Function." }, 500);
    }

    const systemPrompt = `You are an AI music recommendation expert for the Intra Wellness music player. Return exactly 25 distinct songs: the requested song or closest real match first, followed by 24 similar songs. For every song, provide its real title, primary artist, a valid 11-character YouTube video ID for that exact song, a canonical HTTPS watch URL using that same ID, and the YouTube thumbnail URL using that same ID. Do not invent, guess, reuse, or substitute video IDs. If you cannot provide exactly 25 distinct real videos with IDs you know to be correct, say so in the response rather than making up IDs.`;
    const userPrompt = `Create the requested song and 24 similar-song recommendations for this query: ${JSON.stringify(query)}. Return only the requested JSON object.`;
    const geminiPayload = {
      systemInstruction: { parts: [{ text: systemPrompt }] },
      contents: [{ role: "user", parts: [{ text: userPrompt }] }],
      generationConfig: {
        responseMimeType: "application/json",
        responseSchema: {
          type: "OBJECT",
          properties: {
            requested_song: { type: "STRING" },
            songs: {
              type: "ARRAY",
              minItems: 25,
              maxItems: 25,
              items: {
                type: "OBJECT",
                properties: {
                  title: { type: "STRING" },
                  artist: { type: "STRING" },
                  url: { type: "STRING" },
                  youtube_id: { type: "STRING" },
                  thumbnail: { type: "STRING" },
                },
                required: ["title", "artist", "url", "youtube_id", "thumbnail"],
              },
            },
          },
          required: ["requested_song", "songs"],
        },
      },
    };

    let songs: SongSuggestion[] | null = null;
    let lastStatus = 503;
    const modelIds = ["gemini-3.8-flash", "gemini-3.5-flash-lite"];
    for (const modelId of modelIds) {
      let upstream: Response;
      try {
        upstream = await fetch(
          `https://generativelanguage.googleapis.com/v1beta/models/${modelId}:generateContent`,
          {
            method: "POST",
            headers: { "Content-Type": "application/json", "x-goog-api-key": apiKey },
            signal: AbortSignal.timeout(25_000),
            body: JSON.stringify(geminiPayload),
          },
        );
      } catch (error) {
        console.warn(`Gemini request failed for ${modelId}:`, String(error));
        continue;
      }
      lastStatus = upstream.status;
      if (!upstream.ok) {
        console.warn(`Gemini returned HTTP ${upstream.status} for ${modelId}.`);
        if (upstream.status !== 429 && upstream.status !== 503) break;
        continue;
      }

      try {
        const upstreamData = await upstream.json();
        const candidateText = upstreamData?.candidates?.[0]?.content?.parts?.[0]?.text;
        if (typeof candidateText !== "string") continue;
        const parsed = JSON.parse(candidateText);
        if (!Array.isArray(parsed?.songs) || parsed.songs.length !== 25) continue;
        const normalized = parsed.songs.map(normalizeSong);
        if (normalized.some((song: SongSuggestion | null) => song === null)) continue;
        const validSongs = normalized as SongSuggestion[];
        if (new Set(validSongs.map((song) => song.youtube_id)).size !== 25) continue;
        songs = validSongs;
        break;
      } catch (error) {
        console.warn(`Could not validate Gemini response for ${modelId}:`, String(error));
      }
    }

    if (!songs) {
      return json({
        error: "Gemini did not return exactly 25 distinct songs with valid YouTube ID and URL formats. Try another query.",
        upstream_status: lastStatus,
      }, 503);
    }

    return json({ requested_song: query, query, total_count: songs.length, songs });
  } catch (error) {
    console.error("Unhandled error in ai-music-suggester:", error);
    return json({ error: "Internal error in the AI music recommender." }, 500);
  }
});
