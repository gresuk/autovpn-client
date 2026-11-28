package com.gresuk.autovpnclient.profile

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class VlessRealityProfile(
    val id: String,
    val host: String,
    val port: Int,
    val name: String,
    val encryption: String,
    val flow: String?,
    val network: String,
    val security: String,
    val fingerprint: String?,
    val publicKey: String?,
    val shortId: String?,
    val serverName: String?,
    val spiderX: String?,
    val extraParameters: Map<String, String>
)

sealed class ProfileParseResult {
    data class Success(val profile: VlessRealityProfile) : ProfileParseResult()
    data class Error(val reason: String) : ProfileParseResult()
}

object VlessUriParser {
    private val known = setOf(
        "encryption", "flow", "type", "security", "fp", "pbk", "sid", "sni", "spx"
    )

    fun parse(input: String): ProfileParseResult {
        return try {
            val uri = URI(input.trim())
            require(uri.scheme.equals("vless", ignoreCase = true)) { "Підтримується лише посилання vless://" }
            val userInfo = uri.rawUserInfo ?: error("У посиланні немає UUID")
            val uuid = decode(userInfo.substringAfterLast(':'))
            require(uuid.matches(Regex("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))) {
                "Некоректний UUID"
            }
            val host = uri.host ?: error("Не вказано адресу сервера")
            val port = uri.port
            require(port in 1..65535) { "Некоректний порт сервера" }

            val params = parseQuery(uri.rawQuery.orEmpty())
            val security = params["security"].orEmpty().ifBlank { "none" }
            val network = params["type"].orEmpty().ifBlank { "tcp" }
            val encryption = params["encryption"].orEmpty().ifBlank { "none" }
            val flow = params["flow"]?.takeIf { it.isNotBlank() }

            require(security == "reality" || security == "tls") { "Поки підтримується security=reality або security=tls" }
            require(network in setOf("tcp", "ws", "grpc", "xhttp")) { "Непідтримуваний транспорт: $network" }
            if (security == "reality") {
                require(!params["pbk"].isNullOrBlank()) { "Для REALITY потрібен параметр pbk" }
                require(!params["sni"].isNullOrBlank()) { "Для REALITY потрібен параметр sni" }
            }
            if (flow != null) require(flow == "xtls-rprx-vision") { "Непідтримуваний flow: $flow" }

            ProfileParseResult.Success(
                VlessRealityProfile(
                    id = uuid,
                    host = host,
                    port = port,
                    name = decode(uri.rawFragment.orEmpty()).ifBlank { host },
                    encryption = encryption,
                    flow = flow,
                    network = network,
                    security = security,
                    fingerprint = params["fp"],
                    publicKey = params["pbk"],
                    shortId = params["sid"],
                    serverName = params["sni"],
                    spiderX = params["spx"],
                    extraParameters = params.filterKeys { it !in known }
                )
            )
        } catch (e: Exception) {
            ProfileParseResult.Error(e.message ?: "Не вдалося розібрати посилання")
        }
    }

    private fun parseQuery(raw: String): Map<String, String> =
        raw.split('&').filter { it.isNotBlank() }.associate { part ->
            val key = part.substringBefore('=')
            val value = part.substringAfter('=', "")
            decode(key) to decode(value)
        }

    // URLDecoder is form-oriented and turns '+' into a space. URI query values are
    // percent-decoded here while literal plus signs remain plus signs.
    private fun decode(value: String): String =
        URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8.name())
}
