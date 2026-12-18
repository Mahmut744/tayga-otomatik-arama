"use client";

import { useState } from "react";
import type { SupabaseClient } from "@supabase/supabase-js";

type Props = {
  supabase: SupabaseClient; // paneldeki mevcut, oturumlu istemci
  phone: string | null;
  company: string;
  itemId?: string; // call_list_items.id
};

/** Giriş yapan kişinin kendi telefonuna arama isteği gönderir. */
export function PhoneCallButton({ supabase, phone, company, itemId }: Props) {
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState("");

  async function call() {
    setBusy(true);
    setMessage("");
    try {
      const { error } = await supabase.rpc("request_phone_call", {
        p_phone: phone,
        p_company: company,
        p_item_id: itemId ?? null,
      });
      setMessage(error ? `Gönderilemedi: ${error.message}` : "Telefonunuza gönderildi");
    } catch {
      setMessage("Gönderilemedi, bağlantınızı kontrol edin");
    } finally {
      setBusy(false);
    }
  }

  return (
    <span className="inline-flex items-center gap-2">
      <button
        type="button"
        onClick={call}
        disabled={busy || !phone}
        className="rounded-lg bg-red-600 px-4 py-2 text-sm font-semibold text-white hover:bg-red-700 disabled:opacity-50"
      >
        {busy ? "Gönderiliyor…" : "Ara"}
      </button>
      <span role="status" className="text-sm text-slate-500">{message}</span>
    </span>
  );
}
