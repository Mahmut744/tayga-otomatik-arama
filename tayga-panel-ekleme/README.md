# Tayga paneli: "Ara" → kişinin kendi telefonu

Durum: **taslak**, canlıya alınmadı. `tayga-yonetim` kodu görülmeden, `tayga-ai-arama` notlarına göre yazıldı.

1. Kişi panele kendi hesabıyla girer, firmada **Ara**'ya basar.
2. `request_phone_call` isteği oturumdaki kişiye (`auth.uid()`) yazar. Başkasının telefonuna istek gönderilemez.
3. Kişi mobil uygulamaya aynı hesapla girmiştir:
   - uygulama ekranda açıksa arama ekranı kendiliğinden açılır,
   - kapalıysa ya da telefon kilitliyse bildirim gelir, dokununca arama ekranı açılır.
4. Kişi telefonda **Ara**'ya basar. Sonuç mevcut `/calls` ekranından girilir (`record_call_result`).

## Ekleme
| Dosya | Nereye |
|---|---|
| `veritabani/phone_call_requests.sql` | yeni migration |
| `web/PhoneCallButton.tsx` | firma / `/calls` satırı: `<PhoneCallButton supabase={supabase} phone={...} company={...} itemId={item.id} />` |
| `mobil/callRequest.ts`, `mobil/usePhoneCallRequests.ts` | mobil uygulama; hook kök bileşende çağrılır |

## Eklerken doğrulanacaklar
- `enqueue_push` parametre tipleri, kanal adı ve gönderim gecikmesi (kuyruk dakikada bir işleniyorsa arama geç düşer).
- Mobil uygulamanın Expo olduğu ve `expo-notifications` kullandığı.
- Mevcut bildirim dokunma işleyicisinin `type = 'phone_call'` için başka sayfa açmadığı.
- Pasif kullanıcı / `/calls` yetkisi için projedeki yardımcı fonksiyonun `request_phone_call` içine eklenmesi.
- Mobil değişikliğin mağaza sürümü mü, OTA güncellemesi mi gerektirdiği.

Test: `node --test mobil/callRequest.test.mjs`
