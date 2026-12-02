import { createRemoteJWKSet, jwtVerify } from "npm:jose@5.9.6";

export interface AuthenticatedAIUser {
  id: string;
  email: string | null;
}

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers":
    "authorization, x-client-info, apikey, content-type, sec-websocket-protocol",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};

const jwksCache = new Map<string, ReturnType<typeof createRemoteJWKSet>>();

export function securityError(status: number, error: string, retryAfter?: number): Response {
  const headers = new Headers(corsHeaders);
  if (retryAfter !== undefined) headers.set("Retry-After", String(retryAfter));
  return new Response(JSON.stringify({ error }), { status, headers });
}

/** Verify the caller's Clerk session, allowlist it, then consume a database-backed rate limit. */
export async function authorizeAIRequest(
  req: Request,
  functionName: string,
  tokenOverride?: string,
): Promise<AuthenticatedAIUser | Response> {
  const bearer = req.headers.get("Authorization")?.match(/^Bearer\s+(.+)$/i)?.[1];
  const token = tokenOverride || bearer;
  if (!token) return securityError(401, "Sign-in is required.");

  const issuer = Deno.env.get("CLERK_ISSUER")?.replace(/\/$/, "");
  const jwksUrl = Deno.env.get("CLERK_JWKS_URL");
  if (!issuer || !jwksUrl) {
    console.error("AI auth configuration is incomplete.");
    return securityError(503, "Secure sign-in is temporarily unavailable.");
  }

  let user: AuthenticatedAIUser;
  try {
    let jwks = jwksCache.get(jwksUrl);
    if (!jwks) {
      jwks = createRemoteJWKSet(new URL(jwksUrl));
      jwksCache.set(jwksUrl, jwks);
    }
    const { payload } = await jwtVerify(token, jwks, {
      issuer,
      algorithms: ["RS256"],
    });
    if (typeof payload.sub !== "string" || payload.sub.length < 2) {
      return securityError(401, "The sign-in session is invalid.");
    }
    const email = typeof payload.email === "string"
      ? payload.email.trim().toLowerCase()
      : typeof payload.email_address === "string"
      ? payload.email_address.trim().toLowerCase()
      : null;
    user = { id: payload.sub, email: email || null };
  } catch {
    // Never log bearer tokens or raw JWT verification errors.
    return securityError(401, "The sign-in session is invalid or expired.");
  }

  const allowlist = (Deno.env.get("ALLOWED_USERS") ?? "")
    .split(",")
    .map((entry) => entry.trim().toLowerCase())
    .filter(Boolean);
  if (!allowlist.length) {
    console.error("ALLOWED_USERS is empty; AI access is denied by default.");
    return securityError(403, "This app is not open to this account.");
  }
  if (!allowlist.includes(user.id.toLowerCase()) && !(user.email && allowlist.includes(user.email))) {
    return securityError(403, "This account is not on the access list.");
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL")?.replace(/\/$/, "");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!supabaseUrl || !serviceRoleKey) {
    console.error("AI rate-limit service configuration is incomplete.");
    return securityError(503, "The AI service is temporarily unavailable.");
  }

  try {
    const rateResponse = await fetch(`${supabaseUrl}/rest/v1/rpc/consume_ai_rate_limit`, {
      method: "POST",
      headers: {
        apikey: serviceRoleKey,
        Authorization: `Bearer ${serviceRoleKey}`,
        "Content-Type": "application/json",
        Accept: "application/json",
      },
      body: JSON.stringify({ p_user_id: user.id, p_function_name: functionName }),
      signal: AbortSignal.timeout(5_000),
    });
    if (!rateResponse.ok) {
      console.error("AI rate-limit check failed with HTTP", rateResponse.status);
      return securityError(503, "The AI service is temporarily unavailable.");
    }
    if (await rateResponse.json() !== true) {
      return securityError(429, "Too many requests. Please try again shortly.", 60);
    }
  } catch {
    console.error("AI rate-limit service could not be reached.");
    return securityError(503, "The AI service is temporarily unavailable.");
  }

  return user;
}
