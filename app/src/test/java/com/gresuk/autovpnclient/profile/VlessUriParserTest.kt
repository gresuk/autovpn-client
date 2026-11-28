package com.gresuk.autovpnclient.profile

import org.junit.Assert.*
import org.junit.Test

class VlessUriParserTest {
    private val sample = "vless://850c221e-0a75-4cf1-8b69-129fdc5ba003@tunnelchik.duckdns.org:443?encryption=none&flow=xtls-rprx-vision&fp=chrome&pbk=PUBLIC_KEY&security=reality&sid=76855d328dce&sni=rozetkapay.com&spx=%2F13133e1869c8307&support-x25519mlkem768=true&type=tcp#Vodafone-nm9se23h"

    @Test fun parsesRealityVisionProfile() {
        val result = VlessUriParser.parse(sample)
        assertTrue(result.toString(), result is ProfileParseResult.Success)
        val p = (result as ProfileParseResult.Success).profile
        assertEquals("tunnelchik.duckdns.org", p.host)
        assertEquals(443, p.port)
        assertEquals("xtls-rprx-vision", p.flow)
        assertEquals("chrome", p.fingerprint)
        assertEquals("PUBLIC_KEY", p.publicKey)
        assertEquals("/13133e1869c8307", p.spiderX)
        assertEquals("Vodafone-nm9se23h", p.name)
        assertEquals("true", p.extraParameters["support-x25519mlkem768"])
    }

    @Test fun rejectsMissingRealityKey() {
        val broken = sample.replace("&pbk=PUBLIC_KEY", "")
        val result = VlessUriParser.parse(broken)
        assertTrue(result is ProfileParseResult.Error)
    }

    @Test fun keepsLiteralPlusInQueryValue() {
        val result = VlessUriParser.parse(sample.replace("fp=chrome", "fp=chrome+test"))
        assertEquals("chrome+test", (result as ProfileParseResult.Success).profile.fingerprint)
    }
}
