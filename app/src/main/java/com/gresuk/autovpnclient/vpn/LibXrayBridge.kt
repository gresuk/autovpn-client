package com.gresuk.autovpnclient.vpn

import android.net.VpnService
import org.json.JSONObject
import java.lang.reflect.Proxy

/** Reflection bridge to the gomobile-generated libXray API. */
internal class LibXrayBridge(private val vpnService: VpnService) {
    private val apiClass by lazy { Class.forName("libXray.LibXray") }
    private var controller: Any? = null

    fun registerSocketProtection() {
        val register = apiClass.methods.firstOrNull {
            it.name == "registerDialerController" && it.parameterTypes.size == 1
        } ?: error("libXray: registerDialerController API не знайдено")
        val contract = register.parameterTypes[0]
        require(contract.isInterface) { "libXray DialerController не є інтерфейсом" }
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
        val setDns = apiClass.methods.firstOrNull {
            it.name == "setDNS" && it.parameterTypes.size == 2
        } ?: error("libXray: API setDNS не знайдено")
        setDns.invoke(null, proxy, "1.1.1.1:53")
    }

    fun validate(config: String) {
        invoke("testXray", JSONObject().put("xrayJson", config))
    }

    fun run(config: String) {
        invoke("runXray", JSONObject().put("xrayJson", config))
    }

    fun isRunning(): Boolean {
        val response = invoke("getXrayState", JSONObject())
        return response.optJSONObject("data")?.optBoolean("running", false) ?: false
    }

    fun version(): String {
        val response = invoke("xrayVersion", JSONObject())
        return response.optJSONObject("data")?.optString("version").orEmpty()
    }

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
        } ?: error("libXray: Invoke API не знайдено")
        val request = JSONObject().put("apiVersion", 3).put("method", method)
            .put("payload", payload).toString()
        val raw = target.invoke(null, request) as? String ?: error("libXray повернув порожню відповідь")
        val response = JSONObject(raw)
        if (!response.optBoolean("success", false)) {
            error(response.optString("error").ifBlank { "Помилка запиту libXray: $method" })
        }
        return response
    }
}
