package ru.finsmart.server

import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import ru.finsmart.server.auth.DemoAccountSeeder
import ru.finsmart.server.common.AppConfig
import java.util.UUID
import kotlin.test.*

class DemoGoalsTest {
    @Test
    fun freshDemoAndGoalLifecycle() = testApplication {
        val config = AppConfig.fromEnv(mapOf("JWT_SECRET" to "test-secret-test-secret-test-secret!!",
            "DEMO_ACCOUNT_ENABLED" to "true", "DEMO_ACCOUNT_EMAIL" to "demo-${UUID.randomUUID()}@test.local"))
        val ds = TestDatabase.dataSource
        repeat(2) { DemoAccountSeeder.seed(ds, config.demoAccount) }
        application { module(config, ds) }
        suspend fun token(route: String, email: String, password: String): String {
            val r = client.post(route) {
                contentType(ContentType.Application.Json)
                setBody("""{"email":"$email","password":"$password"}""")
            }
            return Json.parseToJsonElement(r.bodyAsText()).jsonObject.getValue("accessToken").jsonPrimitive.content
        }
        val demo = token("/auth/demo", config.demoAccount.email, config.demoAccount.password)
        val other = token("/auth/register", "fresh-${UUID.randomUUID()}@test.local", "password123")
        suspend fun goals(t: String) = Json.parseToJsonElement(client.get("/goals") { bearerAuth(t) }.bodyAsText()).jsonArray
        assertTrue(goals(other).isEmpty())
        val initial = goals(demo).map { it.jsonObject }
        assertEquals(2, initial.size)
        val limit = initial.single { it.getValue("type").jsonPrimitive.content == "spending_limit" }
        assertEquals("3200.00", limit.getValue("currentAmount").jsonPrimitive.content)
        val history = Json.parseToJsonElement(client.get("/transactions") { bearerAuth(demo) }.bodyAsText()).jsonObject
        assertEquals(8, history.getValue("total").jsonPrimitive.int)
        assertEquals(2, history.getValue("items").jsonArray.map { it.jsonObject.getValue("date").jsonPrimitive.content.take(7) }.distinct().size)
        suspend fun budgetPut(auth: String, json: String) = client.put("/profile/budget") {
            bearerAuth(auth); contentType(ContentType.Application.Json); setBody(json)
        }
        assertEquals(HttpStatusCode.NoContent, budgetPut(demo,"""{"expenses":"40000"}""").status)
        assertEquals(HttpStatusCode.BadRequest, budgetPut(other,"""{"income":"-1"}""").status)
        assertEquals(HttpStatusCode.NoContent,budgetPut(other,"""{"incomeType":"variable","income":"48000","expenses":"43000","reserve":"2000"}""").status)
        val budget = Json.parseToJsonElement(client.get("/profile/budget") { bearerAuth(other) }.bodyAsText()).jsonObject
        assertEquals("48000.00",budget.getValue("profile").jsonObject.getValue("income").jsonPrimitive.content)
        assertTrue(budget.getValue("months").jsonArray.isEmpty())
        val newGoal = client.post("/goals") {
            bearerAuth(other); contentType(ContentType.Application.Json)
            setBody("""{"title":"Test","targetAmount":"60000","currentAmount":"15000","deadline":"${java.time.LocalDate.now(ru.finsmart.server.goals.BUSINESS_ZONE).plusMonths(9)}"}""")
        }
        val goalId = Json.parseToJsonElement(newGoal.bodyAsText()).jsonObject.getValue("id").jsonPrimitive.content
        val planPath = "/goals/$goalId/plan"
        assertEquals(HttpStatusCode.NotFound,client.get(planPath) { bearerAuth(demo) }.status)
        val plan = Json.parseToJsonElement(client.get(planPath) { bearerAuth(other) }.bodyAsText()).jsonObject
        assertEquals("3000.00",plan.getValue("available").jsonPrimitive.content)
        assertEquals("5000.00",plan.getValue("needed").jsonPrimitive.content)
        assertEquals(HttpStatusCode.NoContent,budgetPut(other,"{}").status)
        val quick = Json.parseToJsonElement(client.get(planPath) { bearerAuth(other) }.bodyAsText()).jsonObject
        assertEquals("no_budget",quick.getValue("status").jsonPrimitive.content)
        val saving = initial.single { it.getValue("type").jsonPrimitive.content == "saving" }
        val path = "/goals/" + saving.getValue("id").jsonPrimitive.content
        suspend fun update(json: String) = client.patch(path) {
            bearerAuth(demo); contentType(ContentType.Application.Json); setBody(json)
        }
        coroutineScope {
            List(2) { async { assertEquals(HttpStatusCode.OK, update("""{"deposit":"120.50"}""").status) } }.awaitAll()
        }
        val edited = Json.parseToJsonElement(update("""{"title":"Test","deadline":null}""").bodyAsText()).jsonObject
        assertEquals("15241.00", edited.getValue("currentAmount").jsonPrimitive.content)
        assertEquals(JsonNull, edited["deadline"] ?: JsonNull)
        assertEquals(HttpStatusCode.NotFound, client.delete(path) { bearerAuth(other) }.status)
        assertEquals(HttpStatusCode.NoContent, client.delete(path) { bearerAuth(demo) }.status)
        DemoAccountSeeder.seed(ds, config.demoAccount)
        assertEquals(1, goals(demo).size)
        assertEquals(HttpStatusCode.NotFound, update("""{"deposit":"1"}""").status)
        val again = token("/auth/demo", config.demoAccount.email, config.demoAccount.password)
        val reset = goals(again).map { it.jsonObject }
        assertEquals(2, reset.size)
        assertEquals("15000.00", reset.single { it.getValue("type").jsonPrimitive.content == "saving" }.getValue("currentAmount").jsonPrimitive.content)
        val demoBudget = Json.parseToJsonElement(client.get("/profile/budget") { bearerAuth(again) }.bodyAsText()).jsonObject
        assertEquals("30000.00", demoBudget.getValue("profile").jsonObject.getValue("expenses").jsonPrimitive.content)
        assertEquals(true, demoBudget.getValue("editable").jsonPrimitive.boolean)
    }
}
