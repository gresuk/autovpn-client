package com.gresuk.autovpnclient.vpn

import android.content.Context

/** Small persistent status channel shared by the VPN service and the Compose UI. */
object VpnStatusStore {
    data class Snapshot(val stage: String, val detail: String, val updatedAt: Long)

    private const val PREFS = "vpn_runtime_status"
    private const val KEY_STAGE = "stage"
    private const val KEY_DETAIL = "detail"
    private const val KEY_UPDATED = "updated"

    fun update(context: Context, stage: String, detail: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_STAGE, stage)
            .putString(KEY_DETAIL, detail)
            .putLong(KEY_UPDATED, System.currentTimeMillis())
            .apply()
    }

    fun read(context: Context): Snapshot {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Snapshot(
            prefs.getString(KEY_STAGE, "IDLE") ?: "IDLE",
            prefs.getString(KEY_DETAIL, "Очікує підключення") ?: "Очікує підключення",
            prefs.getLong(KEY_UPDATED, 0L)
        )
    }
}
