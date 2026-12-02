import { serve } from "https://deno.land/std@0.168.0/http/server.ts";

serve(() => new Response(JSON.stringify({
  error: "Voice sessions now use the authenticated voice relay.",
}), {
  status: 410,
  headers: { "Content-Type": "application/json; charset=utf-8" },
}));
