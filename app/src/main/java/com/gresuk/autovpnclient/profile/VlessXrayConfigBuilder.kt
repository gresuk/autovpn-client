package com.gresuk.autovpnclient.profile

import org.json.JSONArray
import org.json.JSONObject

/** Builds an Xray configuration for a VLESS REALITY profile and an Android-owned TUN fd. */
object VlessXrayConfigBuilder {
    fun build(profile: VlessRealityProfile, tunFd: Int): String {
        require(profile.security == "reality") { "Поки підтримується лише REALITY" }
        require(profile.network == "tcp") { "На першому етапі підтримується лише TCP" }
        require(tunFd >= 0) { "Некоректний TUN file descriptor" }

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

        val proxy = JSONObject()
            .put("tag", "proxy")
            .put("protocol", "vless")
            .put("settings", JSONObject().put("vnext", JSONArray().put(vnext)))
            .put("streamSettings", stream)

        val tun = JSONObject()
            .put("tag", "tun-in")
            .put("protocol", "tun")
            .put("settings", JSONObject()
                .put("name", "autovpn")
                .put("MTU", 1500)
                .put("stack", "system")
                .put("address", JSONArray().put("10.66.0.1/30"))
                .put("routeAddress", JSONArray().put("0.0.0.0/0")))

        val direct = JSONObject().put("tag", "direct").put("protocol", "freedom")
        val block = JSONObject().put("tag", "block").put("protocol", "blackhole")

        return JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            .put("env", JSONObject().put("xray", JSONObject().put("tun", JSONObject().put("fd", tunFd))))
            .put("inbounds", JSONArray().put(tun))
            .put("outbounds", JSONArray().put(proxy).put(direct).put(block))
            .put("routing", JSONObject().put("domainStrategy", "AsIs")
                .put("rules", JSONArray().put(JSONObject()
                    .put("type", "field")
                    .put("inboundTag", JSONArray().put("tun-in"))
                    .put("outboundTag", "proxy"))))
            .toString(2)
    }
}
