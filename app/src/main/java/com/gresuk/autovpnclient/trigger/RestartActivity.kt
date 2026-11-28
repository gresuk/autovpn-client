package com.gresuk.autovpnclient.trigger

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import com.gresuk.autovpnclient.MainActivity
import com.gresuk.autovpnclient.vpn.AutoVpnService

/** One-tap launcher entry for a guarded restart through the shared VPN service. */
class RestartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (VpnService.prepare(this) != null) {
            startActivity(Intent(this, MainActivity::class.java).setAction(AutoVpnService.ACTION_RESTART))
            finish()
            return
        }
        restartTunnel()
    }

    private fun restartTunnel() {
        val intent = Intent(this, AutoVpnService::class.java).setAction(AutoVpnService.ACTION_RESTART)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        finish()
    }
}
