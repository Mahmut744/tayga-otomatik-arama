const MAX_AGE_MS = 10 * 60 * 1000;

/** Bildirim ya da tablo satırından güvenli "tel:" adresi üretir; uygun değilse null. */
export function callUrl(data: unknown, now = Date.now()): string | null {
  if (!data || typeof data !== "object") return null;
  const { phone, created_at } = data as { phone?: unknown; created_at?: unknown };
  if (typeof phone !== "string" || !/^\+?[0-9]{3,15}$/.test(phone)) return null;
  const age = now - Date.parse(String(created_at));
  // Eski bildirime sonradan dokunulunca yanlışlıkla arama açılmasın.
  if (!(age < MAX_AGE_MS)) return null;
  return `tel:${phone}`;
}
