import { authorizeAIRequest, securityError } from "../_shared/ai-security.ts";

const METRIC_NAMES = ["happiness", "anxiety_tension", "physical_energy", "focus_clarity", "food_nutrition", "sleep", "hydration"];

Deno.serve(async (req) => {
  if (req.method !== "GET" || req.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
    return securityError(400, "A WebSocket connection is required.");
  }
  const protocols = (req.headers.get("Sec-WebSocket-Protocol") ?? "").split(",").map((p) => p.trim());
  const bearerProtocol = protocols.find((p) => p.startsWith("bearer."));
  const token = bearerProtocol?.slice("bearer.".length);
  const auth = await authorizeAIRequest(req, "voice-ai-relay", token);
  if (auth instanceof Response) return auth;
  const key = Deno.env.get("GEMINI_API_KEY");
  if (!key) return securityError(503, "The voice service is not configured.");

  const { socket: client, response } = Deno.upgradeWebSocket(req, { protocol: "intra-wellness-ai" });
  let upstream: WebSocket | null = null;
  let keepAlive: Promise<void>;
  keepAlive = new Promise((resolve) => {
    let initialized = false;
    const pending: string[] = [];
    client.onmessage = (event) => {
      if (typeof event.data !== "string") { client.close(1003, "Text frames required"); return; }
      if (!initialized) {
        initialized = true;
        try {
          const initial = JSON.parse(event.data)?.intra_init;
          const csv = typeof initial?.checkin_csv === "string" ? initial.checkin_csv : "";
          let context = "No recent daily check-in is available. Ask gently how the user is feeling today.";
          if (csv) {
            const scores = csv.split(",").map((v: string) => Number(v.trim()));
            if (scores.length !== 7 || scores.some((v: number) => !Number.isInteger(v) || v < 1 || v > 10)) {
              client.close(1008, "Invalid check-in data"); return;
            }
            context = `Latest daily check-in scores (1 to 10): ${JSON.stringify(Object.fromEntries(METRIC_NAMES.map((name, i) => [name, scores[i]])))}. Use these only as gentle context; do not diagnose or assume how the user feels.`;
          }
          upstream = new WebSocket(`wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=${encodeURIComponent(key)}`);
          upstream.onopen = () => {
            upstream?.send(JSON.stringify({ setup: { model: "models/gemini-3.8-live", generationConfig: { responseModalities: ["AUDIO"] }, inputAudioTranscription: {}, outputAudioTranscription: {}, systemInstruction: { parts: [{ text: ["You are Mira, Intra's warm, friendly voice companion for a short supportive wellness call. Speak naturally and briefly, at most four short sentences. Ask one gentle question at a time. Never diagnose or make clinical claims. If the user may be in immediate danger, encourage local emergency services and a trusted person now. Do not invent hotline numbers.", context].join("\n\n") }] } } }));
            for (const message of pending) upstream?.send(message);
            pending.length = 0;
          };
          upstream.onmessage = (message) => { if (client.readyState === WebSocket.OPEN) client.send(message.data); };
          upstream.onerror = () => { if (client.readyState === WebSocket.OPEN) client.close(1011, "Voice provider unavailable"); };
          upstream.onclose = () => { if (client.readyState === WebSocket.OPEN) client.close(1000, "Voice session ended"); };
        } catch { client.close(1008, "Invalid session initialization"); }
        return;
      }
      if (!upstream || upstream.readyState === WebSocket.CONNECTING) pending.push(event.data);
      else if (upstream.readyState === WebSocket.OPEN) upstream.send(event.data);
    };
    client.onclose = () => { if (upstream && upstream.readyState < WebSocket.CLOSING) upstream.close(1000); resolve(); };
    client.onerror = () => { if (upstream && upstream.readyState < WebSocket.CLOSING) upstream.close(1011); resolve(); };
  });
  EdgeRuntime.waitUntil(keepAlive);
  return response;
});
