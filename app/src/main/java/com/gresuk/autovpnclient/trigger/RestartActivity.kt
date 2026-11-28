package com.gresuk.autovpnclient.trigger

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle

/**
 * Separate launcher entry point. The actual tunnel restart is intentionally
 * disabled until the shared VPN controller and libXray runtime are integrated.
 */
class RestartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AlertDialog.Builder(this)
            .setTitle("Перезапуск VPN")
            .setMessage("Модуль керування VPN ще розробляється. Кнопка вже додана до меню Android, але поки не перезапускає тунель.")
            .setPositiveButton("Зрозуміло") { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }
}
