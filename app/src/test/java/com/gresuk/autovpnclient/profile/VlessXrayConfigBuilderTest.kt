package com.gresuk.autovpnclient.profile

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class VlessXrayConfigBuilderTest {
    @Test fun generatesVisionRealityOutbound() {
        val parsed = VlessUriParser.parse(
            "vless://11111111-1111-4111-8111-111111111111@edge.example.net:443" +
                "?encryption=none&flow=xtls-rprx-vision&security=reality&pbk=key&sid=abcd&sni=example.org&fp=chrome&type=tcp"
        ) as ProfileParseResult.Success

        val root = JSONObject(VlessXrayConfigBuilder.build(parsed.profile, 42))
        val outbound = root.getJSONArray("outbounds").getJSONObject(0)
        assertEquals("vless", outbound.getString("protocol"))
        val user = outbound.getJSONObject("settings")
            .getJSONArray("vnext").getJSONObject(0)
            .getJSONArray("users").getJSONObject(0)
        assertEquals("xtls-rprx-vision", user.getString("flow"))
        val stream = outbound.getJSONObject("streamSettings")
        assertEquals("reality", stream.getString("security"))
        assertEquals("key", stream.getJSONObject("realitySettings").getString("publicKey"))
        assertEquals(42, root.getJSONObject("env").getJSONObject("xray").getJSONObject("tun").getInt("fd"))
        assertEquals("tun", root.getJSONArray("inbounds").getJSONObject(0).getString("protocol"))
        assertEquals(1500, root.getJSONArray("inbounds").getJSONObject(0).getJSONObject("settings").getInt("mtu"))
        assertEquals(2, root.getJSONArray("inbounds").getJSONObject(0).getJSONObject("settings").getJSONArray("gateway").length())
    }
}
