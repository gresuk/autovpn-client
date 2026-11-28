package com.gresuk.autovpnclient.vpn

import android.net.VpnService
import org.json.JSONObject
import java.lang.reflect.Proxy

/** Reflection bridge to gomobile-generated libXray API. */
internal class LibXrayBridge(private val vpnService: VpnService) {
    private val apiClass by lazy { Class.forName("go.libxray.LibXray") }
    private var controller: Any? = null

    fun registerSocketProtection() {
        val register = apiClass.methods.firstOrNull {
            it.name == "registerDialerController" && it.parameterTypes.size == 1
        } ?: error("libXray: registerDialerController API not found")
        val contract = register.parameterTypes[0]
        require(contract.isInterface) { "libXray DialerController is not an interface" }
        val proxy = Proxy.newProxyInstance(contract.classLoader, arrayOf(contract)) { _, method, args ->
            when (method.name) {
                "protectFd" -> {
                    val fd = (args?.firstOrNull() as? Number)?.toInt() ?: -1
                    fd >= 0 && vpnService.protect(fd)
                }
                "toString" -> "AutoVPN socket protection"
                "hashCode" -> System.identityHashCode(this)
                "equals" -> args?.firstOrNull() === this
                else -> false
            }
        }
        register.invoke(null, proxy)
        apiClass.methods.firstOrNull {
            it.name == "registerListenerController" && it.parameterTypes.size == 1
        }?.invoke(null, proxy)
        controller = proxy
        apiClass.methods.firstOrNull {
            it.name == "setDNS" && it.parameterTypes.size == 2
        }?.invoke(null, proxy, "1.1.1.1:53")
    }

    fun run(config: String) { invoke("runXray", JSONObject().put("xrayJson", config)) }

    fun stop() {
        runCatching { invoke("stopXray", JSONObject()) }
        runCatching {
            apiClass.methods.firstOrNull { it.name == "resetDNS" && it.parameterTypes.isEmpty() }?.invoke(null)
        }
        controller = null
    }

    private fun invoke(method: String, payload: JSONObject): JSONObject {
        val target = apiClass.methods.firstOrNull {
            it.name == "invoke" && it.parameterTypes.contentEquals(arrayOf(String::class.java))
        } ?: error("libXray: Invoke API not found")
        val request = JSONObject().put("apiVersion", 3).put("method", method)
            .put("payload", payload).toString()
        val raw = target.invoke(null, request) as? String ?: error("libXray returned empty response")
        val response = JSONObject(raw)
        if (!response.optBoolean("success", false)) {
            error(response.optString("error").ifBlank { "libXray request failed" })
        }
        return response
    }
}
