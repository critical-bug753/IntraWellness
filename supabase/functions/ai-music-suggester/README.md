# Gemini AI music suggestions

The `ai-music-suggester` Edge Function accepts a song query and asks Gemini for 25 song entries. This flow does not call the YouTube Data Search API. It validates the response shape, 11-character IDs, unique IDs, and matching canonical YouTube URLs; it never substitutes a canned video ID.

## Configure and deploy

The function needs `GEMINI_API_KEY` in the Supabase project secrets. This project already uses that secret for its other Gemini Edge Function.

```bash
npx supabase secrets set GEMINI_API_KEY=YOUR_GEMINI_API_KEY --project-ref txihgtzhiovkkrqjziwf
npx supabase functions deploy ai-music-suggester --project-ref txihgtzhiovkkrqjziwf
```

Do not commit or paste the Gemini key into Android source. The Android app calls this function with the Supabase anon key and receives the song list.

## Reliability note

Because Gemini alone supplies the YouTube IDs, format validation cannot prove that an ID exists or belongs to the named song. The function rejects malformed or incomplete responses, but a syntactically valid model-generated ID may still be wrong or unavailable for embedding. Confirming each video's identity would require a trusted lookup source, which this zero-YouTube-Search-API flow intentionally does not use.
