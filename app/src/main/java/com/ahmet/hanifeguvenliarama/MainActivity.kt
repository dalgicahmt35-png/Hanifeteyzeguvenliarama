package com.ahmet.hanifeguvenliarama

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var speechStatus: TextView

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(22), dp(20), dp(16))
            setBackgroundColor(Color.rgb(248, 250, 253))
        }

        val title = TextView(this).apply {
            text = "Hanife Teyze"
            textSize = 26f
            setTextColor(Color.rgb(35, 48, 65))
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val subtitle = TextView(this).apply {
            text = "Sesli asistanın"
            textSize = 14f
            setTextColor(Color.rgb(100, 112, 128))
            gravity = Gravity.CENTER
        }

        val heroArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f
            )
        }

        val readScreen = TextView(this).apply {
            text = "Ekranı Anlat"
            textSize = 19f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            compoundDrawablePadding = dp(8)
            setCompoundDrawablesWithIntrinsicBounds(0, R.drawable.ic_speaker_white, 0, 0)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(34, 166, 91))
                setStroke(dp(4), Color.rgb(178, 231, 198))
            }
            elevation = dp(8).toFloat()
            isClickable = true
            isFocusable = true
            contentDescription = "Ekranı Anlat. Bildirimleri sesli oku."
            setOnClickListener {
                if (!NotificationReaderService.isEnabled(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "Önce bildirim okuma iznini açmalısınız.", Toast.LENGTH_LONG).show()
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    return@setOnClickListener
                }
                val accepted = NotificationReaderService.readCurrent(this@MainActivity) {
                    runOnUiThread {
                        Toast.makeText(this@MainActivity, "Bildirimlerin okunması tamamlandı.", Toast.LENGTH_SHORT).show()
                        // Close the app's visible task after the one-time read; background
                        // notification/call services remain governed by Android.
                        finishAndRemoveTask()
                    }
                }
                if (!accepted) {
                    Toast.makeText(this@MainActivity, "Bildirim servisi henüz hazır değil. İzni açtıktan sonra uygulamayı tekrar açın.", Toast.LENGTH_LONG).show()
                }
            }
        }
        readScreen.layoutParams = LinearLayout.LayoutParams(dp(224), dp(224)).apply {
            gravity = Gravity.CENTER
        }

        heroArea.addView(readScreen)
        val hint = TextView(this).apply {
            text = "Dokun ve telefondaki bildirimleri dinle"
            textSize = 14f
            setTextColor(Color.rgb(105, 115, 128))
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, 0)
        }
        heroArea.addView(hint)

        val stopReading = TextView(this).apply {
            text = "Anlatmayı\\nKes"
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(210, 45, 55))
                setStroke(dp(3), Color.rgb(245, 180, 185))
            }
            elevation = dp(5).toFloat()
            isClickable = true
            isFocusable = true
            contentDescription = "Anlatmayı Kes. Bildirim seslendirmesini durdur."
            layoutParams = LinearLayout.LayoutParams(dp(116), dp(116)).apply {
                gravity = Gravity.CENTER
                topMargin = dp(14)
            }
            setOnClickListener {
                SpeechAnnouncer.stopNotifications()
                Toast.makeText(this@MainActivity, "Bildirimlerin okunması durduruldu.", Toast.LENGTH_SHORT).show()
            }
        }
        heroArea.addView(stopReading)

        val permissionTitle = TextView(this).apply {
            text = "İZİNLER VE AYARLAR"
            textSize = 13f
            setTextColor(Color.rgb(92, 105, 122))
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.START
            setPadding(dp(2), dp(10), 0, dp(8))
        }

        status = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.rgb(55, 67, 82))
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = rounded(Color.WHITE, dp(12))
        }
        speechStatus = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.rgb(100, 112, 128))
            setPadding(dp(12), dp(5), dp(12), dp(8))
        }

        val setup = blueButton("Arama ve rehber izinleri") {
            requestSetup()
        }
        val notificationAccess = blueButton("Bildirim okuma izni") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        val settings = blueButton("Uygulama ayarları") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.parse("package:$packageName")
            })
        }

        root.addView(title)
        root.addView(subtitle)
        root.addView(heroArea)
        root.addView(permissionTitle)
        root.addView(status)
        root.addView(speechStatus)
        root.addView(setup)
        root.addView(notificationAccess)
        root.addView(settings)
        setContentView(root)
        updateStatus()
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
        }

    private fun blueButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 14f
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(35, 112, 210), dp(12))
            elevation = dp(2).toFloat()
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
            ).apply { topMargin = dp(5) }
        }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized) updateStatus()
    }

    private fun requestSetup() {
        val missing = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            missing.add(Manifest.permission.READ_CONTACTS)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED)
            missing.add(Manifest.permission.READ_PHONE_STATE)
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 10)
            return
        }
        requestScreeningRole()
    }

    private fun requestScreeningRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) &&
                !rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) {
                startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), 11)
            } else updateStatus()
        } else {
            status.text = "Bu Android sürümünde arama tanıma rolü desteklenmiyor."
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode == 10 && results.all { it == PackageManager.PERMISSION_GRANTED }) requestScreeningRole()
        else updateStatus()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        updateStatus()
    }

    private fun updateStatus() {
        val contacts = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val role = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_CALL_SCREENING) else false
        val notifications = NotificationReaderService.isEnabled(this)
        status.text = "Rehber: ${if (contacts) "Açık" else "İzin bekliyor"}   •   Arama: ${if (role) "Açık" else "İzin bekliyor"}\nBildirim: ${if (notifications) "Açık" else "İzin bekliyor"}"
        speechStatus.text = "Ses: ${SpeechAnnouncer.statusText(this)}  •  MIUI'de otomatik başlatmayı açıp pil kısıtlamasını kaldırın."
    }
}
