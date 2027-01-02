package io.commitship.core.github

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class OAuthDeviceCodeResponse(
    @SerialName("device_code") val deviceCode: String = "",
    @SerialName("user_code") val userCode: String = "",
    @SerialName("verification_uri") val verificationUri: String = "https://github.com/login/device",
    @SerialName("expires_in") val expiresIn: Int = 900,
    val interval: Int = 5,
    val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null,
)

@Serializable
data class OAuthDeviceTokenResponse(
    @SerialName("access_token") val accessToken: String = "",
    @SerialName("token_type") val tokenType: String = "",
    val scope: String = "",
    val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null,
    val interval: Int? = null,
)

/**
 * GitHub OAuth Device Flow client (`https://github.com/login/device/code` &
 * `https://github.com/login/oauth/access_token`) strictly restricted to HTTPS `github.com`.
 */
class GitHubOAuthDeviceFlow(
    httpClient: OkHttpClient = GitHubApiClient.defaultClient(),
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client = httpClient.newBuilder()
        .addNetworkInterceptor { chain ->
            val u = chain.request().url
            if (!u.scheme.equals("https", true) || !u.host.equals("github.com", true)) {
                throw SecurityException("OAuth Device Flow restricted strictly to https://github.com")
            }
            chain.proceed(chain.request())
        }
        .build()

    suspend fun requestDeviceCode(
        clientId: String,
        scope: String = "repo workflow gist read:user notifications",
    ): OAuthDeviceCodeResponse = withContext(Dispatchers.IO) {
        require(clientId.isNotBlank()) { "GitHub OAuth App Client ID is required" }
        val form = FormBody.Builder()
            .add("client_id", clientId.trim())
            .add("scope", scope)
            .build()
        val req = Request.Builder()
            .url("https://github.com/login/device/code")
            .header("Accept", "application/json")
            .header("User-Agent", "CommitShip/3.6.0 (Android; FOSS)")
            .post(form)
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            val parsed = json.decodeFromString<OAuthDeviceCodeResponse>(raw)
            if (!parsed.error.isNullOrBlank()) {
                throw IllegalStateException(parsed.errorDescription ?: parsed.error)
            }
            parsed
        }
    }

    suspend fun pollAccessToken(
        clientId: String,
        deviceCode: String,
    ): OAuthDeviceTokenResponse = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("client_id", clientId.trim())
            .add("device_code", deviceCode.trim())
            .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
            .build()
        val req = Request.Builder()
            .url("https://github.com/login/oauth/access_token")
            .header("Accept", "application/json")
            .header("User-Agent", "CommitShip/3.6.0 (Android; FOSS)")
            .post(form)
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            json.decodeFromString<OAuthDeviceTokenResponse>(raw)
        }
    }
}
