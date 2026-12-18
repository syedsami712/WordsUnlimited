package com.sami.wordsunlimited

import androidx.compose.ui.graphics.Color
import com.google.firebase.auth.FirebaseAuth
import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import java.io.IOException
import java.util.concurrent.TimeUnit

data class AttemptDto(
    val word: String,
    val colors: List<String>
)

data class GlobalDistributionDto(
    val tries: Map<String, Long> = emptyMap(),
    val fails: Long = 0L,
    val totalPlays: Long = 0L,
    val highestScore: Long = 0L,
    val leastAttempts: Int? = null
)

data class GameStateResponse(
    val level: Int,
    val status: String,
    val attempts: List<AttemptDto> = emptyList(),
    val keyboardState: Map<String, String> = emptyMap(),
    val targetWord: String? = null,
    val pointsEarned: Int? = null,
    val globalDistribution: GlobalDistributionDto? = null
)

data class GuessRequest(
    val word: String
)

data class GuessResponse(
    val level: Int,
    val attempt: AttemptDto,
    val attempts: List<AttemptDto> = emptyList(),
    val keyboardState: Map<String, String> = emptyMap(),
    val status: String,
    val pointsEarned: Int? = null,
    val targetWord: String? = null,
    val globalDistribution: GlobalDistributionDto? = null
)

data class UserStatsResponse(
    val gamesPlayed: Long = 0L,
    val wins: Long = 0L,
    val losses: Long = 0L,
    val totalScore: Long = 0L,
    val level: Long = 1L,
    val wordsPlayed: List<String> = emptyList()
)

private data class ApiErrorResponse(
    val error: String? = null
)

class ApiException(
    val statusCode: Int,
    override val message: String
) : Exception(message)

class OfflineException(
    override val message: String = "Offline. Check your internet connection and try again."
) : Exception(message)

interface WordsUnlimitedApiService {
    @GET("api/game/current")
    suspend fun getCurrentGame(): GameStateResponse

    @POST("api/game/guess")
    suspend fun submitGuess(@Body body: GuessRequest): GuessResponse

    @POST("api/game/next")
    suspend fun nextLevel(): GameStateResponse

    @GET("api/stats/me")
    suspend fun getMyStats(): UserStatsResponse
}

/**
 * Retrofit client for the server-authoritative WordsUnlimited REST API.
 * Automatically attaches the signed-in Firebase user's ID token to every request.
 */
object ApiClient {
    private const val BASE_URL = "https://wordsunlimited.vercel.app/"

    private val gson = Gson()

    private val authInterceptor = Interceptor { chain ->
        val token = runBlocking {
            val auth = FirebaseAuth.getInstance()
            val user = auth.currentUser ?: AuthManager.ensureSignedIn(auth)
            user.getIdToken(false).await()?.token
        }

        val requestBuilder = chain.request().newBuilder()
        if (!token.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer $token")
        }
        chain.proceed(requestBuilder.build())
    }

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(authInterceptor)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val service: WordsUnlimitedApiService = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()
        .create(WordsUnlimitedApiService::class.java)

    suspend fun getCurrentGame(): GameStateResponse = executeRequest {
        service.getCurrentGame()
    }

    suspend fun submitGuess(word: String): GuessResponse = executeRequest {
        service.submitGuess(GuessRequest(word = word))
    }

    suspend fun nextLevel(): GameStateResponse = executeRequest {
        service.nextLevel()
    }

    suspend fun getMyStats(): UserStatsResponse = executeRequest {
        service.getMyStats()
    }

    private suspend inline fun <T> executeRequest(crossinline block: suspend () -> T): T {
        return try {
            block()
        } catch (e: HttpException) {
            val rawBody = e.response()?.errorBody()?.string()
            val parsedMessage = try {
                if (!rawBody.isNullOrBlank()) {
                    gson.fromJson(rawBody, ApiErrorResponse::class.java)?.error
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
            throw ApiException(
                statusCode = e.code(),
                message = parsedMessage?.takeIf { it.isNotBlank() }
                    ?: "Request failed (${e.code()})"
            )
        } catch (e: IOException) {
            throw OfflineException()
        }
    }

    fun mapTileColor(colorName: String?): Color {
        return when (colorName?.uppercase()) {
            "GREEN" -> WordleColors.correctGreen
            "YELLOW" -> WordleColors.presentYellow
            "GRAY" -> WordleColors.absentGray
            else -> WordleColors.gridEmpty
        }
    }
}
