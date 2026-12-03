-- Tempel di Supabase: menu SQL Editor -> New query -> Run.
-- Mengizinkan aplikasi mengunggah ke bucket "vibelys" (pembacaan sudah publik karena bucket Public).

drop policy if exists "vibelys insert" on storage.objects;
drop policy if exists "vibelys update" on storage.objects;
drop policy if exists "vibelys select" on storage.objects;

create policy "vibelys insert" on storage.objects
  for insert to anon, authenticated with check (bucket_id = 'vibelys');

create policy "vibelys update" on storage.objects
  for update to anon, authenticated
  using (bucket_id = 'vibelys') with check (bucket_id = 'vibelys');

create policy "vibelys select" on storage.objects
  for select to anon, authenticated using (bucket_id = 'vibelys');
