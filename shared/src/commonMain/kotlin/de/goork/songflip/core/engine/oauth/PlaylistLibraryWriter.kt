package de.goork.songflip.core.engine.oauth

import de.goork.songflip.core.engine.createPlatformHttpClient
import de.goork.songflip.core.engine.getCurrentTimeMillis
import de.goork.songflip.core.model.PlaylistTrackItem
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class DeveloperTokenResponse(
    val token: String,
    val expiresAtMs: Long
)

enum class LibraryWriteError {
    AUTH_EXPIRED,
    SUBSCRIPTION_REQUIRED,
    RATE_LIMITED,
    INVALID_INPUT,
    NETWORK_ERROR,
    API_ERROR
}

sealed class LibraryWriteResult {
    data class Success(
        val playlistId: String,
        val openUrl: String,
        val addedTracks: Int
    ) : LibraryWriteResult()

    data class Failure(
        val error: LibraryWriteError,
        val message: String,
        val httpStatus: Int? = null
    ) : LibraryWriteResult()
}

/**
 * Client-direct playlist writer for Apple Music (MusicKit REST) and TIDAL OpenAPI v2 (#310).
 * Executes writes directly from the user's device using local tokens; zero server token storage.
 */
class PlaylistLibraryWriter(
    private val client: HttpClient = createPlatformHttpClient()
) {
    constructor() : this(createPlatformHttpClient())

    companion object {
        val shared: PlaylistLibraryWriter by lazy { PlaylistLibraryWriter() }
        private const val TIDAL_ITEM_BATCH_SIZE = 20
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * Creates a playlist in the user's Apple Music iCloud library via POST /v1/me/library/playlists.
     */
    suspend fun createAppleMusicPlaylist(
        title: String,
        description: String?,
        trackIds: List<String>,
        developerToken: String,
        musicUserToken: String
    ): LibraryWriteResult {
        val cleanIds = trackIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(200)
        if (cleanIds.isEmpty() || developerToken.isBlank() || musicUserToken.isBlank()) {
            return LibraryWriteResult.Failure(
                error = LibraryWriteError.INVALID_INPUT,
                message = "Missing Apple Music tokens or matched track IDs."
            )
        }

        val payload = buildJsonObject {
            put("attributes", buildJsonObject {
                put("name", title.ifBlank { "SongFlip Playlist" })
                if (!description.isNullOrBlank()) {
                    put("description", description)
                }
            })
            put("relationships", buildJsonObject {
                put("tracks", buildJsonObject {
                    put("data", buildJsonArray {
                        for (id in cleanIds) {
                            add(buildJsonObject {
                                put("id", id)
                                put("type", "songs")
                            })
                        }
                    })
                })
            })
        }.toString()

        return try {
            val response = client.post("https://api.music.apple.com/v1/me/library/playlists") {
                header(HttpHeaders.Authorization, "Bearer $developerToken")
                header("Music-User-Token", musicUserToken)
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
            val statusCode = response.status.value
            val bodyText = response.bodyAsText()
            if (response.status.isSuccess()) {
                val root = json.parseToJsonElement(bodyText).jsonObject
                val firstItem = root["data"]?.jsonArray?.firstOrNull()?.jsonObject
                val playlistId = firstItem?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()
                if (playlistId.isBlank()) {
                    return LibraryWriteResult.Failure(
                        error = LibraryWriteError.API_ERROR,
                        message = "Apple Music created the playlist without returning an ID.",
                        httpStatus = statusCode
                    )
                }
                val attrs = firstItem?.get("attributes")?.jsonObject
                val attrUrl = attrs?.get("url")?.jsonPrimitive?.contentOrNull?.takeIf {
                    it.startsWith("https://music.apple.com/") && !it.contains("/library/playlist/p.", ignoreCase = true)
                }
                val globalId = attrs?.get("playParams")?.jsonObject?.get("globalId")?.jsonPrimitive?.contentOrNull?.takeIf {
                    it.startsWith("pl.")
                }
                val openUrl = attrUrl ?: if (globalId != null) {
                    "https://music.apple.com/playlist/$globalId"
                } else {
                    "https://music.apple.com/library/playlist/$playlistId"
                }
                LibraryWriteResult.Success(
                    playlistId = playlistId,
                    openUrl = openUrl,
                    addedTracks = cleanIds.size
                )
            } else {
                mapHttpFailure(statusCode, "Apple Music")
            }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            LibraryWriteResult.Failure(
                error = LibraryWriteError.NETWORK_ERROR,
                message = e.message ?: "Apple Music request failed."
            )
        }
    }

    /**
     * Exchanges a TIDAL OAuth 2.0 + PKCE authorization code for an access/refresh token pair.
     */
    suspend fun exchangeTidalCodeForToken(
        clientId: String,
        code: String,
        redirectUri: String,
        codeVerifier: String
    ): OAuthProviderToken? {
        val formBody = listOf(
            "grant_type=authorization_code",
            "client_id=${clientId.encodeURLParameter()}",
            "code=${code.encodeURLParameter()}",
            "redirect_uri=${redirectUri.encodeURLParameter()}",
            "code_verifier=${codeVerifier.encodeURLParameter()}"
        ).joinToString("&")

        return try {
            val response = client.post("https://auth.tidal.com/v1/oauth2/token") {
                contentType(ContentType.Application.FormUrlEncoded)
                setBody(formBody)
            }
            if (!response.status.isSuccess()) return null
            val obj = json.parseToJsonElement(response.bodyAsText()).jsonObject
            val accessToken = obj["access_token"]?.jsonPrimitive?.contentOrNull ?: return null
            val refreshToken = obj["refresh_token"]?.jsonPrimitive?.contentOrNull
            val expiresIn = obj["expires_in"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 3600L
            val scope = obj["scope"]?.jsonPrimitive?.contentOrNull
            OAuthProviderToken(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtMs = getCurrentTimeMillis() + expiresIn * 1000L,
                scope = scope
            )
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            null
        }
    }

    /**
     * Refreshes an expired TIDAL OAuth 2.0 access token using the stored refresh token.
     * Preserves the existing refresh token if TIDAL does not rotate it.
     */
    suspend fun refreshTidalAccessToken(
        clientId: String,
        refreshToken: String
    ): OAuthProviderToken? {
        if (clientId.isBlank() || refreshToken.isBlank()) return null
        val formBody = listOf(
            "grant_type=refresh_token",
            "client_id=${clientId.encodeURLParameter()}",
            "refresh_token=${refreshToken.encodeURLParameter()}"
        ).joinToString("&")

        return try {
            val response = client.post("https://auth.tidal.com/v1/oauth2/token") {
                contentType(ContentType.Application.FormUrlEncoded)
                setBody(formBody)
            }
            if (!response.status.isSuccess()) return null
            val obj = json.parseToJsonElement(response.bodyAsText()).jsonObject
            val accessToken = obj["access_token"]?.jsonPrimitive?.contentOrNull ?: return null
            val rotatedRefresh = obj["refresh_token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: refreshToken
            val expiresIn = obj["expires_in"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 3600L
            val scope = obj["scope"]?.jsonPrimitive?.contentOrNull
            OAuthProviderToken(
                accessToken = accessToken,
                refreshToken = rotatedRefresh,
                expiresAtMs = getCurrentTimeMillis() + expiresIn * 1000L,
                scope = scope
            )
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            null
        }
    }

    /**
     * Fetches a short-lived Apple Music Developer Token (JWT) from the PRO-gated SongFlip backend.
     */
    suspend fun fetchAppleMusicDeveloperToken(
        endpointUrl: String,
        proAuthToken: String,
        appCheckToken: String? = null
    ): DeveloperTokenResponse? {
        if (endpointUrl.isBlank() || proAuthToken.isBlank()) return null
        return try {
            val response = client.get(endpointUrl) {
                header(HttpHeaders.Authorization, "Bearer $proAuthToken")
                header("x-web-client", "songflip-app")
                if (!appCheckToken.isNullOrBlank()) {
                    header("X-Firebase-AppCheck", appCheckToken)
                }
            }
            if (!response.status.isSuccess()) return null
            val obj = json.parseToJsonElement(response.bodyAsText()).jsonObject
            val token = obj["token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
            val expiresAt = obj["expiresAt"]?.jsonPrimitive?.longOrNull ?: (getCurrentTimeMillis() + 3_600_000L)
            DeveloperTokenResponse(token = token, expiresAtMs = expiresAt)
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            null
        }
    }

    /**
     * Extracts up to 200 unique target track IDs from matched playlist items, falling back to URL parsing.
     */
    fun extractMatchedTrackIds(targetPlatformKey: String, tracks: List<PlaylistTrackItem>): List<String> {
        val result = ArrayList<String>(tracks.size.coerceAtMost(200))
        val seen = HashSet<String>()
        for (track in tracks) {
            if (!track.matched) continue
            val id = track.targetId?.trim()?.takeIf { it.isNotEmpty() }
                ?: extractTrackIdFromTargetUrl(targetPlatformKey, track.targetUrl)
            if (!id.isNullOrBlank() && seen.add(id)) {
                result.add(id)
                if (result.size >= 200) break
            }
        }
        return result
    }

    fun extractTrackIdFromTargetUrl(targetPlatformKey: String, targetUrl: String?): String? {
        val url = targetUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when (targetPlatformKey) {
            "appleMusic" -> {
                Regex("[?&]i=(\\d+)").find(url)?.groupValues?.getOrNull(1)
                    ?: Regex("/song/(?:[^/]+/)?(\\d+)").find(url)?.groupValues?.getOrNull(1)
            }
            "tidal" -> {
                Regex("/track/(\\d+)").find(url)?.groupValues?.getOrNull(1)
            }
            else -> null
        }
    }

    /**
     * Creates a playlist in the user's TIDAL account via OpenAPI v2 and adds matched tracks in batches of 20.
     */
    suspend fun createTidalPlaylist(
        title: String,
        description: String?,
        trackIds: List<String>,
        accessToken: String,
        isPublic: Boolean = false
    ): LibraryWriteResult {
        val cleanIds = trackIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(200)
        if (cleanIds.isEmpty() || accessToken.isBlank()) {
            return LibraryWriteResult.Failure(
                error = LibraryWriteError.INVALID_INPUT,
                message = "Missing TIDAL access token or matched track IDs."
            )
        }

        val jsonApiContentType = ContentType.parse("application/vnd.api+json")
        val createPayload = buildJsonObject {
            put("data", buildJsonObject {
                put("type", "playlists")
                put("attributes", buildJsonObject {
                    put("name", title.ifBlank { "SongFlip Playlist" })
                    if (!description.isNullOrBlank()) {
                        put("description", description)
                    }
                    put("accessType", if (isPublic) "PUBLIC" else "UNLISTED")
                })
            })
        }.toString()

        return try {
            val createResp = client.post("https://openapi.tidal.com/v2/playlists") {
                header(HttpHeaders.Authorization, "Bearer $accessToken")
                header(HttpHeaders.Accept, "application/vnd.api+json")
                contentType(jsonApiContentType)
                setBody(createPayload)
            }
            val createStatus = createResp.status.value
            val createBody = createResp.bodyAsText()
            if (!createResp.status.isSuccess()) {
                return mapHttpFailure(createStatus, "TIDAL")
            }

            val root = json.parseToJsonElement(createBody).jsonObject
            val playlistId = (root["data"] as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()
            if (playlistId.isBlank()) {
                return LibraryWriteResult.Failure(
                    error = LibraryWriteError.API_ERROR,
                    message = "TIDAL created the playlist without returning an ID.",
                    httpStatus = createStatus
                )
            }

            var addedCount = 0
            for (batch in cleanIds.chunked(TIDAL_ITEM_BATCH_SIZE)) {
                val itemsPayload = buildJsonObject {
                    put("data", buildJsonArray {
                        for (id in batch) {
                            add(buildJsonObject {
                                put("id", id)
                                put("type", "tracks")
                            })
                        }
                    })
                }.toString()

                val addResp = client.post("https://openapi.tidal.com/v2/playlists/$playlistId/relationships/items") {
                    header(HttpHeaders.Authorization, "Bearer $accessToken")
                    header(HttpHeaders.Accept, "application/vnd.api+json")
                    contentType(jsonApiContentType)
                    setBody(itemsPayload)
                }
                if (!addResp.status.isSuccess()) {
                    return mapHttpFailure(addResp.status.value, "TIDAL")
                }
                addedCount += batch.size
            }

            LibraryWriteResult.Success(
                playlistId = playlistId,
                openUrl = "https://tidal.com/playlist/$playlistId",
                addedTracks = addedCount
            )
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            LibraryWriteResult.Failure(
                error = LibraryWriteError.NETWORK_ERROR,
                message = e.message ?: "TIDAL request failed."
            )
        }
    }

    // Explicit Swift-friendly overload without default parameter (#KotlinNativeInterop)
    suspend fun createTidalPlaylist(
        title: String,
        description: String?,
        trackIds: List<String>,
        accessToken: String
    ): LibraryWriteResult = createTidalPlaylist(title, description, trackIds, accessToken, isPublic = false)

    private fun mapHttpFailure(statusCode: Int, providerName: String): LibraryWriteResult.Failure {
        val error = when (statusCode) {
            401 -> LibraryWriteError.AUTH_EXPIRED
            403 -> LibraryWriteError.SUBSCRIPTION_REQUIRED
            429 -> LibraryWriteError.RATE_LIMITED
            else -> LibraryWriteError.API_ERROR
        }
        return LibraryWriteResult.Failure(
            error = error,
            message = "$providerName returned HTTP $statusCode.",
            httpStatus = statusCode
        )
    }
}
