package ru.finsmart.server

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DepositsTest {
    @Test
    fun catalogReloadsWithoutRestart() = testApplication {
        val file = Files.createTempFile("deposits", ".json")
        try {
            application {
                install(ContentNegotiation) { json() }
                routing { depositRoutes(file) }
            }
            assertEquals(HttpStatusCode.ServiceUnavailable, client.get("/deposits").status)
            Files.writeString(file, "[]")
            assertEquals("[]", client.get("/deposits").bodyAsText())
            Files.writeString(file, """[{"sourceId":"banki-1","bank":"Банк","title":"Вклад","currency":"RUB",
                "ratePercent":{"min":10,"max":12},"catalogueRatePercent":{"min":10,"max":12},
                "effectiveRatePercent":null,"amount":{"min":1000,"max":null},"termDays":{"min":30,"max":90},
                "url":"https://www.banki.ru/products/deposits/deposit/1/","checkedAt":"2026-12-22T00:00:00Z"}]""")
            val response = client.get("/deposits")
            assertEquals(HttpStatusCode.OK, response.status)
            assertTrue(response.bodyAsText().contains("banki-1"))
        } finally {
            Files.deleteIfExists(file)
        }
    }
}
