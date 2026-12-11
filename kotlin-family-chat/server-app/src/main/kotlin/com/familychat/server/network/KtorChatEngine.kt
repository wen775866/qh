package com.familychat.server.network

import com.familychat.server.data.AuthorizedPhoneEntity
import com.familychat.server.data.MemberEntity
import com.familychat.server.data.MessageEntity
import com.familychat.server.data.RoomEntity
import com.familychat.server.data.ServerConfigEntity
import com.familychat.server.data.ServerDatabase
import com.familychat.server.security.AuthSecurity
import com.familychat.shared.AdminAuthorizePhoneRequest
import com.familychat.shared.AdminOverviewDto
import com.familychat.shared.AdminResetPinRequest
import com.familychat.shared.AdminToggleLockRequest
import com.familychat.shared.AuthResponse
import com.familychat.shared.AuthorizedPhoneDto
import com.familychat.shared.ChangePinRequest
import com.familychat.shared.CreateRoomRequest
import com.familychat.shared.ErrorResponse
import com.familychat.shared.HearthProtocol
import com.familychat.shared.LoginRequest
import com.familychat.shared.MemberDto
import com.familychat.shared.MessageDto
import com.familychat.shared.RegisterRequest
import com.familychat.shared.RoomDto
import com.familychat.shared.ServerInfoDto
import com.familychat.shared.WsClientFrame
import com.familychat.shared.WsServerFrame
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.netty.NettyApplicationEngine
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.header
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.pingPeriod
import io.ktor.server.websocket.timeout
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.DefaultWebSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.seconds

private class AuthRateLimiter(
    private val maxFailures: Int = 5,
    private val windowMillis: Long = 5 * 60_000L
) {
    private val attempts = ConcurrentHashMap<String, MutableList<Long>>()

    fun isBlocked(key: String): Boolean {
        val now = System.currentTimeMillis()
        val list = attempts[key] ?: return false
        synchronized(list) {
            list.removeAll { now - it > windowMillis }
            return list.size >= maxFailures
        }
    }

    fun recordFailure(key: String) {
        val now = System.currentTimeMillis()
        val list = attempts.computeIfAbsent(key) { mutableListOf() }
        synchronized(list) {
            list.removeAll { now - it > windowMillis }
            list.add(now)
        }
    }

    fun clear(key: String) {
        attempts.remove(key)
    }
}

class KtorChatEngine(
    private val db: ServerDatabase,
    private val onRegistrationLockChanged: (Boolean) -> Unit = {}
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "type"
    }

    private var engine: EmbeddedServer<NettyApplicationEngine, NettyApplicationEngine.Configuration>? = null
    private val connections = ConcurrentHashMap<String, MutableSet<DefaultWebSocketSession>>()
    private val broadcastMutex = Mutex()
    private val authRateLimiter = AuthRateLimiter()

    private val _onlineMemberIds = MutableStateFlow<Set<String>>(emptySet())
    val onlineMemberIds: StateFlow<Set<String>> = _onlineMemberIds.asStateFlow()

    suspend fun ensureDefaults(defaultFamilyName: String = "温暖一家") {
        val configDao = db.configDao()
        if (configDao.getValue(KEY_FAMILY_NAME) == null) {
            configDao.setValue(ServerConfigEntity(KEY_FAMILY_NAME, defaultFamilyName))
        }
        if (configDao.getValue(KEY_SERVER_SECRET) == null) {
            configDao.setValue(ServerConfigEntity(KEY_SERVER_SECRET, AuthSecurity.generateServerSecret()))
        }

        val roomDao = db.roomDao()
        if (roomDao.count() == 0) {
            val now = System.currentTimeMillis()
            roomDao.insert(
                RoomEntity(
                    id = "living-room",
                    name = "客厅大厅",
                    description = "全家人日常聊天与报平安",
                    createdAt = now
                )
            )
            roomDao.insert(
                RoomEntity(
                    id = "dinner-menu",
                    name = "今晚吃什么",
                    description = "买菜清单与晚餐点菜",
                    createdAt = now + 1
                )
            )
        }
    }

    suspend fun start(port: Int) {
        if (engine != null) return
        ensureDefaults()
        val server = embeddedServer(Netty, port = port, host = "127.0.0.1") {
            install(ContentNegotiation) {
                json(json)
            }
            install(WebSockets) {
                pingPeriod = 20.seconds
                timeout = 40.seconds
                maxFrameSize = Long.MAX_VALUE
                masking = false
            }
            install(StatusPages) {
                exception<BadRequestException> { call, _ ->
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("请求参数格式无效")
                    )
                }
                exception<SerializationException> { call, _ ->
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("请求参数格式无效")
                    )
                }
                exception<Throwable> { call, _ ->
                    call.respond(
                        HttpStatusCode.InternalServerError,
                        ErrorResponse("服务器内部错误")
                    )
                }
            }

            routing {
                get("/api/health") {
                    val configDao = db.configDao()
                    val familyId = configDao.getValue(KEY_FAMILY_ID) ?: ""
                    val paired = configDao.getValue(KEY_PAIRED) == "true"
                    call.respond(
                        mapOf(
                            "ok" to "true",
                            "paired" to paired.toString(),
                            "familyId" to familyId
                        )
                    )
                }

                get("/api/v1/info") {
                    val configDao = db.configDao()
                    val familyName = configDao.getValue(KEY_FAMILY_NAME) ?: "家庭聊天室"
                    val familyId = configDao.getValue(KEY_FAMILY_ID) ?: ""
                    val authorizedAdmin = configDao.getValue(KEY_AUTHORIZED_ADMIN) ?: ""
                    val normalizedAdmin = HearthProtocol.normalizePhone(authorizedAdmin)
                    val paired = configDao.getValue(KEY_PAIRED) == "true"
                    val registrationLocked = configDao.getValue(KEY_REGISTRATION_LOCKED) == "true"
                    val adminRegistered = db.memberDao().findAdmin() != null || (
                        normalizedAdmin.isNotBlank() && db.memberDao().findByPhone(normalizedAdmin) != null
                        )
                    call.respond(
                        ServerInfoDto(
                            familyName = familyName,
                            memberCount = db.memberDao().count(),
                            roomCount = db.roomDao().count(),
                            familyId = familyId,
                            authorizedAdminAccount = authorizedAdmin,
                            paired = paired,
                            adminRegistered = adminRegistered,
                            registrationLocked = registrationLocked
                        )
                    )
                }

                post("/api/v1/auth/register") {
                    val req = call.receive<RegisterRequest>()
                    val cleanPhone = HearthProtocol.normalizePhone(req.phone)
                    val trimmedName = req.displayName.trim()
                    val clientKey = resolveClientKey(call, cleanPhone.ifBlank { trimmedName })
                    if (authRateLimiter.isBlocked(clientKey)) {
                        call.respond(
                            HttpStatusCode.TooManyRequests,
                            ErrorResponse("尝试过于频繁，请 5 分钟后再试")
                        )
                        return@post
                    }

                    val isPaired = db.configDao().getValue(KEY_PAIRED) == "true"
                    val boundFamilyId = db.configDao().getValue(KEY_FAMILY_ID) ?: ""
                    if (!isPaired || boundFamilyId.isBlank()) {
                        call.respond(
                            HttpStatusCode.Forbidden,
                            ErrorResponse("后端尚未扫描配对二维码完成家庭绑定，暂不允许注册")
                        )
                        return@post
                    }
                    if (req.expectedFamilyId.isNotBlank() &&
                        !req.expectedFamilyId.equals(boundFamilyId, ignoreCase = true)
                    ) {
                        call.respond(
                            HttpStatusCode.Forbidden,
                            ErrorResponse("家庭编号不匹配（当前服务端归属 $boundFamilyId），已阻止串连")
                        )
                        return@post
                    }

                    if (cleanPhone.length < 5) {
                        call.respond(HttpStatusCode.BadRequest, ErrorResponse("请输入管理员授权的手机号"))
                        return@post
                    }
                    if (trimmedName.length < 2 || req.pin.length < 4) {
                        call.respond(HttpStatusCode.BadRequest, ErrorResponse("聊天昵称至少2字，登录密码至少4位"))
                        return@post
                    }

                    if (db.memberDao().findByPhone(cleanPhone) != null) {
                        call.respond(HttpStatusCode.Conflict, ErrorResponse("该手机号已注册家庭成员账号，请直接登录"))
                        return@post
                    }
                    if (db.memberDao().findByName(trimmedName) != null) {
                        call.respond(HttpStatusCode.Conflict, ErrorResponse("该聊天昵称已被家人使用，请更换昵称"))
                        return@post
                    }

                    val authorizedAdmin = db.configDao().getValue(KEY_AUTHORIZED_ADMIN) ?: ""
                    val normalizedAdmin = HearthProtocol.normalizePhone(authorizedAdmin)
                    val existingAdmin = db.memberDao().findAdmin()
                    // Only grant initial admin role once when no admin exists yet AND the registering phone strictly matches.
                    val isAdmin = existingAdmin == null &&
                        normalizedAdmin.isNotBlank() &&
                        cleanPhone.equals(normalizedAdmin, ignoreCase = true)

                    if (!isAdmin && authorizedAdmin.isNotBlank() &&
                        (trimmedName.equals(authorizedAdmin, ignoreCase = true) ||
                            (normalizedAdmin.isNotBlank() && trimmedName.equals(normalizedAdmin, ignoreCase = true)))
                    ) {
                        call.respond(
                            HttpStatusCode.BadRequest,
                            ErrorResponse("不能使用管理员预留账号或手机号作为聊天昵称，请设置个人昵称")
                        )
                        return@post
                    }

                    val registrationLocked = db.configDao().getValue(KEY_REGISTRATION_LOCKED) == "true"
                    if (!isAdmin && registrationLocked) {
                        call.respond(
                            HttpStatusCode.Forbidden,
                            ErrorResponse("管理员已锁定家庭成员名额，当前禁止新成员加入")
                        )
                        return@post
                    }

                    // Admin claims their account using the TunnelOps-authorized phone on first activation.
                    // All other family members must present a phone number explicitly pre-authorized by the admin
                    // so leaked invite QR codes alone cannot be used by outsiders to join.
                    if (!isAdmin) {
                        val allowedPhone = db.authorizedPhoneDao().findByPhone(cleanPhone)
                        if (allowedPhone == null) {
                            authRateLimiter.recordFailure(clientKey)
                            call.respond(
                                HttpStatusCode.Forbidden,
                                ErrorResponse("该手机号未获家庭管理员授权，无法通过二维码加入")
                            )
                            return@post
                        }
                        if (!allowedPhone.usedByMemberId.isNullOrBlank()) {
                            call.respond(
                                HttpStatusCode.Conflict,
                                ErrorResponse("该授权手机号已绑定成员「${allowedPhone.usedByDisplayName ?: "家人"}」，请直接登录")
                            )
                            return@post
                        }
                    }

                    authRateLimiter.clear(clientKey)
                    val salt = AuthSecurity.generateSalt()
                    val pinHash = AuthSecurity.hashPin(req.pin, salt)
                    val member = MemberEntity(
                        id = UUID.randomUUID().toString(),
                        displayName = trimmedName,
                        roleLabel = req.roleLabel.trim().ifEmpty { if (isAdmin) "管理员" else "家人" },
                        pinHash = pinHash,
                        salt = salt,
                        createdAt = System.currentTimeMillis(),
                        isAdmin = isAdmin,
                        tokenVersion = 1,
                        phone = cleanPhone
                    )
                    db.memberDao().insert(member)
                    val existingAllowlist = db.authorizedPhoneDao().findByPhone(cleanPhone)
                    if (existingAllowlist != null) {
                        db.authorizedPhoneDao().markUsed(cleanPhone, member.id, member.displayName)
                    } else if (isAdmin) {
                        db.authorizedPhoneDao().insert(
                            AuthorizedPhoneEntity(
                                phone = cleanPhone,
                                note = "管理员（${member.displayName}）",
                                createdAt = System.currentTimeMillis(),
                                usedByMemberId = member.id,
                                usedByDisplayName = member.displayName
                            )
                        )
                    }
                    broadcastPresence()

                    val secret = db.configDao().getValue(KEY_SERVER_SECRET)!!
                    val token = AuthSecurity.issueToken(
                        memberId = member.id,
                        displayName = member.displayName,
                        serverSecret = secret,
                        tokenVersion = member.tokenVersion
                    )
                    call.respond(
                        AuthResponse(
                            token = token,
                            user = member.toDto(online = false),
                            familyId = boundFamilyId
                        )
                    )
                }

                post("/api/v1/auth/login") {
                    val req = call.receive<LoginRequest>()
                    val accountInput = req.account.ifBlank { req.displayName }.trim()
                    val normalizedAccount = HearthProtocol.normalizePhone(accountInput)
                    val clientKey = resolveClientKey(call, normalizedAccount.ifBlank { accountInput })
                    if (authRateLimiter.isBlocked(clientKey)) {
                        call.respond(
                            HttpStatusCode.TooManyRequests,
                            ErrorResponse("密码尝试次数过多，请 5 分钟后再试")
                        )
                        return@post
                    }

                    val boundFamilyId = db.configDao().getValue(KEY_FAMILY_ID) ?: ""
                    if (req.expectedFamilyId.isNotBlank()) {
                        if (boundFamilyId.isBlank()) {
                            call.respond(
                                HttpStatusCode.Forbidden,
                                ErrorResponse("后端尚未扫描隧道配置完成家庭绑定，请先绑定后再登录")
                            )
                            return@post
                        }
                        if (!req.expectedFamilyId.equals(boundFamilyId, ignoreCase = true)) {
                            call.respond(
                                HttpStatusCode.Forbidden,
                                ErrorResponse("家庭编号不匹配（当前服务端归属 $boundFamilyId），已阻止串连")
                            )
                            return@post
                        }
                    }

                    val member = (if (normalizedAccount.isNotBlank()) {
                        db.memberDao().findByPhone(normalizedAccount)
                    } else null) ?: db.memberDao().findByPhoneOrName(accountInput)

                    if (member == null || !AuthSecurity.verifyPin(req.pin, member.salt, member.pinHash)) {
                        authRateLimiter.recordFailure(clientKey)
                        call.respond(HttpStatusCode.Unauthorized, ErrorResponse("手机号/昵称或密码错误"))
                        return@post
                    }

                    val authorizedAdmin = db.configDao().getValue(KEY_AUTHORIZED_ADMIN) ?: ""
                    val normalizedAdmin = HearthProtocol.normalizePhone(authorizedAdmin)
                    val isAdmin = member.isAdmin || (normalizedAdmin.isNotBlank() &&
                        HearthProtocol.normalizePhone(member.phone).equals(normalizedAdmin, ignoreCase = true))

                    authRateLimiter.clear(clientKey)
                    val secret = db.configDao().getValue(KEY_SERVER_SECRET)!!
                    val token = AuthSecurity.issueToken(
                        memberId = member.id,
                        displayName = member.displayName,
                        serverSecret = secret,
                        tokenVersion = member.tokenVersion
                    )
                    call.respond(
                        AuthResponse(
                            token = token,
                            user = member.copy(isAdmin = isAdmin).toDto(online = connections.containsKey(member.id)),
                            familyId = boundFamilyId
                        )
                    )
                }

                post("/api/v1/auth/change-pin") {
                    val member = authenticate(call) ?: return@post
                    val req = call.receive<ChangePinRequest>()
                    if (!AuthSecurity.verifyPin(req.currentPin, member.salt, member.pinHash)) {
                        call.respond(HttpStatusCode.Unauthorized, ErrorResponse("当前 PIN 码不正确"))
                        return@post
                    }
                    if (req.newPin.length < 4) {
                        call.respond(HttpStatusCode.BadRequest, ErrorResponse("新 PIN 码至少 4 位"))
                        return@post
                    }

                    val nextSalt = AuthSecurity.generateSalt()
                    val nextHash = AuthSecurity.hashPin(req.newPin, nextSalt)
                    db.memberDao().updatePinAndBumpVersion(member.id, nextHash, nextSalt)
                    val updated = db.memberDao().findById(member.id) ?: member.copy(
                        tokenVersion = member.tokenVersion + 1
                    )
                    val secret = db.configDao().getValue(KEY_SERVER_SECRET)!!
                    val nextToken = AuthSecurity.issueToken(
                        memberId = updated.id,
                        displayName = updated.displayName,
                        serverSecret = secret,
                        tokenVersion = updated.tokenVersion
                    )
                    val boundFamilyId = db.configDao().getValue(KEY_FAMILY_ID) ?: ""
                    call.respond(
                        AuthResponse(
                            token = nextToken,
                            user = updated.toDto(online = connections.containsKey(updated.id)),
                            familyId = boundFamilyId
                        )
                    )
                }

                get("/api/v1/members") {
                    authenticate(call) ?: return@get
                    val online = _onlineMemberIds.value
                    val list = db.memberDao().getAll().map { it.toDto(online = it.id in online) }
                    call.respond(list)
                }

                get("/api/v1/rooms") {
                    authenticate(call) ?: return@get
                    val rooms = db.roomDao().getAll().map { room ->
                        val last = db.messageDao().getLastByRoom(room.id)
                        RoomDto(
                            id = room.id,
                            name = room.name,
                            description = room.description,
                            createdAt = room.createdAt,
                            lastMessagePreview = if (last != null) "[加密消息]" else null,
                            lastMessageAt = last?.createdAt
                        )
                    }
                    call.respond(rooms)
                }

                post("/api/v1/rooms") {
                    authenticate(call) ?: return@post
                    val req = call.receive<CreateRoomRequest>()
                    val cleanName = req.name.trim()
                    if (cleanName.isEmpty()) {
                        call.respond(HttpStatusCode.BadRequest, ErrorResponse("房间名称不能为空"))
                        return@post
                    }
                    val room = RoomEntity(
                        id = UUID.randomUUID().toString(),
                        name = cleanName,
                        description = req.description.trim(),
                        createdAt = System.currentTimeMillis()
                    )
                    db.roomDao().insert(room)
                    val dto = RoomDto(
                        id = room.id,
                        name = room.name,
                        description = room.description,
                        createdAt = room.createdAt
                    )
                    broadcastFrame(WsServerFrame.RoomCreated(dto))
                    call.respond(HttpStatusCode.Created, dto)
                }

                get("/api/v1/rooms/{roomId}/messages") {
                    authenticate(call) ?: return@get
                    val roomId = call.parameters["roomId"] ?: ""
                    if (db.roomDao().findById(roomId) == null) {
                        call.respond(HttpStatusCode.NotFound, ErrorResponse("房间不存在"))
                        return@get
                    }
                    val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 300) ?: 150
                    val before = call.request.queryParameters["before"]?.toLongOrNull()
                    val raw = if (before != null) {
                        db.messageDao().getMessagesBeforeByRoom(roomId, before, limit)
                    } else {
                        db.messageDao().getRecentByRoom(roomId, limit)
                    }
                    val messages = raw.asReversed().map { it.toDto() }
                    call.respond(messages)
                }

                get("/api/v1/admin/overview") {
                    authenticateAdmin(call) ?: return@get
                    call.respond(buildAdminOverview())
                }

                post("/api/v1/admin/registration-lock") {
                    authenticateAdmin(call) ?: return@post
                    val req = call.receive<AdminToggleLockRequest>()
                    db.configDao().setValue(
                        ServerConfigEntity(KEY_REGISTRATION_LOCKED, req.locked.toString())
                    )
                    onRegistrationLockChanged(req.locked)
                    call.respond(buildAdminOverview())
                }

                post("/api/v1/admin/authorized-phones") {
                    authenticateAdmin(call) ?: return@post
                    val req = call.receive<AdminAuthorizePhoneRequest>()
                    val cleanPhone = HearthProtocol.normalizePhone(req.phone)
                    if (cleanPhone.length < 5) {
                        call.respond(HttpStatusCode.BadRequest, ErrorResponse("请输入有效的家人手机号（至少 5 位）"))
                        return@post
                    }
                    val existingMember = db.memberDao().findByPhone(cleanPhone)
                    db.authorizedPhoneDao().insert(
                        AuthorizedPhoneEntity(
                            phone = cleanPhone,
                            note = req.note.trim(),
                            createdAt = System.currentTimeMillis(),
                            usedByMemberId = existingMember?.id,
                            usedByDisplayName = existingMember?.displayName
                        )
                    )
                    call.respond(buildAdminOverview())
                }

                delete("/api/v1/admin/authorized-phones/{phone}") {
                    val admin = authenticateAdmin(call) ?: return@delete
                    val cleanPhone = HearthProtocol.normalizePhone(call.parameters["phone"] ?: "")
                    val authorizedAdmin = HearthProtocol.normalizePhone(
                        db.configDao().getValue(KEY_AUTHORIZED_ADMIN) ?: ""
                    )
                    if (cleanPhone.isNotBlank() && (
                            cleanPhone.equals(authorizedAdmin, ignoreCase = true) ||
                                cleanPhone.equals(HearthProtocol.normalizePhone(admin.phone), ignoreCase = true)
                            )
                    ) {
                        call.respond(HttpStatusCode.BadRequest, ErrorResponse("不能撤销管理员本人手机号的授权"))
                        return@delete
                    }
                    if (cleanPhone.isNotBlank()) {
                        db.authorizedPhoneDao().deleteByPhone(cleanPhone)
                        val boundMember = db.memberDao().findByPhone(cleanPhone)
                        if (boundMember != null && !boundMember.isAdmin && boundMember.id != admin.id) {
                            db.memberDao().bumpTokenVersion(boundMember.id)
                            db.memberDao().deleteById(boundMember.id)
                            kickMember(boundMember.id)
                        }
                    }
                    call.respond(buildAdminOverview())
                }

                post("/api/v1/admin/members/{memberId}/reset-pin") {
                    authenticateAdmin(call) ?: return@post
                    val memberId = call.parameters["memberId"] ?: ""
                    val target = db.memberDao().findById(memberId)
                    if (target == null) {
                        call.respond(HttpStatusCode.NotFound, ErrorResponse("成员不存在"))
                        return@post
                    }
                    val req = call.receive<AdminResetPinRequest>()
                    if (req.newPin.length < 4) {
                        call.respond(HttpStatusCode.BadRequest, ErrorResponse("新 PIN 码至少 4 位"))
                        return@post
                    }
                    val salt = AuthSecurity.generateSalt()
                    val pinHash = AuthSecurity.hashPin(req.newPin, salt)
                    db.memberDao().updatePinAndBumpVersion(target.id, pinHash, salt)
                    kickMember(target.id)
                    call.respond(mapOf("ok" to "true"))
                }

                delete("/api/v1/admin/members/{memberId}") {
                    val admin = authenticateAdmin(call) ?: return@delete
                    val memberId = call.parameters["memberId"] ?: ""
                    if (memberId == admin.id) {
                        call.respond(HttpStatusCode.BadRequest, ErrorResponse("不能移除管理员本人账号"))
                        return@delete
                    }
                    val target = db.memberDao().findById(memberId)
                    if (target == null) {
                        call.respond(HttpStatusCode.NotFound, ErrorResponse("成员不存在"))
                        return@delete
                    }
                    if (target.isAdmin) {
                        call.respond(HttpStatusCode.BadRequest, ErrorResponse("不能移除管理员账号"))
                        return@delete
                    }
                    db.memberDao().bumpTokenVersion(target.id)
                    db.memberDao().deleteById(target.id)
                    if (target.phone.isNotBlank()) {
                        db.authorizedPhoneDao().deleteByPhone(target.phone)
                    }
                    kickMember(target.id)
                    call.respond(mapOf("ok" to "true"))
                }

                webSocket("/ws/chat") {
                    val token = call.request.header(HttpHeaders.Authorization)
                        ?.removePrefix("Bearer ")
                        ?.trim()
                    val secret = db.configDao().getValue(KEY_SERVER_SECRET) ?: ""
                    val verified = token?.let { AuthSecurity.verifyToken(it, secret) }
                    val member = verified?.let { db.memberDao().findById(it.memberId) }
                        ?.takeIf { it.tokenVersion == verified.tokenVersion }

                    if (member == null) {
                        close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Unauthorized"))
                        return@webSocket
                    }

                    connections.computeIfAbsent(member.id) { ConcurrentHashMap.newKeySet() }.add(this)
                    _onlineMemberIds.value = connections.keys.toSet()
                    broadcastPresence()

                    try {
                        for (frame in incoming) {
                            if (frame is Frame.Text) {
                                val text = frame.readText()
                                handleClientFrame(member, text, this)
                            }
                        }
                    } finally {
                        connections[member.id]?.remove(this)
                        if (connections[member.id]?.isEmpty() == true) {
                            connections.remove(member.id)
                        }
                        _onlineMemberIds.value = connections.keys.toSet()
                        broadcastPresence()
                    }
                }
            }
        }
        server.start(wait = false)
        engine = server
    }

    fun stop() {
        engine?.stop(gracePeriodMillis = 500, timeoutMillis = 1500)
        engine = null
        connections.clear()
        _onlineMemberIds.value = emptySet()
    }

    suspend fun kickMember(memberId: String) {
        val sessions = connections.remove(memberId)
        sessions?.forEach { session ->
            runCatching {
                session.close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Session invalidated"))
            }
        }
        _onlineMemberIds.value = connections.keys.toSet()
        broadcastPresence()
    }

    suspend fun kickAll() {
        val allIds = connections.keys.toList()
        allIds.forEach { memberId ->
            connections.remove(memberId)?.forEach { session ->
                runCatching {
                    session.close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Server pairing reset"))
                }
            }
        }
        _onlineMemberIds.value = emptySet()
    }

    private fun resolveClientKey(call: ApplicationCall, displayName: String): String {
        val cfIp = call.request.header("CF-Connecting-IP")
            ?: call.request.header("X-Forwarded-For")?.substringBefore(',')?.trim()
            ?: "local"
        return "$cfIp:${displayName.trim().lowercase()}"
    }

    private suspend fun authenticate(call: ApplicationCall): MemberEntity? {
        val auth = call.request.header(HttpHeaders.Authorization)?.removePrefix("Bearer ")?.trim()
        val secret = db.configDao().getValue(KEY_SERVER_SECRET) ?: ""
        val verified = auth?.let { AuthSecurity.verifyToken(it, secret) }
        val member = verified?.let { db.memberDao().findById(it.memberId) }
            ?.takeIf { it.tokenVersion == verified.tokenVersion }
        if (member == null) {
            call.respond(HttpStatusCode.Unauthorized, ErrorResponse("未登录或凭证已失效"))
            return null
        }
        return member
    }

    private suspend fun authenticateAdmin(call: ApplicationCall): MemberEntity? {
        val member = authenticate(call) ?: return null
        val authorizedAdmin = db.configDao().getValue(KEY_AUTHORIZED_ADMIN) ?: ""
        val normalizedAdmin = HearthProtocol.normalizePhone(authorizedAdmin)
        val isAuthorizedAdmin = normalizedAdmin.isNotBlank() &&
            HearthProtocol.normalizePhone(member.phone).equals(normalizedAdmin, ignoreCase = true)
        if (!member.isAdmin && !isAuthorizedAdmin) {
            call.respond(HttpStatusCode.Forbidden, ErrorResponse("仅家庭管理员可执行此操作"))
            return null
        }
        return member
    }

    private suspend fun buildAdminOverview(): AdminOverviewDto {
        val configDao = db.configDao()
        val authorizedPhones = db.authorizedPhoneDao().getAll().map { it.toDto() }
        return AdminOverviewDto(
            familyName = configDao.getValue(KEY_FAMILY_NAME) ?: "温暖一家",
            familyId = configDao.getValue(KEY_FAMILY_ID) ?: "",
            registrationLocked = configDao.getValue(KEY_REGISTRATION_LOCKED) == "true",
            authorizedAdminAccount = configDao.getValue(KEY_AUTHORIZED_ADMIN) ?: "",
            memberCount = db.memberDao().count(),
            roomCount = db.roomDao().count(),
            messageCount = db.messageDao().count(),
            authorizedPhones = authorizedPhones
        )
    }

    private suspend fun handleClientFrame(
        sender: MemberEntity,
        rawText: String,
        session: DefaultWebSocketSession
    ) {
        val frame = runCatching { json.decodeFromString<WsClientFrame>(rawText) }.getOrNull()
        if (frame == null) {
            sendToSession(session, WsServerFrame.ErrorFrame("消息格式无效"))
            return
        }
        when (frame) {
            is WsClientFrame.Ping -> {
                sendToSession(session, WsServerFrame.Pong(frame.timestamp))
            }

            is WsClientFrame.SendMessage -> {
                if (frame.ciphertext.isBlank() || frame.iv.isBlank()) {
                    sendToSession(session, WsServerFrame.ErrorFrame("消息密文或随机向量不能为空"))
                    return
                }
                if (db.roomDao().findById(frame.roomId) == null) {
                    sendToSession(session, WsServerFrame.ErrorFrame("目标房间不存在"))
                    return
                }
                val messageId = frame.clientMessageId.ifBlank { UUID.randomUUID().toString() }
                val existing = db.messageDao().findById(messageId)
                if (existing != null) {
                    sendToSession(session, WsServerFrame.NewMessage(existing.toDto()))
                    return
                }
                val entity = MessageEntity(
                    id = messageId,
                    roomId = frame.roomId,
                    senderId = sender.id,
                    senderName = sender.displayName,
                    senderRole = sender.roleLabel,
                    ciphertext = frame.ciphertext,
                    iv = frame.iv,
                    createdAt = System.currentTimeMillis()
                )
                db.messageDao().insert(entity)
                broadcastFrame(WsServerFrame.NewMessage(entity.toDto()))
            }
        }
    }

    private suspend fun broadcastPresence() {
        val onlineIds = connections.keys.toSet()
        val members = db.memberDao().getAll().map { it.toDto(online = it.id in onlineIds) }
        broadcastFrame(WsServerFrame.Presence(members))
    }

    private suspend fun broadcastFrame(frame: WsServerFrame) {
        val encoded = json.encodeToString<WsServerFrame>(frame)
        broadcastMutex.withLock {
            connections.values.flatten().forEach { session ->
                runCatching { session.send(Frame.Text(encoded)) }
            }
        }
    }

    private suspend fun sendToSession(session: DefaultWebSocketSession, frame: WsServerFrame) {
        val encoded = json.encodeToString<WsServerFrame>(frame)
        runCatching { session.send(Frame.Text(encoded)) }
    }

    private fun MemberEntity.toDto(online: Boolean) = MemberDto(
        id = id,
        displayName = displayName,
        roleLabel = roleLabel,
        phone = phone,
        online = online,
        isAdmin = isAdmin
    )

    private fun AuthorizedPhoneEntity.toDto() = AuthorizedPhoneDto(
        phone = phone,
        note = note,
        createdAt = createdAt,
        usedByMemberId = usedByMemberId,
        usedByDisplayName = usedByDisplayName
    )

    private fun MessageEntity.toDto() = MessageDto(
        id = id,
        roomId = roomId,
        senderId = senderId,
        senderName = senderName,
        senderRole = senderRole,
        ciphertext = ciphertext,
        iv = iv,
        createdAt = createdAt
    )

    companion object {
        const val KEY_FAMILY_NAME = "family_name"
        const val KEY_SERVER_SECRET = "server_secret"
        const val KEY_FAMILY_ID = "bound_family_id"
        const val KEY_AUTHORIZED_ADMIN = "authorized_admin_account"
        const val KEY_PAIRED = "family_paired"
        const val KEY_REGISTRATION_LOCKED = "registration_locked"
    }
}
