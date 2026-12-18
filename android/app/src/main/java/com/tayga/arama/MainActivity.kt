package com.tayga.arama

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Ayar ekrani: sunucu adresi + kullanici adi girilir, servis baslatilir. */
class MainActivity : Activity() {

    private lateinit var sunucuKutu: EditText
    private lateinit var kullaniciKutu: EditText
    private lateinit var durumYazi: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ayar = getSharedPreferences("ayar", Context.MODE_PRIVATE)
        val p = (16 * resources.displayMetrics.density).toInt()

        val kok = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(p, p * 2, p, p)
        }
        kok.addView(TextView(this).apply {
            text = "Tayga Arama"
            textSize = 26f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#e8730c"))
        })
        kok.addView(TextView(this).apply {
            text = "Panelde \"Ara\"ya basıldığında bu telefon numarayı otomatik arar."
            setPadding(0, p / 2, 0, p)
        })

        kok.addView(TextView(this).apply { text = "Sunucu adresi" })
        sunucuKutu = EditText(this).apply {
            setText(ayar.getString("sunucu", "http://192.168.1.14:3000"))
            inputType = InputType.TYPE_TEXT_VARIATION_URI
        }
        kok.addView(sunucuKutu)

        kok.addView(TextView(this).apply { text = "Kullanıcı adı (panelde göründüğü gibi)"; setPadding(0, p, 0, 0) })
        kullaniciKutu = EditText(this).apply {
            setText(ayar.getString("kullanici", ""))
            hint = "Ahmet"
        }
        kok.addView(kullaniciKutu)

        kok.addView(Button(this).apply {
            text = "BAŞLAT"
            setOnClickListener { baslat() }
        })
        kok.addView(Button(this).apply {
            text = "DURDUR"
            setOnClickListener {
                stopService(Intent(this@MainActivity, AramaServisi::class.java))
                durumYazi.text = "Durduruldu"
            }
        })
        kok.addView(Button(this).apply {
            text = "Pil kısıtlamasını kaldır (önerilir)"
            setOnClickListener { pilAyari() }
        })

        durumYazi = TextView(this).apply {
            textSize = 17f
            gravity = Gravity.CENTER
            setPadding(0, p * 2, 0, 0)
            text = AramaServisi.durumMetni
        }
        kok.addView(durumYazi)

        setContentView(ScrollView(this).apply { addView(kok) })
    }

    override fun onResume() {
        super.onResume()
        durumYazi.text = AramaServisi.durumMetni
        AramaServisi.dinleyici = { durumYazi.text = it }
    }

    override fun onPause() {
        AramaServisi.dinleyici = null
        super.onPause()
    }

    private fun baslat() {
        val sunucu = sunucuKutu.text.toString().trim().trimEnd('/')
        val kullanici = kullaniciKutu.text.toString().trim()
        if (!sunucu.startsWith("http") || kullanici.isEmpty()) {
            Toast.makeText(this, "Sunucu adresi ve kullanıcı adını girin", Toast.LENGTH_LONG).show()
            return
        }
        getSharedPreferences("ayar", Context.MODE_PRIVATE).edit()
            .putString("sunucu", sunucu).putString("kullanici", kullanici).apply()

        val izinler = mutableListOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.READ_PHONE_STATE,
        )
        if (Build.VERSION.SDK_INT >= 33) izinler += Manifest.permission.POST_NOTIFICATIONS
        val eksik = izinler.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (eksik.isEmpty()) servisiBaslat() else requestPermissions(eksik.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
            servisiBaslat()
        } else {
            Toast.makeText(this, "Arama izni olmadan çalışamaz", Toast.LENGTH_LONG).show()
        }
    }

    private fun servisiBaslat() {
        // Ayar degistiyse once eski servisi kapat
        if (AramaServisi.calisiyor) stopService(Intent(this, AramaServisi::class.java))
        startForegroundService(Intent(this, AramaServisi::class.java))
        durumYazi.text = "Bağlanıyor…"
    }

    @SuppressLint("BatteryLife")
    private fun pilAyari() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (pm.isIgnoringBatteryOptimizations(packageName)) {
            Toast.makeText(this, "Pil kısıtlaması zaten kaldırılmış", Toast.LENGTH_SHORT).show()
            return
        }
        startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
    }
}
