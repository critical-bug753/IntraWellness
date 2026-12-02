create schema if not exists private;

create table if not exists private.ai_rate_limits (
  user_id text not null,
  function_name text not null,
  window_started_at timestamptz not null,
  request_count integer not null check (request_count > 0),
  primary key (user_id, function_name)
);

revoke all on schema private from public, anon, authenticated;
revoke all on table private.ai_rate_limits from public, anon, authenticated, service_role;

create or replace function public.consume_ai_rate_limit(
  p_user_id text,
  p_function_name text
)
returns boolean
language plpgsql
security definer
set search_path = pg_catalog, private
as $$
declare
  v_limit integer;
  v_now timestamptz := clock_timestamp();
  v_window_start timestamptz;
  v_request_count integer;
begin
  case p_function_name
    when 'chat-guide' then v_limit := 12;
    when 'ai-mood-recommender' then v_limit := 10;
    when 'ai-music-suggester' then v_limit := 12;
    when 'voice-ai-relay' then v_limit := 5;
    else raise exception 'Unsupported AI function name';
  end case;

  insert into private.ai_rate_limits as limits
    (user_id, function_name, window_started_at, request_count)
  values (p_user_id, p_function_name, v_now, 1)
  on conflict (user_id, function_name) do update
    set window_started_at = case
          when limits.window_started_at + interval '1 minute' <= v_now then v_now
          else limits.window_started_at
        end,
        request_count = case
          when limits.window_started_at + interval '1 minute' <= v_now then 1
          else limits.request_count + 1
        end
  returning window_started_at, request_count
  into v_window_start, v_request_count;

  return v_request_count <= v_limit;
end;
$$;

revoke all on function public.consume_ai_rate_limit(text, text) from public, anon, authenticated;
grant execute on function public.consume_ai_rate_limit(text, text) to service_role;
