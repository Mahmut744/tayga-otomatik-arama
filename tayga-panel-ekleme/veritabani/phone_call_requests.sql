-- TASLAK: canlıya alınmadı. Migration numarasını depodaki sıraya göre verin.
-- Panelde "Ara" -> giriş yapan kişinin KENDİ telefonuna arama isteği.
-- Kontrol edilecek: public.enqueue_push imzası ve kanal adı (aşağıda işaretli).

create table if not exists public.phone_call_requests (
  id           uuid primary key default gen_random_uuid(),
  user_id      uuid not null references auth.users(id) on delete cascade,
  item_id      uuid references public.call_list_items(id) on delete set null,
  company_name text not null check (char_length(company_name) between 1 and 200),
  phone        text not null check (phone ~ '^\+?[0-9]{3,15}$'),
  created_at   timestamptz not null default now()
);

create index if not exists phone_call_requests_user_idx
  on public.phone_call_requests (user_id, created_at desc);

alter table public.phone_call_requests enable row level security;

-- Herkes yalnız kendi isteklerini görür. Yazma yalnız aşağıdaki fonksiyondan.
create policy phone_call_requests_select_own on public.phone_call_requests
  for select to authenticated using (user_id = (select auth.uid()));

revoke insert, update, delete on public.phone_call_requests from anon, authenticated;

create or replace function public.request_phone_call(
  p_phone text, p_company text, p_item_id uuid default null
) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_uid     uuid := auth.uid();   -- hedef kişi istemciden ALINMAZ
  v_phone   text := regexp_replace(coalesce(p_phone, ''), '[^0-9+]', '', 'g');
  v_company text := left(coalesce(nullif(btrim(p_company), ''), 'Firma'), 200);
  v_id      uuid;
begin
  if v_uid is null then
    raise exception 'Oturum açmanız gerekiyor';
  end if;
  if v_phone !~ '^\+?[0-9]{3,15}$' then
    raise exception 'Telefon numarası geçersiz';
  end if;

  -- Çift tıklama: aynı numara 5 saniye içinde ikinci kez gönderilmez.
  perform pg_advisory_xact_lock(hashtextextended(v_uid::text || v_phone, 0));
  select r.id into v_id from public.phone_call_requests r
   where r.user_id = v_uid and r.phone = v_phone
     and r.created_at > now() - interval '5 seconds'
   order by r.created_at desc limit 1;
  if v_id is not null then
    return v_id;
  end if;

  insert into public.phone_call_requests (user_id, item_id, company_name, phone)
  values (v_uid, p_item_id, v_company, v_phone)
  returning id into v_id;

  -- KONTROL: (user_id, başlık, gövde, veri, kanal, tekrar-anahtarı)
  perform public.enqueue_push(
    v_uid, 'Ara: ' || v_company, v_phone || ' - aramak için dokunun',
    jsonb_build_object('type', 'phone_call', 'request_id', v_id,
                       'phone', v_phone, 'created_at', now()),
    'default', 'phone-call:' || v_id::text
  );
  return v_id;
end $$;

revoke all on function public.request_phone_call(text, text, uuid) from public, anon;
grant execute on function public.request_phone_call(text, text, uuid) to authenticated;

-- Uygulama açıkken arama ekranının bildirim beklemeden açılması için.
alter publication supabase_realtime add table public.phone_call_requests;
