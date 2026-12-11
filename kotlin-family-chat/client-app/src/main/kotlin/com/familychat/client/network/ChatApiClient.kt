package com.familychat.client.network

import com.familychat.shared.AdminAuthorizePhoneRequest
import com.familychat.shared.AdminOverviewDto
import com.familychat.shared.AdminResetPinRequest
import com.familychat.shared.AdminToggleLockRequest
import com.familychat.shared.AuthResponse
import com.familychat.shared.ChangePinRequest
import com.familychat.shared.CreateRoomRequest
import com.familychat.shared.ErrorResponse
import com.familychat.shared.LoginRequest
import com.familychat.shared.MemberDto
import com.familychat.shared.MessageDto
import com.familychat.shared.RegisterRequest
import com.familychat.shared.RoomDto
import com.familychat.shared.ServerInfoDto
import com.familychat.shared.TunnelOpsHealthResponse
import com.familychat.shared.TunnelOpsLoginRequest
import com.familychat.shared.TunnelOpsLoginResponse
import com.familychat.shared.WsClientFrame
import com.familychat.shared.WsServerFrame
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import io.ktor.websocket.CloseReason
import io.ktor.websocket.DefaultWebSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.closeReason
import io.ktor.websocket.readText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

class UnauthorizedSessionException(message: String) : IllegalStateException(message)

class ChatApiClient {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "type"
    }

    private val client = HttpClient(OkHttp) {
        engine {
            config {
                connectTimeout(8, TimeUnit.SECONDS)
                readTimeout(0, TimeUnit.SECONDS)
                pingInterval(20, TimeUnit.SECONDS)
            }
        }
        install(ContentNegotiation) {
            json(json)
        }
        install(WebSockets) {
            pingIntervalMillis = 20_000L
        }
    }

    @Volatile
    private var wsSession: DefaultWebSocketSession? = null

    fun close() {
        runCatching { client.close() }
    }

    suspend fun checkManagerHealth(managerUrl: String): Result<TunnelOpsHealthResponse> = runCatching {
        val resp = client.get("${normalizeUrl(managerUrl)}/api/health")
        if (!resp.status.isSuccess()) {
            throw IllegalStateException("管理端健康检查失败 (${resp.status.value})")
        }
        resp.body<TunnelOpsHealthResponse>()
    }

    /**
     * Stateless one-shot login against TunnelOps Management Portal (/api/external/login).
     * Once authorized and target url + tunnel token are returned, the client disconnects
     * from the Management Portal and talks exclusively to the family tunnel URL.
     */
    suspend fun authenticateWithManager(
        managerUrl: String,
        phone: String
    ): Result<TunnelOpsLoginResponse> = runCatching {
        val resp = client.post("${normalizeUrl(managerUrl)}/api/external/login") {
            contentType(ContentType.Application.Json)
            setBody(TunnelOpsLoginRequest(phone = phone.trim()))
        }
        if (!resp.status.isSuccess()) {
            val errMsg = runCatching { resp.body<TunnelOpsLoginResponse>().error }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: runCatching { resp.body<ErrorResponse>().error }.getOrNull()
                ?: "管理端拒绝认证 (${resp.status.value})"
            throw IllegalStateException(errMsg)
        }
        resp.body<TunnelOpsLoginResponse>()
    }

    suspend fun fetchServerInfo(baseUrl: String): Result<ServerInfoDto> = runCatching {
        val resp = client.get("${normalizeUrl(baseUrl)}/api/v1/info")
        ensureSuccess(resp).body()
    }

    suspend fun register(baseUrl: String, request: RegisterRequest): Result<AuthResponse> = runCatching {
        val resp = client.post("${normalizeUrl(baseUrl)}/api/v1/auth/register") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        ensureSuccess(resp).body()
    }

    suspend fun login(baseUrl: String, request: LoginRequest): Result<AuthResponse> = runCatching {
        val resp = client.post("${normalizeUrl(baseUrl)}/api/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        ensureSuccess(resp).body()
    }

    suspend fun changePin(
        baseUrl: String,
        token: String,
        request: ChangePinRequest
    ): Result<AuthResponse> = runCatching {
        val resp = client.post("${normalizeUrl(baseUrl)}/api/v1/auth/change-pin") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        ensureSuccess(resp).body()
    }

    suspend fun fetchMembers(baseUrl: String, token: String): Result<List<MemberDto>> = runCatching {
        val resp = client.get("${normalizeUrl(baseUrl)}/api/v1/members") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }
        ensureSuccess(resp).body()
    }

    suspend fun fetchRooms(baseUrl: String, token: String): Result<List<RoomDto>> = runCatching {
        val resp = client.get("${normalizeUrl(baseUrl)}/api/v1/rooms") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }
        ensureSuccess(resp).body()
    }

    suspend fun createRoom(
        baseUrl: String,
        token: String,
        name: String,
        description: String
    ): Result<RoomDto> = runCatching {
        val resp = client.post("${normalizeUrl(baseUrl)}/api/v1/rooms") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(CreateRoomRequest(name = name, description = description))
        }
        ensureSuccess(resp).body()
    }

    suspend fun fetchMessages(
        baseUrl: String,
        token: String,
        roomId: String,
        before: Long? = null
    ): Result<List<MessageDto>> = runCatching {
        val query = if (before != null) "?before=$before" else ""
        val resp = client.get("${normalizeUrl(baseUrl)}/api/v1/rooms/$roomId/messages$query") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }
        ensureSuccess(resp).body()
    }

    suspend fun fetchAdminOverview(baseUrl: String, token: String): Result<AdminOverviewDto> = runCatching {
        val resp = client.get("${normalizeUrl(baseUrl)}/api/v1/admin/overview") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }
        ensureSuccess(resp).body()
    }

    suspend fun authorizePhone(
        baseUrl: String,
        token: String,
        phone: String,
        note: String = ""
    ): Result<AdminOverviewDto> = runCatching {
        val resp = client.post("${normalizeUrl(baseUrl)}/api/v1/admin/authorized-phones") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(AdminAuthorizePhoneRequest(phone = phone, note = note))
        }
        ensureSuccess(resp).body()
    }

    suspend fun revokeAuthorizedPhone(
        baseUrl: String,
        token: String,
        phone: String
    ): Result<AdminOverviewDto> = runCatching {
        val encodedPhone = URLEncoder.encode(phone, StandardCharsets.UTF_8.name())
        val resp = client.delete("${normalizeUrl(baseUrl)}/api/v1/admin/authorized-phones/$encodedPhone") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }
        ensureSuccess(resp).body()
    }

    suspend fun setRegistrationLock(
        baseUrl: String,
        token: String,
        locked: Boolean
    ): Result<AdminOverviewDto> = runCatching {
        val resp = client.post("${normalizeUrl(baseUrl)}/api/v1/admin/registration-lock") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(AdminToggleLockRequest(locked = locked))
        }
        ensureSuccess(resp).body()
    }

    suspend fun adminResetMemberPin(
        baseUrl: String,
        token: String,
        memberId: String,
        newPin: String
    ): Result<Unit> = runCatching {
        val resp = client.post("${normalizeUrl(baseUrl)}/api/v1/admin/members/$memberId/reset-pin") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(AdminResetPinRequest(newPin = newPin))
        }
        ensureSuccess(resp)
    }

    suspend fun adminRemoveMember(
        baseUrl: String,
        token: String,
        memberId: String
    ): Result<Unit> = runCatching {
        val resp = client.delete("${normalizeUrl(baseUrl)}/api/v1/admin/members/$memberId") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }
        ensureSuccess(resp)
    }

    fun observeWebSocket(
        baseUrl: String,
        token: String,
        onConnected: () -> Unit = {}
    ): Flow<WsServerFrame> = flow {
        val wsBase = normalizeUrl(baseUrl).replaceFirst("https://", "wss://")
        val session = try {
            client.webSocketSession("$wsBase/ws/chat") {
                header(HttpHeaders.Authorization, "Bearer $token")
            }
        } catch (err: ClientRequestException) {
            if (err.response.status == HttpStatusCode.Unauthorized) {
                throw UnauthorizedSessionException("登录凭证已失效，请重新登录")
            }
            throw err
        }
        wsSession = session
        onConnected()
        try {
            for (frame in session.incoming) {
                if (frame is Frame.Text) {
                    val decoded = runCatching {
                        json.decodeFromString<WsServerFrame>(frame.readText())
                    }.getOrNull()
                    if (decoded != null) emit(decoded)
                }
            }
            val reason = runCatching { session.closeReason.await() }.getOrNull()
            if (reason?.code == CloseReason.Codes.VIOLATED_POLICY.code) {
                throw UnauthorizedSessionException(reason.message.ifBlank { "登录凭证已失效，请重新登录" })
            }
        } finally {
            if (wsSession === session) {
                wsSession = null
            }
            runCatching { session.close() }
        }
    }

    suspend fun sendEncryptedMessage(frame: WsClientFrame.SendMessage): Result<Unit> = runCatching {
        val session = wsSession ?: error("WebSocket 尚未连接")
        val encoded = json.encodeToString<WsClientFrame>(frame)
        session.send(Frame.Text(encoded))
    }

    suspend fun disconnectWebSocket() {
        val session = wsSession
        wsSession = null
        runCatching { session?.close() }
    }

    private suspend fun ensureSuccess(response: HttpResponse): HttpResponse {
        if (response.status.isSuccess()) return response
        val errMsg = runCatching { response.body<ErrorResponse>().error }.getOrNull()
            ?: "请求失败 (${response.status.value})"
        if (response.status == HttpStatusCode.Unauthorized) {
            throw UnauthorizedSessionException(errMsg)
        }
        throw IllegalStateException(errMsg)
    }

    private fun normalizeUrl(url: String): String {
        val trimmed = url.trim().removeSuffix("/")
        if (trimmed.startsWith("http://", ignoreCase = true)) {
            throw IllegalStateException("已取消局域网明文 HTTP 连接，请使用 HTTPS 专属家庭域名")
        }
        return if (trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }
}
