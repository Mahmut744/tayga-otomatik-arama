// Varsayım: uygulama Expo / React Native ve expo-notifications kullanıyor.
import { useEffect } from "react";
import { AppState, Linking } from "react-native";
import * as Notifications from "expo-notifications";
import type { SupabaseClient } from "@supabase/supabase-js";
import { callUrl } from "./callRequest";

const tapped = new Set<string>();

function openCall(data: unknown) {
  const url = callUrl(data);
  if (url) Linking.openURL(url).catch(() => {});
}

function onTap(response: Notifications.NotificationResponse | null) {
  const data = response?.notification.request.content.data;
  if (data?.type !== "phone_call") return;
  const id = String(data.request_id);
  if (tapped.has(id)) return; // açılışta aynı yanıt iki yoldan gelebilir
  tapped.add(id);
  openCall(data);
}

/** Kök bileşende, oturum açıldıktan sonra bir kez çağrılır. */
export function usePhoneCallRequests(supabase: SupabaseClient, userId: string | null) {
  useEffect(() => {
    if (!userId) return;

    // Uygulama kapalı / arka planda: bildirime dokununca arama ekranı açılır.
    Notifications.getLastNotificationResponseAsync().then(onTap).catch(() => {});
    const tap = Notifications.addNotificationResponseReceivedListener(onTap);

    // Uygulama ekranda açık: arama ekranı kendiliğinden açılır.
    const channel = supabase
      .channel(`phone-calls:${userId}`)
      .on(
        "postgres_changes",
        { event: "INSERT", schema: "public", table: "phone_call_requests", filter: `user_id=eq.${userId}` },
        ({ new: row }) => {
          if (AppState.currentState === "active") openCall(row);
        },
      )
      .subscribe();

    return () => {
      tap.remove();
      supabase.removeChannel(channel);
    };
  }, [supabase, userId]);
}
