package com.tayga.arama

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.CallLog
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * Arka planda surekli calisan servis:
 *  1) Sunucuya baglanip "ara" komutlarini dinler (Server-Sent Events)
 *  2) Komut gelince numarayi otomatik arar (dokunmadan)
 *  3) Arama bitince suresini arama kaydindan okuyup panele bildirir
 */
class AramaServisi : Service() {

    companion object {
        const val KANAL = "tayga_arama"
        const val BILDIRIM_ID = 1

        @Volatile var calisiyor = false
        @Volatile var durumMetni = "Durduruldu"
        var dinleyici: ((String) -> Unit)? = null
    }

    @Volatile private var dur = false
    private var baglanti: HttpURLConnection? = null
    private val aramaKuyrugu = Executors.newSingleThreadExecutor()
    private val ana = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private lateinit var sunucu: String
    private lateinit var kullanici: String

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val ayar = getSharedPreferences("ayar", Context.MODE_PRIVATE)
        sunucu = ayar.getString("sunucu", "")!!.trimEnd('/')
        kullanici = ayar.getString("kullanici", "")!!

        kanalOlustur()
        val bildirim = bildirimYap("Bağlanıyor…")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(BILDIRIM_ID, bildirim, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(BILDIRIM_ID, bildirim)
        }

        if (!calisiyor) {
            calisiyor = true
            dur = false
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tayga:dinle").apply { acquire() }
            Thread { dinlemeDongusu() }.start()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        dur = true
        calisiyor = false
        try { baglanti?.disconnect() } catch (_: Exception) {}
        try { wakeLock?.release() } catch (_: Exception) {}
        aramaKuyrugu.shutdownNow()
        durumGuncelle("Durduruldu")
        super.onDestroy()
    }

    // ---------------- Sunucuyu dinleme ----------------
    private fun dinlemeDongusu() {
        while (!dur) {
            try {
                val adres = "$sunucu/api/dinle?cihaz=android&kullanici=" + URLEncoder.encode(kullanici, "UTF-8")
                val c = URL(adres).openConnection() as HttpURLConnection
                baglanti = c
                c.connectTimeout = 8000
                c.readTimeout = 60000 // sunucu 20 sn'de bir ping atar
                c.setRequestProperty("Accept", "text/event-stream")
                if (c.responseCode != 200) {
                    durumGuncelle("Sunucu reddetti (${c.responseCode}). Kullanıcı adını kontrol edin.")
                    c.disconnect()
                    Thread.sleep(5000)
                    continue
                }
                val okuyucu = BufferedReader(InputStreamReader(c.inputStream, Charsets.UTF_8))
                var olay = ""
                while (!dur) {
                    val satir = okuyucu.readLine() ?: break
                    when {
                        satir.startsWith("event:") -> olay = satir.substring(6).trim()
                        satir.startsWith("data:") -> {
                            val veri = satir.substring(5).trim()
                            when (olay) {
                                "bagli" -> durumGuncelle("✔ $kullanici olarak bağlı – arama bekleniyor")
                                "ara" -> {
                                    val j = JSONObject(veri)
                                    val id = j.getLong("id")
                                    val numara = j.getString("numara")
                                    val firma = j.optString("firma")
                                    aramaKuyrugu.execute { aramaYap(id, numara, firma) }
                                }
                            }
                        }
                        satir.isEmpty() -> olay = ""
                    }
                }
                c.disconnect()
            } catch (e: Exception) {
                if (!dur) durumGuncelle("Sunucuya ulaşılamıyor, tekrar deneniyor… (${e.javaClass.simpleName})")
            }
            if (!dur) try { Thread.sleep(3000) } catch (_: InterruptedException) {}
        }
    }

    // ---------------- Otomatik arama ----------------
    private fun aramaYap(id: Long, numara: String, firma: String) {
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            sonucGonder(id, "hata", null)
            durumGuncelle("Arama izni yok! Uygulamayı açıp izin verin.")
            return
        }
        durumGuncelle("📞 Aranıyor: $firma ($numara)")
        sonucGonder(id, "aranıyor", null)
        val baslangic = System.currentTimeMillis()

        try {
            val tm = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            tm.placeCall(Uri.fromParts("tel", numara, null), Bundle())
        } catch (e: Exception) {
            // Yedek yontem
            try {
                startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$numara")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e2: Exception) {
                sonucGonder(id, "hata", null)
                durumGuncelle("Arama başlatılamadı: ${e2.message}")
                return
            }
        }

        // Aramanin baslamasini ve bitmesini bekle
        val telefon = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val durumOkunabilir = checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        if (durumOkunabilir) {
            var bekle = 0
            @Suppress("DEPRECATION")
            while (telefon.callState == TelephonyManager.CALL_STATE_IDLE && bekle < 30) { Thread.sleep(500); bekle++ }
            sonucGonder(id, "telefonda", null)
            var sure = 0
            @Suppress("DEPRECATION")
            while (telefon.callState != TelephonyManager.CALL_STATE_IDLE && sure < 3 * 60 * 60) { Thread.sleep(1000); sure++ }
        } else {
            Thread.sleep(15000)
        }

        // Arama kaydindan gercek konusma suresini oku
        Thread.sleep(2000)
        val konusmaSn = aramaKaydindanSure(baslangic)
        val sonuc = when {
            konusmaSn == null -> "tamamlandı" // arama kaydi izni yoksa sure bilinmez
            konusmaSn > 0 -> "görüşüldü"
            else -> "cevapsız"
        }
        sonucGonder(id, sonuc, konusmaSn)
        durumGuncelle("✔ $kullanici olarak bağlı – son arama: $firma, $sonuc")
    }

    private fun aramaKaydindanSure(baslangic: Long): Int? {
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return null
        return try {
            contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.DURATION),
                "${CallLog.Calls.DATE} >= ? AND ${CallLog.Calls.TYPE} = ?",
                arrayOf((baslangic - 5000).toString(), CallLog.Calls.OUTGOING_TYPE.toString()),
                "${CallLog.Calls.DATE} DESC"
            )?.use { if (it.moveToFirst()) it.getInt(0) else null }
        } catch (_: Exception) { null }
    }

    private fun sonucGonder(id: Long, durum: String, sureSn: Int?) {
        Thread {
            try {
                val c = URL("$sunucu/api/sonuc").openConnection() as HttpURLConnection
                c.requestMethod = "POST"
                c.doOutput = true
                c.connectTimeout = 8000
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                val j = JSONObject().put("aramaId", id).put("durum", durum)
                if (sureSn != null) j.put("sureSn", sureSn)
                c.outputStream.use { it.write(j.toString().toByteArray(Charsets.UTF_8)) }
                c.responseCode
                c.disconnect()
            } catch (_: Exception) {}
        }.start()
    }

    // ---------------- Bildirim / durum ----------------
    private fun durumGuncelle(metin: String) {
        durumMetni = metin
        if (calisiyor) {
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(BILDIRIM_ID, bildirimYap(metin))
        }
        ana.post { dinleyici?.invoke(metin) }
    }

    private fun kanalOlustur() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(KANAL, "Tayga Arama", NotificationManager.IMPORTANCE_LOW))
    }

    private fun bildirimYap(metin: String): Notification {
        val ac = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, KANAL)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle("Tayga Arama")
            .setContentText(metin)
            .setContentIntent(ac)
            .setOngoing(true)
            .build()
    }
}
