package ru.finsmart.server.auth

import io.ktor.http.HttpStatusCode
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.finsmart.server.common.ApiException
import ru.finsmart.server.common.DemoAccountConfig
import ru.finsmart.server.common.DEMO_RATE_LIMIT
import ru.finsmart.server.common.AUTH_RATE_LIMIT
import ru.finsmart.server.common.receiveJson
import javax.sql.DataSource

fun Route.authRoutes(service: AuthService, demo: DemoAccountConfig, dataSource: DataSource) {
    route("/auth") {
        rateLimit(AUTH_RATE_LIMIT) {
            post("/register") {
                val response = service.register(call.receiveJson<CredentialsRequest>())
                call.respond(HttpStatusCode.Created, response)
            }
            post("/login") {
                call.respond(service.login(call.receiveJson<CredentialsRequest>()))
            }
        }
        rateLimit(DEMO_RATE_LIMIT) {
            post("/demo") {
                if (!demo.enabled) throw ApiException.notFound()
                val credentials = call.receiveJson<CredentialsRequest>()
                if (!demo.email.trim().equals(credentials.email?.trim(), ignoreCase = true) ||
                    credentials.password != demo.password
                ) throw ApiException.unauthorized()
                withContext(Dispatchers.IO) { DemoAccountSeeder.reset(dataSource, demo) }
                call.respond(service.login(credentials))
            }
        }
        post("/refresh") {
            call.respond(service.refresh(call.receiveJson<RefreshRequest>()))
        }
        post("/logout") {
            service.logout(call.receiveJson<RefreshRequest>())
            call.respond(HttpStatusCode.NoContent)
        }
    }
}
