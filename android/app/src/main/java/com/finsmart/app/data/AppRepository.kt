package com.finsmart.app.data

import android.content.Context
import com.finsmart.app.data.local.*
import com.finsmart.app.data.model.*
import com.finsmart.app.utils.TokenManager
import kotlinx.coroutines.flow.Flow
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File

class AppRepository(
    private val context: Context,
    private val api: ApiService,
    private val db: AppDatabase,
    private val tokenManager: TokenManager
) {
    private val dao = db.appDao()

    suspend fun authenticate(email: String, password: String, demo: Boolean, register: Boolean): String? {
        val credentials = AuthRequest(email.trim(), password)
        val response = try {
            when {
                demo -> api.demoLogin(tokenManager.demoInstallationId(), credentials)
                register -> api.register(credentials)
                else -> api.login(credentials)
            }
        } catch (e: java.io.IOException) {
            return "Нет связи с сервером"
        }
        val session = response.body()
        if (!response.isSuccessful || session == null) return response.errorMessage()
        clearCache()
        tokenManager.saveToken(session.accessToken)
        tokenManager.saveRefreshToken(session.refreshToken)
        tokenManager.saveEmail(session.user.email)
        return null
    }

    private suspend fun clearCache() = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        db.clearAllTables()
    }

    suspend fun logout() {
        val refresh = tokenManager.getRefreshToken()
        try {
            if (refresh != null) api.logout(RefreshRequest(refresh))
        } catch (_: java.io.IOException) {
            // Local sign-out must also work offline.
        } finally {
            tokenManager.clearToken()
            clearCache()
        }
    }

    fun getTransactionsFlow(): Flow<List<TransactionEntity>> = dao.getTransactions()

    suspend fun syncTransactions(): Boolean {
        val entities = mutableListOf<TransactionEntity>()
        try {
            do {
                val response = api.getTransactions(offset = entities.size)
                val page = response.body() ?: return false
                if (!response.isSuccessful || page.offset != entities.size) return false
                entities += page.items.map {
                    TransactionEntity(
                        id = it.id, operationId = it.operationId, date = it.date,
                        amount = it.amount, currency = it.currency, description = it.description,
                        mcc = it.mcc, category = it.category, categoryManual = it.categoryManual
                    )
                }
                if (page.items.isEmpty() && entities.size < page.total) return false
            } while (entities.size < page.total)
            if (entities.distinctBy { it.id }.size != entities.size) return false
            dao.replaceTransactions(entities)
            return true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            return false
        }
    }

    suspend fun updateCategory(id: String, category: String): Boolean {
        return try {
            val res = api.updateTransactionCategory(id, mapOf("category" to category))
            if (res.isSuccessful) {
                dao.updateTransactionCategory(id, category)
                true
            } else false
        } catch (e: Exception) {
            false
        }
    }

    suspend fun importCsv(file: File): ImportResult? {
        return try {
            val mediaType = if (file.extension.equals("xlsx", ignoreCase = true)) {
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            } else {
                "text/csv"
            }
            val requestFile = file.asRequestBody(mediaType.toMediaTypeOrNull())
            val body = MultipartBody.Part.createFormData("file", file.name, requestFile)
            val res = api.importCsv(body)
            if (res.isSuccessful) res.body() else null
        } catch (e: Exception) {
            null
        }
    }

    fun getOffersFlow(category: String? = null): Flow<List<OfferEntity>> = dao.getOffersByCategory(category)

    suspend fun syncOffers(category: String? = null): Boolean {
        return try {
            val res = api.getOffers(category = category)
            if (res.isSuccessful && res.body() != null) {
                val entities = res.body()!!.items.map {
                    OfferEntity(
                        id = it.id, sourceId = it.sourceId, title = it.title, category = it.category,
                        regularPrice = it.regularPrice, salePrice = it.salePrice, currency = it.currency,
                        validFrom = it.validFrom, validTo = it.validTo, conditions = it.conditions,
                        url = it.url, region = it.region, checkedAt = it.checkedAt, potentialSaving = it.potentialSaving
                    )
                }
                dao.insertOffers(entities)
                true
            } else false
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun getAnalytics(month: String): AnalyticsSummary? {
        return try {
            val res = api.getAnalyticsSummary(month)
            if (res.isSuccessful) res.body() else null
        } catch (e: Exception) { null }
    }

    suspend fun getRecommendation(month: String): Recommendation? {
        return try {
            val res = api.getRecommendation(month)
            if (res.isSuccessful) res.body() else null
        } catch (e: Exception) { null }
    }
}
