import { serve } from "https://deno.land/std@0.168.0/http/server.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, OPTIONS",
};

serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "GET") return json({ error: "Only GET is supported." }, 405);

  const clientId = Deno.env.get("JAMENDO_CLIENT_ID");
  if (!clientId) return json({ error: "JAMENDO_CLIENT_ID is not configured." }, 503);

  try {
    const incoming = new URL(req.url);
    const mode = incoming.searchParams.get("mode") ?? "search";
    const endpoint = mode === "similar" ? "tracks/similar" : "tracks";
    const params = new URLSearchParams({
      client_id: clientId,
      format: "json",
      limit: "30",
      audioformat: "mp31",
      include: "lyrics licenses musicinfo",
    });

    if (mode === "similar") {
      const id = incoming.searchParams.get("id");
      if (!id || !/^\d+$/.test(id)) return json({ error: "A numeric Jamendo track id is required." }, 400);
      params.set("id", id);
    } else {
      const query = (incoming.searchParams.get("q") ?? "").trim();
      if (query) params.set("search", query.slice(0, 120));
      else params.set("order", "popularity_total");
    }

    const upstream = await fetch(`https://api.jamendo.com/v3.0/${endpoint}/?${params.toString()}`, {
      headers: { "Accept": "application/json" },
      signal: AbortSignal.timeout(12000),
    });
    const payload = await upstream.text();
    let parsed: { headers?: { status?: string; error_message?: string } } | null = null;
    try { parsed = JSON.parse(payload); } catch { /* Preserve upstream status handling below. */ }
    if (!upstream.ok || (parsed?.headers?.status && parsed.headers.status !== "success")) {
      const providerError = parsed?.headers?.error_message || `Jamendo returned HTTP ${upstream.status}.`;
      return json({ error: providerError }, upstream.ok ? 502 : upstream.status);
    }
    return new Response(payload, {
      status: 200,
      headers: { ...corsHeaders, "Content-Type": "application/json", "Cache-Control": "public, max-age=30" },
    });
  } catch (error) {
    console.error("Jamendo catalog proxy failed", error);
    return json({ error: "The Jamendo catalog is temporarily unavailable." }, 502);
  }
});

function json(value: Record<string, string>, status: number) {
  return new Response(JSON.stringify(value), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}
