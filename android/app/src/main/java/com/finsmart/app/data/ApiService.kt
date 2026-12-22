package com.finsmart.app.data

import com.finsmart.app.data.model.*
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.*

interface ApiService {
    @GET("deposits")
    suspend fun getDeposits(): Response<List<DepositItem>>

    @POST("auth/register")
    suspend fun register(@Body request: AuthRequest): Response<AuthResponse>

    @POST("auth/login")
    suspend fun login(@Body request: AuthRequest): Response<AuthResponse>

    @POST("auth/demo")
    suspend fun demoLogin(@Header("X-Demo-Installation") installation: String, @Body request: AuthRequest): Response<AuthResponse>

    @POST("auth/logout")
    suspend fun logout(@Body request: RefreshRequest): Response<Unit>

    @GET("categories")
    suspend fun categories(): Response<List<Category>>

    @PATCH("goals/{id}")
    suspend fun editGoal(@Path("id") id: String, @Body changes: okhttp3.RequestBody): Response<Goal>

    @DELETE("goals/{id}")
    suspend fun deleteGoal(@Path("id") id: String): Response<Unit>

    @POST("auth/refresh")
    suspend fun refreshToken(@Body request: RefreshRequest): Response<AuthResponse>

    @Multipart
    @POST("transactions/import")
    suspend fun importCsv(@Part file: MultipartBody.Part): Response<ImportResult>

    @GET("transactions")
    suspend fun getTransactions(
        @Query("month") month: String? = null,
        @Query("category") category: String? = null,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): Response<TransactionResponse>

    @PATCH("transactions/{id}/category")
    suspend fun updateTransactionCategory(
        @Path("id") id: String,
        @Body body: Map<String, String>
    ): Response<Transaction>

    @GET("analytics/summary")
    suspend fun getAnalyticsSummary(@Query("month") month: String): Response<AnalyticsSummary>

    @GET("offers")
    suspend fun getOffers(
        @Query("category") category: String? = null,
        @Query("region") region: String? = null
    ): Response<OfferList>

    @GET("profile/budget")
    suspend fun budget(): Response<BudgetResponse>

    @PUT("profile/budget")
    suspend fun saveBudget(@Body profile: BudgetProfile): Response<Unit>

    @GET("goals/{id}/plan")
    suspend fun savingPlan(@Path("id") id: String): Response<SavingPlan>

    @GET("goals")
    suspend fun getGoals(): Response<List<Goal>>

    @POST("goals")
    suspend fun createGoal(@Body body: GoalCreate): Response<Goal>

    @GET("ai/recommendation")
    suspend fun getRecommendation(@Query("month") month: String): Response<Recommendation>
}
