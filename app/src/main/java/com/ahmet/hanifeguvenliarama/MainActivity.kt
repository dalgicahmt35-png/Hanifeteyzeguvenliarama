package com.ahmet.hanifeguvenliarama

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var speechStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 40, 32, 40)
        }
        val title = TextView(this).apply {
            text = "Hanife Teyze Güvenli Arama"
            textSize = 25f
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            textSize = 17f
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 16)
        }
        speechStatus = TextView(this).apply {
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 20)
        }
        val setup = Button(this).apply {
            text = "Gerekli izinleri ve arama rolünü ayarla"
            setOnClickListener { requestSetup() }
        }
        val notificationAccess = Button(this).apply {
            text = "Bildirim okuma iznini aç"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }
        val readScreen = Button(this).apply {
            text = "Ekranı Anlat"
            textSize = 19f
            setOnClickListener {
                if (!NotificationReaderService.isEnabled(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "Önce bildirim okuma iznini açmalısınız.", Toast.LENGTH_LONG).show()
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    return@setOnClickListener
                }
                val accepted = NotificationReaderService.readCurrent(this@MainActivity) {
                    runOnUiThread {
                        Toast.makeText(this@MainActivity, "Bildirimlerin okunması tamamlandı.", Toast.LENGTH_SHORT).show()
                        moveTaskToBack(true)
                    }
                }
                if (!accepted) {
                    Toast.makeText(this@MainActivity, "Bildirim servisi henüz hazır değil. İzni açtıktan sonra uygulamayı tekrar açın.", Toast.LENGTH_LONG).show()
                }
            }
        }
        val settings = Button(this).apply {
            text = "Uygulama ayarları"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = android.net.Uri.parse("package:$packageName")
                })
            }
        }
        layout.addView(title)
        layout.addView(status)
        layout.addView(speechStatus)
        layout.addView(setup)
        layout.addView(notificationAccess)
        layout.addView(readScreen)
        layout.addView(settings)
        setContentView(layout)
        updateStatus()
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
        status.text = "Rehber izni: ${if (contacts) "Verildi" else "Bekliyor"}\nArama tanıma rolü: ${if (role) "Etkin" else "Etkin değil"}\nBildirim erişimi: ${if (notifications) "Verildi" else "Bekliyor"}\n\nAramalar, uygulama kapalıyken de Android çağrı hizmetiyle algılanır."
        speechStatus.text = "Ses durumu: ${SpeechAnnouncer.statusText(this)}\n\nÇevrimdışı kullanım için Android ayarlarından Türkçe metin okuma sesini indir.\n\nMIUI: Otomatik başlatmayı aç; pil tasarrufunu 'Kısıtlama yok' yap."
    }
}
