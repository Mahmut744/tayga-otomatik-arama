# Tayga Panel – Otomatik Arama (DEMO)

Bilgisayarda panelde **📞 Ara**'ya basılınca arama **telefondan otomatik çıkar**,
konuşma **bilgisayarın kulaklığı/mikrofonu** ile yapılır. Bunu Windows'un **Telefon Bağlantısı** (Phone Link) sağlar.

## ⭐ Ana yöntem: Bilgisayardan ara (Telefon Bağlantısı)

**Tek seferlik kurulum (her çalışanın bilgisayarında, kendi telefonuyla):**
1. Bilgisayarda Başlat menüsünden **Telefon Bağlantısı**'nı açın ve **Android**'i seçin.
2. Telefona **"Bağlantı Windows'a" (Link to Windows)** uygulamasını kurun ve ekrandaki QR kodu okutun.
3. Telefon Bağlantısı'nda **Aramalar** sekmesine girip **Bluetooth eşleştirmesini** yapın. Çıkan kodları iki tarafta da onaylayın.
4. Bilgisayara kulaklık takın (önerilir).

**Kullanım:**
1. `sunucu\baslat.bat` dosyasını çalıştırın. Paneli **Chrome ya da Edge**'de açın: `http://localhost:3000`
2. Sağ üstte **"Arama şekli: 💻 Bu bilgisayardan ara"** seçili olsun.
3. Firmanın yanındaki **📞 Ara**'ya basın. İlk seferde Windows hangi uygulamayla açılacağını sorarsa **Telefon Bağlantısı**'nı seçip "her zaman"ı işaretleyin.
4. Arama telefondan çıkar, siz bilgisayardan konuşursunuz.

> Her bilgisayara tek telefon eşleşir. 3 kişi için her çalışanın kendi bilgisayarını kendi telefonuyla eşleştirmesi gerekir.

---

## Diğer yöntem: Telefonda konuşulan otomatik arama
Aşağıdaki yöntemler, konuşmanın **telefonda** yapıldığı durumlar içindir.

```
sunucu/          → Demo sunucu + demo panel (Node.js, ek paket gerekmez)
  server.js
  public/panel.html     → Tayga Panel'i taklit eden demo ekran
  public/telefon.html   → APK olmadan denemek için telefon sayfası
  baslat.bat            → çift tıkla, sunucu açılır
android/         → Android uygulaması (Kotlin) – Android Studio ile APK yapılır
```

---

## 1. Sunucuyu başlat
`sunucu\baslat.bat` dosyasına çift tıklayın. Pencerede adresler yazar, örneğin:
```
Panel (bu bilgisayar) : http://localhost:3000
Telefon sayfası       : http://192.168.1.14:3000/telefon
```
> Windows Güvenlik Duvarı izin isterse **"Özel ağlar"a izin verin**. Yoksa telefon bağlanamaz.
> Telefon ve bilgisayar **aynı Wi-Fi'ye** bağlı olmalı.

## 2a. Hızlı deneme (APK'sız, telefon tarayıcısıyla)
1. Telefonda Chrome'u açın ve `http://192.168.1.14:3000/telefon` adresine gidin.
2. "Bu telefon kimin?" alanında **Ahmet**'i seçip **Bağlan**'a basın.
3. Bilgisayarda `http://localhost:3000` adresini açın. Sağ üstte **Ahmet** seçili olsun.
4. Kendi numaranızı ya da bir arkadaşınızın numarasını firma olarak ekleyin ve **📞 Ara**'ya basın.
5. Telefon titrer, ekrana firma gelir. Yeşil **ARA** butonuna bir kez dokununca arama başlar.

(Tarayıcılar güvenlik nedeniyle kendi kendine arama yapamaz, bu yüzden bu modda tek dokunuş gerekir.)

## 2b. Tam otomatik deneme (Android uygulaması)
1. APK'yı telefona yükleyin. "Bilinmeyen kaynaklardan yüklemeye izin ver" seçeneğini açmanız gerekebilir.
2. **Tayga Arama** uygulamasını açın:
   - Sunucu adresi: `http://192.168.1.14:3000`
   - Kullanıcı adı: `Ahmet` (panelde göründüğü gibi, büyük/küçük harfe dikkat)
3. **BAŞLAT**'a basın ve gelen izinlerin hepsine **İzin ver** deyin (telefon, arama kaydı, bildirim).
4. **"Pil kısıtlamasını kaldır"** butonuna basıp onaylayın. Bu yapılmazsa telefon bir süre sonra bağlantıyı kesebilir.
5. Bildirim çubuğunda "✔ Ahmet olarak bağlı" yazısını görünce panelden **📞 Ara**'ya basın.
   Telefon kimse dokunmadan aramaya başlar. Kapatınca süre panele düşer.

### APK nasıl yapılır
1. [Android Studio](https://developer.android.com/studio)'yu kurun.
2. **File → Open** ile bu klasördeki `android` klasörünü açın. Gradle ilk seferde birkaç dakika indirme yapar.
3. **Build → Build App Bundle(s) / APK(s) → Build APK(s)** seçeneğine tıklayın.
4. APK şu konumda oluşur: `android\app\build\outputs\apk\debug\app-debug.apk`. Telefona WhatsApp, USB ya da Drive ile atıp yükleyin.

---

## Gerçek Tayga Panel'e taşırken
Demo paneldeki mantık gerçek panele aynen eklenir:

| Ne | Demo'da | Gerçek panelde |
|---|---|---|
| Ara butonu | `POST /api/ara {kullanici, firmaId}` | Firma listesindeki her satıra buton |
| Telefon bağlantısı | `GET /api/dinle?kullanici=...` (canlı bağlantı) | Aynısı ya da Firebase (FCM) bildirimi |
| Sonuç | `POST /api/sonuc {aramaId, durum, sureSn}` | `arama_gecmisi` tablosuna kayıt |
| Kullanıcı eşleşmesi | Elle yazılan ad | Panel girişiyle (kullanıcı adı + şifre / token) |
| Veri | `veri.json` dosyası | Panelin veritabanı |

Canlıya almadan önce yapılması gerekenler:
- **HTTPS ve giriş doğrulaması.** Demo'da şifre yok, aynı ağdaki herkes bağlanabilir.
- Telefon ofis dışında da çalışacaksa sunucu internetten erişilebilir olmalı. Alternatif olarak bildirimler **Firebase Cloud Messaging** üzerinden gönderilebilir.
- Telefon açılınca uygulamanın otomatik başlaması (BOOT_COMPLETED).
