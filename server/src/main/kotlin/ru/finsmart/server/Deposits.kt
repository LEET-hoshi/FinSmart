package ru.finsmart.server

import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path

@Serializable
data class DepositRange(val min: Double, val max: Double?)

@Serializable
data class Deposit(
    val sourceId: String, val bank: String, val title: String, val currency: String,
    val ratePercent: DepositRange, val catalogueRatePercent: DepositRange,
    val effectiveRatePercent: Double?, val termDays: DepositRange, val amount: DepositRange,
    val url: String, val checkedAt: String
)

fun Route.depositRoutes(file: Path = System.getenv("DEPOSITS_FILE")?.let { Path.of(it) }
    ?: Path.of(if (Files.isDirectory(Path.of("server"))) "." else "..", "build/generated/deposits/deposits.json")) {
    get("/deposits") {
        val items = withContext(Dispatchers.IO) {
            runCatching { Json.decodeFromString<List<Deposit>>(Files.readString(file)) }.getOrNull()
        }
        if (items == null) call.respond(HttpStatusCode.ServiceUnavailable, mapOf("message" to "Каталог вкладов недоступен"))
        else call.respond(items)
    }
}
