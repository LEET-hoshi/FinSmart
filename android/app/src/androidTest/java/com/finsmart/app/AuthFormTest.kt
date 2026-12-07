package com.finsmart.app

import android.app.Application
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.finsmart.app.ui.screens.AuthScreen
import com.finsmart.app.ui.viewmodel.AuthViewModel
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import org.junit.Rule
import org.junit.Test

class AuthFormTest {
    @get:Rule val compose = createComposeRule()

    @Test fun authDisplaysApiMessageAndHandlesConnectionFailure() = kotlinx.coroutines.runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        var offline = false
        val client = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            if (offline) throw java.net.ConnectException("connection failed")
            okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1)
                .code(409).message("Conflict").body(
                    """{"message":"Почта уже используется"}""".toResponseBody("application/json".toMediaType())
                ).build()
        }.build()
        val api = retrofit2.Retrofit.Builder().baseUrl("http://localhost/").client(client)
            .addConverterFactory(retrofit2.converter.gson.GsonConverterFactory.create()).build()
            .create(com.finsmart.app.data.ApiService::class.java)
        val repository = com.finsmart.app.data.AppRepository(app, api,
            com.finsmart.app.data.local.AppDatabase.getInstance(app), com.finsmart.app.utils.TokenManager(app))
        for (register in listOf(false, true)) {
            offline = false
            org.junit.Assert.assertEquals("Почта уже используется",
                repository.authenticate("example@test.local", "password123", false, register))
            offline = true
            org.junit.Assert.assertEquals("Нет связи с сервером",
                repository.authenticate("example@test.local", "password123", false, register))
        }
    }

    @Test fun registrationUsesSeparateFormAndValidatesConfirmation() {
        val auth = AuthViewModel(ApplicationProvider.getApplicationContext<Application>())
        compose.setContent { AuthScreen(auth) }
        compose.onNodeWithText("Зарегистрироваться").performClick()
        compose.onNodeWithText("Регистрация").assertExists()
        val inputs = compose.onAllNodes(hasSetTextAction())
        inputs[0].performClick()
        inputs[0].performTextInput("user@example.test")
        inputs[0].performImeAction()
        inputs[1].assertIsFocused().performTextInput("password123")
        inputs[2].performTextInput("different")
        inputs[2].performImeAction()
        compose.onNodeWithText("Пароли не совпадают").assertExists()
        compose.onNodeWithText("Вернуться ко входу").performClick()
        compose.onNodeWithText("Повторите пароль").assertDoesNotExist()
    }
}
