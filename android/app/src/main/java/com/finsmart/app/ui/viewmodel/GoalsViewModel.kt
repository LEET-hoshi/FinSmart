package com.finsmart.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.finsmart.app.data.RetrofitClient
import com.finsmart.app.data.errorMessage
import com.finsmart.app.data.model.*
import com.google.gson.JsonObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Response

class GoalsViewModel(application: Application) : AndroidViewModel(application) {
    private val api = RetrofitClient.createApi(application)
    val goals = MutableStateFlow<List<Goal>>(emptyList())
    val categories = MutableStateFlow<List<Category>>(emptyList())
    val busy = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)

    init {
        reload()
        viewModelScope.launch {
            try {
                categories.value = api.categories().body().orEmpty()
            } catch (_: java.io.IOException) { /* Reloaded when returning to the screen. */ }
        }
    }

    private suspend fun fetch() {
        val response = api.getGoals()
        if (response.isSuccessful) goals.value = response.body().orEmpty()
        else error.value = response.errorMessage()
    }

    fun reload() = execute { fetch() }

    private fun execute(action: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        error.value = null
        viewModelScope.launch {
            try {
                action()
            } catch (_: java.io.IOException) {
                error.value = "Нет связи с сервером"
            } finally {
                busy.value = false
            }
        }
    }

    private fun change(done: () -> Unit, request: suspend () -> Response<*>) = execute {
        val result = request()
        if (result.isSuccessful) {
            done()
            fetch()
        } else error.value = result.errorMessage()
    }

    fun save(id: String?, goal: GoalCreate, done: () -> Unit) = change(done) {
        if (id == null) api.createGoal(goal) else {
            val fields = JsonObject().apply {
                addProperty("title", goal.title)
                addProperty("targetAmount", goal.targetAmount)
                addProperty("deadline", goal.deadline)
                if (goal.type == "spending_limit") addProperty("category", goal.category)
            }
            patch(id, fields)
        }
    }

    private suspend fun patch(id: String, fields: JsonObject) =
        api.editGoal(id, fields.toString().toRequestBody("application/json".toMediaType()))

    fun deposit(id: String, amount: String, done: () -> Unit) = change(done) {
        patch(id, JsonObject().apply { addProperty("deposit", amount) })
    }

    fun delete(id: String, done: () -> Unit) = change(done) { api.deleteGoal(id) }
}
