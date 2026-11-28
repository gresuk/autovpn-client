package com.gresuk.autovpnclient.profile

import org.json.JSONArray
import org.json.JSONObject

/**
 * Builds a minimal Xray outbound config from a validated VLESS profile.
 * This is config generation only; it does not create a TUN or start Xray.
 */
object VlessXrayConfigBuilder {
    fun build(profile: VlessRealityProfile): String {
        require(profile.security == "reality") { "Поки генератор налаштований на REALITY" }
        require(profile.network == "tcp") { "Для першого етапу підтримується лише TCP" }

        val user = JSONObject()
            .put("id", profile.id)
            .put("encryption", profile.encryption)
        profile.flow?.let { user.put("flow", it) }

        val vnext = JSONObject()
            .put("address", profile.host)
            .put("port", profile.port)
            .put("users", JSONArray().put(user))

        val reality = JSONObject()
            .put("show", false)
            .put("fingerprint", profile.fingerprint ?: "chrome")
            .put("serverName", profile.serverName)
            .put("publicKey", profile.publicKey)
            .put("shortId", profile.shortId ?: "")
        profile.spiderX?.let { reality.put("spiderX", it) }

        val stream = JSONObject()
            .put("network", "tcp")
            .put("security", "reality")
            .put("realitySettings", reality)

        val outbound = JSONObject()
            .put("tag", "proxy")
            .put("protocol", "vless")
            .put("settings", JSONObject().put("vnext", JSONArray().put(vnext)))
            .put("streamSettings", stream)

        val direct = JSONObject()
            .put("tag", "direct")
            .put("protocol", "freedom")
        val block = JSONObject()
            .put("tag", "block")
            .put("protocol", "blackhole")

        return JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            .put("outbounds", JSONArray().put(outbound).put(direct).put(block))
            .put("routing", JSONObject().put("domainStrategy", "AsIs"))
            .toString(2)
    }
}
