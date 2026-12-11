package com.familychat.client.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.familychat.client.BuildConfig
import com.familychat.client.data.SavedFamilyAccount
import com.familychat.client.data.SavedSession
import com.familychat.client.data.SessionStore
import com.familychat.client.network.ChatApiClient
import com.familychat.client.network.UnauthorizedSessionException
import com.familychat.shared.AdminOverviewDto
import com.familychat.shared.BackendProvisionPayload
import com.familychat.shared.ChangePinRequest
import com.familychat.shared.CryptoBox
import com.familychat.shared.FamilyInviteCodec
import com.familychat.shared.HearthProtocol
import com.familychat.shared.LoginRequest
import com.familychat.shared.MemberDto
import com.familychat.shared.MessageDto
import com.familychat.shared.PairingBundleCodec
import com.familychat.shared.RegisterRequest
import com.familychat.shared.RoomDto
import com.familychat.shared.ServerInfoDto
import com.familychat.shared.WsClientFrame
import com.familychat.shared.WsServerFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.crypto.SecretKey

enum class ClientRoute {
    CONNECT,
    PAIR_HANDOFF,
    AUTH,
    ROOMS,
    ADMIN_CONSOLE,
    CHAT
}

data class DecryptedMessage(
    val id: String,
    val roomId: String,
    val senderId: String,
    val senderName: String,
    val senderRole: String,
    val text: String,
    val decryptFailed: Boolean,
    val createdAt: Long
)

data class ChatUiState(
    val route: ClientRoute = ClientRoute.CONNECT,
    val managerUrl: String = BuildConfig.MANAGEMENT_PORTAL_URL.ifBlank { HearthProtocol.DEFAULT_MANAGER_URL },
    val serverUrl: String = "",
    val expectedFamilyId: String = "",
    val authorizedAccount: String = "",
    val receivedTunnelToken: String = "",
    val pairingBundle: String = "",
    val cliCommand: String = "",
    val expiresAt: Long? = null,
    val pairedViaManager: Boolean = false,
    val familyPassphrase: String = "",
    val serverInfo: ServerInfoDto? = null,
    val adminOverview: AdminOverviewDto? = null,
    val currentUser: MemberDto? = null,
    val token: String = "",
    val rooms: List<RoomDto> = emptyList(),
    val members: List<MemberDto> = emptyList(),
    val activeRoom: RoomDto? = null,
    val messages: List<DecryptedMessage> = emptyList(),
    val wsConnected: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    val activeAccountKey: String = "",
    val savedAccounts: List<SavedFamilyAccount> = emptyList(),
    val addingAccount: Boolean = false
)

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val sessionStore = SessionStore(application)
    private val apiClient = ChatApiClient()

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var derivedKey: SecretKey? = null
    private var legacyDerivedKey: SecretKey? = null
    private var wsJob: Job? = null
    private var workspaceJob: Job? = null

    init {
        observeSavedAccounts()
        restoreSession()
    }

    private fun observeSavedAccounts() {
        viewModelScope.launch {
            sessionStore.sessionFlow.collect { saved ->
                _uiState.update {
                    it.copy(
                        savedAccounts = saved.accounts,
                        activeAccountKey = saved.activeAccountKey
                    )
                }
            }
        }
    }

    private fun buildPairingBundle(
        familyId: String,
        account: String,
        targetDomain: String,
        tunnelToken: String,
        expiresAt: Long? = null
    ): String {
        if (tunnelToken.isBlank()) return ""
        return PairingBundleCodec.encode(
            BackendProvisionPayload(
                familyId = familyId,
                authorizedAccount = account,
                tunnelDomain = targetDomain,
                tunnelToken = tunnelToken,
                expiresAt = expiresAt
            )
        )
    }

    private fun restoreSession() {
        viewModelScope.launch {
            val saved: SavedSession = sessionStore.sessionFlow.first()
            val bundle = buildPairingBundle(
                familyId = saved.expectedFamilyId,
                account = saved.authorizedAccount,
                targetDomain = saved.serverUrl,
                tunnelToken = saved.pendingTunnelToken
            )
            _uiState.update {
                it.copy(
                    managerUrl = saved.managerUrl,
                    expectedFamilyId = saved.expectedFamilyId,
                    authorizedAccount = saved.authorizedAccount,
                    receivedTunnelToken = saved.pendingTunnelToken,
                    pairingBundle = bundle,
                    activeAccountKey = saved.activeAccountKey,
                    savedAccounts = saved.accounts
                )
            }
            if (saved.serverUrl.isNotBlank() && saved.familyPassphrase.isNotBlank()) {
                val (primaryKey, fallbackKey) = withContext(Dispatchers.Default) {
                    CryptoBox.deriveKey(saved.familyPassphrase, saved.expectedFamilyId) to
                        if (saved.expectedFamilyId.isNotBlank()) CryptoBox.deriveLegacyKey(saved.familyPassphrase) else null
                }
                derivedKey = primaryKey
                legacyDerivedKey = fallbackKey
                _uiState.update {
                    it.copy(
                        serverUrl = saved.serverUrl,
                        familyPassphrase = saved.familyPassphrase,
                        token = saved.token
                    )
                }
                if (saved.token.isNotBlank()) {
                    val info = apiClient.fetchServerInfo(saved.serverUrl).getOrNull()
                    val familyMatched = saved.expectedFamilyId.isBlank() ||
                        (info?.familyId?.equals(saved.expectedFamilyId, ignoreCase = true) == true)
                    if (info != null && familyMatched) {
                        val adminAccount = info.authorizedAdminAccount.ifBlank { saved.authorizedAccount }
                        val normalizedAdmin = HearthProtocol.normalizePhone(adminAccount)
                        val normalizedMemberPhone = HearthProtocol.normalizePhone(saved.phone)
                        val resolvedIsAdmin = saved.isAdmin || (normalizedAdmin.isNotBlank() &&
                            normalizedMemberPhone.isNotBlank() &&
                            normalizedMemberPhone == normalizedAdmin)
                        sessionStore.updateAccountMetadata(
                            accountKey = saved.activeAccountKey,
                            familyName = info.familyName,
                            isAdmin = resolvedIsAdmin
                        )
                        _uiState.update {
                            it.copy(
                                serverInfo = info,
                                currentUser = MemberDto(
                                    id = saved.userId,
                                    displayName = saved.displayName,
                                    roleLabel = saved.roleLabel,
                                    phone = saved.phone,
                                    online = true,
                                    isAdmin = resolvedIsAdmin
                                ),
                                route = ClientRoute.ROOMS
                            )
                        }
                        loadWorkspaceAndConnect()
                    } else if (saved.pendingTunnelToken.isNotBlank()) {
                        _uiState.update { it.copy(route = ClientRoute.PAIR_HANDOFF) }
                    }
                } else if (saved.pendingTunnelToken.isNotBlank()) {
                    _uiState.update { it.copy(route = ClientRoute.PAIR_HANDOFF) }
                }
            }
        }
    }

    fun checkManagerHealth(managerUrl: String) {
        if (managerUrl.isBlank()) {
            _uiState.update { it.copy(error = "请填写管理端地址") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            apiClient.checkManagerHealth(managerUrl).onSuccess { health ->
                val msg = if (health.ok && health.authStoreBound) {
                    "管理端已就绪 (authStoreBound: true)"
                } else {
                    "管理端可访问，但授权存储尚未绑定 (authStoreBound=${health.authStoreBound})"
                }
                _uiState.update { it.copy(loading = false, notice = msg) }
            }.onFailure { err ->
                _uiState.update { it.copy(loading = false, error = err.message ?: "无法连接管理端") }
            }
        }
    }

    /**
     * Step 1-3 of TunnelOps Management Portal handoff:
     * 1. POST {managerUrl}/api/external/login with { "phone": "..." }.
     * 2. TunnelOps rejects unauthorized/disabled/expired phones (HTTP 400/401/403/429).
     * 3. Receives { ok, phone, domain, url, tunnelId, token, expiresAt, commands }, saves url locally,
     *    disconnects immediately from TunnelOps, and lets the user copy token/bundle to Backend APK.
     */
    fun connectViaManager(
        managerUrl: String,
        phone: String,
        passphrase: String
    ) {
        if (managerUrl.isBlank() || phone.trim().length < 5 || passphrase.length < 4) {
            _uiState.update { it.copy(error = "请填写管理端地址、有效授权手机号和至少4位的家庭加密口令") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            val mgrResult = apiClient.authenticateWithManager(
                managerUrl = managerUrl,
                phone = phone
            )
            mgrResult.onFailure { err ->
                _uiState.update {
                    it.copy(loading = false, error = err.message ?: "无法连接管理端验证手机号")
                }
                return@launch
            }

            val authResp = mgrResult.getOrNull()!!
            val targetUrl = authResp.url.trim().ifBlank {
                val d = authResp.domain.trim()
                if (d.isNotBlank()) "https://${d.removePrefix("https://").removePrefix("http://")}" else ""
            }
            val tunnelToken = authResp.token.trim()
            if (!authResp.ok || targetUrl.isBlank() || tunnelToken.isBlank()) {
                _uiState.update {
                    it.copy(
                        loading = false,
                        error = authResp.error.ifBlank { "未获 Bot 管理员授权或管理端未返回隧道 Token" }
                    )
                }
                return@launch
            }

            val resolvedPhone = authResp.phone.trim().ifBlank { phone.trim() }
            val familyId = authResp.tunnelId.trim().ifBlank {
                "FAM-${targetUrl.removePrefix("https://").removePrefix("http://").substringBefore('.').uppercase()}"
            }
            val bundle = buildPairingBundle(
                familyId = familyId,
                account = resolvedPhone,
                targetDomain = targetUrl,
                tunnelToken = tunnelToken,
                expiresAt = authResp.expiresAt
            )
            val cliCmd = authResp.commands?.cli?.trim().orEmpty()
                .ifBlank { "cloudflared tunnel --no-autoupdate run --token $tunnelToken" }

            wsJob?.cancel()
            apiClient.disconnectWebSocket()

            val (primaryKey, fallbackKey) = withContext(Dispatchers.Default) {
                CryptoBox.deriveKey(passphrase, familyId) to CryptoBox.deriveLegacyKey(passphrase)
            }
            derivedKey = primaryKey
            legacyDerivedKey = fallbackKey

            sessionStore.saveConnection(
                serverUrl = targetUrl,
                passphrase = passphrase,
                expectedFamilyId = familyId,
                familyName = familyId,
                managerUrl = managerUrl.trim(),
                authorizedAccount = resolvedPhone,
                pendingTunnelToken = tunnelToken
            )
            _uiState.update {
                it.copy(
                    loading = false,
                    addingAccount = false,
                    managerUrl = managerUrl.trim(),
                    serverUrl = targetUrl,
                    expectedFamilyId = familyId,
                    authorizedAccount = resolvedPhone,
                    receivedTunnelToken = tunnelToken,
                    pairingBundle = bundle,
                    cliCommand = cliCmd,
                    expiresAt = authResp.expiresAt,
                    pairedViaManager = true,
                    familyPassphrase = passphrase,
                    serverInfo = null,
                    adminOverview = null,
                    currentUser = null,
                    token = "",
                    rooms = emptyList(),
                    members = emptyList(),
                    activeRoom = null,
                    messages = emptyList(),
                    wsConnected = false,
                    route = ClientRoute.PAIR_HANDOFF,
                    notice = "管理端验证通过并已断开！专属域名：$targetUrl"
                )
            }
        }
    }

    /**
     * Step 4: Once the user has pasted the token/bundle into the Backend APK and started the tunnel,
     * connect directly to targetDomain, verify familyId matches, and proceed to AuthScreen.
     */
    fun proceedFromHandoff() {
        val state = _uiState.value
        if (state.serverUrl.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            val infoResult = apiClient.fetchServerInfo(state.serverUrl)
            infoResult.onSuccess { info ->
                if (state.expectedFamilyId.isNotBlank()) {
                    if (info.familyId.isBlank()) {
                        _uiState.update {
                            it.copy(
                                loading = false,
                                error = "后端尚未粘贴配置包并绑定家庭 ${state.expectedFamilyId}，请先在后端「隧道与配对」粘贴激活"
                            )
                        }
                        return@onSuccess
                    }
                    if (!info.familyId.equals(state.expectedFamilyId, ignoreCase = true)) {
                        _uiState.update {
                            it.copy(
                                loading = false,
                                error = "目标域名服务端属于家庭 ${info.familyId}，与当前家庭 ${state.expectedFamilyId} 不符，已阻止误连"
                            )
                        }
                        return@onSuccess
                    }
                }
                sessionStore.updateAccountMetadata(
                    accountKey = _uiState.value.activeAccountKey,
                    familyName = info.familyName
                )
                _uiState.update {
                    it.copy(
                        loading = false,
                        serverInfo = info,
                        route = ClientRoute.AUTH
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        loading = false,
                        error = "尚未连接上 ${state.serverUrl}，请确认后端已粘贴 Token 并开启隧道 (${err.message ?: "连接超时"})"
                    )
                }
            }
        }
    }

    fun connectViaInviteQr(rawQr: String, passphrase: String) {
        val trimmedPassphrase = passphrase.trim()
        if (trimmedPassphrase.isNotEmpty() && trimmedPassphrase.length < 4) {
            _uiState.update { it.copy(error = "加密口令如填写则至少需 4 位，或留空在下一页输入") }
            return
        }
        val parsed = FamilyInviteCodec.decode(rawQr)
        if (parsed == null || parsed.serverUrl.isBlank()) {
            _uiState.update { it.copy(error = "未能从二维码识别有效的家庭专属 HTTPS 域名") }
            return
        }
        val normalizedUrl = parsed.serverUrl.trim().removeSuffix("/")
        if (!normalizedUrl.startsWith("https://", ignoreCase = true)) {
            _uiState.update { it.copy(error = "已取消局域网明文连接，仅支持 HTTPS 专属家庭域名") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            val infoResult = apiClient.fetchServerInfo(normalizedUrl)
            infoResult.onSuccess { info ->
                if (parsed.familyId.isNotBlank() &&
                    info.familyId.isNotBlank() &&
                    !parsed.familyId.equals(info.familyId, ignoreCase = true)
                ) {
                    _uiState.update {
                        it.copy(
                            loading = false,
                            error = "邀请二维码家庭编号 (${parsed.familyId}) 与目标服务端 (${info.familyId}) 不匹配，已阻止误连"
                        )
                    }
                    return@onSuccess
                }
                wsJob?.cancel()
                apiClient.disconnectWebSocket()
                val (primaryKey, fallbackKey) = withContext(Dispatchers.Default) {
                    if (trimmedPassphrase.length >= 4) {
                        CryptoBox.deriveKey(trimmedPassphrase, info.familyId) to
                            if (info.familyId.isNotBlank()) CryptoBox.deriveLegacyKey(trimmedPassphrase) else null
                    } else {
                        null to null
                    }
                }
                derivedKey = primaryKey
                legacyDerivedKey = fallbackKey
                sessionStore.saveConnection(
                    serverUrl = normalizedUrl,
                    passphrase = trimmedPassphrase,
                    expectedFamilyId = info.familyId,
                    familyName = info.familyName.ifBlank { parsed.familyName }
                )
                _uiState.update {
                    it.copy(
                        loading = false,
                        addingAccount = false,
                        serverUrl = normalizedUrl,
                        expectedFamilyId = info.familyId,
                        authorizedAccount = "",
                        receivedTunnelToken = "",
                        pairingBundle = "",
                        familyPassphrase = trimmedPassphrase,
                        serverInfo = info,
                        adminOverview = null,
                        currentUser = null,
                        token = "",
                        rooms = emptyList(),
                        members = emptyList(),
                        activeRoom = null,
                        messages = emptyList(),
                        wsConnected = false,
                        route = ClientRoute.AUTH,
                        notice = if (trimmedPassphrase.length >= 4) {
                            "已切换专属家庭域名：$normalizedUrl，请输入授权手机号并设置昵称密码加入"
                        } else {
                            "已识别家庭域名：$normalizedUrl，请输入授权手机号、昵称密码与家庭共享加密口令"
                        }
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(loading = false, error = err.message ?: "无法连接管理员家庭域名")
                }
            }
        }
    }

    fun connectToServer(serverUrl: String, passphrase: String) {
        val trimmed = serverUrl.trim()
        val trimmedPassphrase = passphrase.trim()
        if (trimmed.isBlank()) {
            _uiState.update { it.copy(error = "请输入家庭专属 HTTPS 域名或 JOIN1: 入家码") }
            return
        }
        if (trimmedPassphrase.isNotEmpty() && trimmedPassphrase.length < 4) {
            _uiState.update { it.copy(error = "加密口令如填写则至少需 4 位，或留空在下一页输入") }
            return
        }
        val decodedInvite = FamilyInviteCodec.decode(trimmed)
        if (decodedInvite != null && trimmed.startsWith(HearthProtocol.JOIN_BUNDLE_PREFIX, ignoreCase = true)) {
            connectViaInviteQr(trimmed, trimmedPassphrase)
            return
        }
        if (trimmed.startsWith("http://", ignoreCase = true)) {
            _uiState.update { it.copy(error = "已取消局域网明文 HTTP 连接，请使用 HTTPS 专属家庭域名") }
            return
        }
        val httpsUrl = if (trimmed.startsWith("https://", ignoreCase = true)) trimmed else "https://$trimmed"
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            val infoResult = apiClient.fetchServerInfo(httpsUrl)
            infoResult.onSuccess { info ->
                wsJob?.cancel()
                apiClient.disconnectWebSocket()
                val (primaryKey, fallbackKey) = withContext(Dispatchers.Default) {
                    if (trimmedPassphrase.length >= 4) {
                        CryptoBox.deriveKey(trimmedPassphrase, info.familyId) to
                            if (info.familyId.isNotBlank()) CryptoBox.deriveLegacyKey(trimmedPassphrase) else null
                    } else {
                        null to null
                    }
                }
                derivedKey = primaryKey
                legacyDerivedKey = fallbackKey
                sessionStore.saveConnection(
                    serverUrl = httpsUrl,
                    passphrase = trimmedPassphrase,
                    expectedFamilyId = info.familyId,
                    familyName = info.familyName
                )
                _uiState.update {
                    it.copy(
                        loading = false,
                        addingAccount = false,
                        serverUrl = httpsUrl,
                        expectedFamilyId = info.familyId,
                        authorizedAccount = "",
                        receivedTunnelToken = "",
                        pairingBundle = "",
                        familyPassphrase = trimmedPassphrase,
                        serverInfo = info,
                        adminOverview = null,
                        currentUser = null,
                        token = "",
                        rooms = emptyList(),
                        members = emptyList(),
                        activeRoom = null,
                        messages = emptyList(),
                        wsConnected = false,
                        route = ClientRoute.AUTH
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(loading = false, error = err.message ?: "无法连接家庭服务端")
                }
            }
        }
    }

    fun register(
        phone: String,
        displayName: String,
        roleLabel: String,
        pin: String,
        passphraseInput: String = ""
    ) {
        val state = _uiState.value
        val resolvedPassphrase = passphraseInput.trim().ifBlank { state.familyPassphrase }
        if (resolvedPassphrase.length < 4) {
            _uiState.update { it.copy(error = "请输入至少 4 位的家庭共享加密口令（需与管理员一致）") }
            return
        }
        val cleanPhone = HearthProtocol.normalizePhone(phone)
        val familyId = state.expectedFamilyId.ifBlank { state.serverInfo?.familyId.orEmpty() }
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            val result = apiClient.register(
                state.serverUrl,
                RegisterRequest(
                    displayName = displayName.trim(),
                    pin = pin,
                    phone = cleanPhone,
                    roleLabel = roleLabel.trim(),
                    expectedFamilyId = familyId
                )
            )
            result.onSuccess { auth ->
                val (primaryKey, fallbackKey) = withContext(Dispatchers.Default) {
                    CryptoBox.deriveKey(resolvedPassphrase, familyId) to
                        if (familyId.isNotBlank()) CryptoBox.deriveLegacyKey(resolvedPassphrase) else null
                }
                derivedKey = primaryKey
                legacyDerivedKey = fallbackKey
                sessionStore.updateActivePassphrase(resolvedPassphrase)
                sessionStore.saveAuth(
                    token = auth.token,
                    userId = auth.user.id,
                    displayName = auth.user.displayName,
                    roleLabel = auth.user.roleLabel,
                    phone = auth.user.phone,
                    isAdmin = auth.user.isAdmin,
                    familyName = _uiState.value.serverInfo?.familyName.orEmpty()
                )
                sessionStore.clearPendingTunnelToken()
                _uiState.update {
                    it.copy(
                        loading = false,
                        addingAccount = false,
                        familyPassphrase = resolvedPassphrase,
                        token = auth.token,
                        currentUser = auth.user,
                        receivedTunnelToken = "",
                        pairingBundle = "",
                        route = ClientRoute.ROOMS
                    )
                }
                loadWorkspaceAndConnect()
            }.onFailure { err ->
                _uiState.update { it.copy(loading = false, error = err.message ?: "注册失败") }
            }
        }
    }

    fun login(
        account: String,
        pin: String,
        passphraseInput: String = ""
    ) {
        val state = _uiState.value
        val resolvedPassphrase = passphraseInput.trim().ifBlank { state.familyPassphrase }
        if (resolvedPassphrase.length < 4) {
            _uiState.update { it.copy(error = "请输入至少 4 位的家庭共享加密口令（用于解密聊天记录）") }
            return
        }
        val trimmedAccount = account.trim()
        val familyId = state.expectedFamilyId.ifBlank { state.serverInfo?.familyId.orEmpty() }
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            val result = apiClient.login(
                state.serverUrl,
                LoginRequest(
                    displayName = trimmedAccount,
                    account = trimmedAccount,
                    pin = pin,
                    expectedFamilyId = familyId
                )
            )
            result.onSuccess { auth ->
                val (primaryKey, fallbackKey) = withContext(Dispatchers.Default) {
                    CryptoBox.deriveKey(resolvedPassphrase, familyId) to
                        if (familyId.isNotBlank()) CryptoBox.deriveLegacyKey(resolvedPassphrase) else null
                }
                derivedKey = primaryKey
                legacyDerivedKey = fallbackKey
                sessionStore.updateActivePassphrase(resolvedPassphrase)
                sessionStore.saveAuth(
                    token = auth.token,
                    userId = auth.user.id,
                    displayName = auth.user.displayName,
                    roleLabel = auth.user.roleLabel,
                    phone = auth.user.phone,
                    isAdmin = auth.user.isAdmin,
                    familyName = _uiState.value.serverInfo?.familyName.orEmpty()
                )
                sessionStore.clearPendingTunnelToken()
                _uiState.update {
                    it.copy(
                        loading = false,
                        addingAccount = false,
                        familyPassphrase = resolvedPassphrase,
                        token = auth.token,
                        currentUser = auth.user,
                        receivedTunnelToken = "",
                        pairingBundle = "",
                        route = ClientRoute.ROOMS
                    )
                }
                loadWorkspaceAndConnect()
            }.onFailure { err ->
                _uiState.update { it.copy(loading = false, error = err.message ?: "登录失败") }
            }
        }
    }

    fun updateFamilyPassphrase(newPassphrase: String) {
        val trimmed = newPassphrase.trim()
        if (trimmed.length < 4) {
            _uiState.update { it.copy(error = "家庭共享加密口令至少 4 位") }
            return
        }
        val state = _uiState.value
        val familyId = state.expectedFamilyId.ifBlank { state.serverInfo?.familyId.orEmpty() }
        viewModelScope.launch {
            val (primaryKey, fallbackKey) = withContext(Dispatchers.Default) {
                CryptoBox.deriveKey(trimmed, familyId) to
                    if (familyId.isNotBlank()) CryptoBox.deriveLegacyKey(trimmed) else null
            }
            derivedKey = primaryKey
            legacyDerivedKey = fallbackKey
            sessionStore.updateActivePassphrase(trimmed)
            _uiState.update {
                it.copy(
                    familyPassphrase = trimmed,
                    notice = "已更新本机家庭加密口令并重新解密消息"
                )
            }
            val currentRoom = state.activeRoom
            if (currentRoom != null && state.token.isNotBlank() && state.serverUrl.isNotBlank()) {
                apiClient.fetchMessages(state.serverUrl, state.token, currentRoom.id)
                    .onSuccess { list ->
                        val decrypted = list.map { decryptDto(it) }
                        _uiState.update { cur ->
                            if (cur.activeRoom?.id == currentRoom.id) {
                                cur.copy(messages = decrypted)
                            } else cur
                        }
                    }
            }
        }
    }

    fun changePin(currentPin: String, newPin: String) {
        val state = _uiState.value
        if (newPin.length < 4) {
            _uiState.update { it.copy(error = "新 PIN 码至少 4 位") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            val result = apiClient.changePin(
                state.serverUrl,
                state.token,
                ChangePinRequest(currentPin = currentPin, newPin = newPin)
            )
            result.onSuccess { auth ->
                sessionStore.saveAuth(
                    token = auth.token,
                    userId = auth.user.id,
                    displayName = auth.user.displayName,
                    roleLabel = auth.user.roleLabel,
                    phone = auth.user.phone,
                    isAdmin = auth.user.isAdmin,
                    familyName = _uiState.value.serverInfo?.familyName.orEmpty()
                )
                _uiState.update {
                    it.copy(
                        loading = false,
                        token = auth.token,
                        currentUser = auth.user,
                        notice = "个人登录 PIN 码已修改，并刷新安全凭证"
                    )
                }
                loadWorkspaceAndConnect()
            }.onFailure { err ->
                _uiState.update { it.copy(loading = false, error = err.message ?: "修改 PIN 码失败") }
            }
        }
    }

    fun startAddAccount() {
        _uiState.update {
            it.copy(
                addingAccount = true,
                error = null,
                route = ClientRoute.CONNECT
            )
        }
    }

    fun cancelAddAccount() {
        val state = _uiState.value
        if (state.currentUser != null && state.token.isNotBlank()) {
            _uiState.update {
                it.copy(
                    addingAccount = false,
                    error = null,
                    route = ClientRoute.ROOMS
                )
            }
        } else {
            val fallback = state.savedAccounts.firstOrNull { it.token.isNotBlank() }
            if (fallback != null) {
                switchAccount(fallback.accountKey)
            }
        }
    }

    fun switchAccount(accountKey: String) {
        val currentState = _uiState.value
        if (accountKey.isBlank()) return
        if (currentState.savedAccounts.none { it.accountKey == accountKey }) return
        if (accountKey == currentState.activeAccountKey &&
            currentState.currentUser != null &&
            currentState.token.isNotBlank() &&
            currentState.route != ClientRoute.CONNECT
        ) {
            _uiState.update { it.copy(addingAccount = false, route = ClientRoute.ROOMS) }
            return
        }

        wsJob?.cancel()
        workspaceJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            apiClient.disconnectWebSocket()
            val switched = sessionStore.switchToAccount(accountKey) ?: run {
                _uiState.update { it.copy(loading = false, error = "未找到已保存的家庭账号") }
                return@launch
            }

            val (primaryKey, fallbackKey) = withContext(Dispatchers.Default) {
                if (switched.familyPassphrase.isNotBlank()) {
                    CryptoBox.deriveKey(switched.familyPassphrase, switched.expectedFamilyId) to
                        if (switched.expectedFamilyId.isNotBlank()) CryptoBox.deriveLegacyKey(switched.familyPassphrase) else null
                } else {
                    null to null
                }
            }
            derivedKey = primaryKey
            legacyDerivedKey = fallbackKey

            val bundle = buildPairingBundle(
                familyId = switched.expectedFamilyId,
                account = switched.authorizedAccount,
                targetDomain = switched.serverUrl,
                tunnelToken = switched.pendingTunnelToken
            )

            _uiState.update {
                it.copy(
                    addingAccount = false,
                    activeAccountKey = switched.accountKey,
                    managerUrl = switched.managerUrl,
                    serverUrl = switched.serverUrl,
                    expectedFamilyId = switched.expectedFamilyId,
                    authorizedAccount = switched.authorizedAccount,
                    receivedTunnelToken = switched.pendingTunnelToken,
                    pairingBundle = bundle,
                    familyPassphrase = switched.familyPassphrase,
                    token = switched.token,
                    serverInfo = null,
                    adminOverview = null,
                    currentUser = null,
                    rooms = emptyList(),
                    members = emptyList(),
                    activeRoom = null,
                    messages = emptyList(),
                    wsConnected = false
                )
            }

            if (switched.serverUrl.isBlank()) {
                _uiState.update { it.copy(loading = false, route = ClientRoute.CONNECT) }
                return@launch
            }

            val infoResult = apiClient.fetchServerInfo(switched.serverUrl)
            val info = infoResult.getOrNull()
            if (info == null) {
                _uiState.update {
                    it.copy(
                        loading = false,
                        route = if (switched.pendingTunnelToken.isNotBlank()) ClientRoute.PAIR_HANDOFF else ClientRoute.CONNECT,
                        error = "无法连接 ${switched.serverUrl}：${infoResult.exceptionOrNull()?.message ?: "请检查后端隧道是否在线"}"
                    )
                }
                return@launch
            }

            if (switched.expectedFamilyId.isNotBlank() &&
                info.familyId.isNotBlank() &&
                !info.familyId.equals(switched.expectedFamilyId, ignoreCase = true)
            ) {
                _uiState.update {
                    it.copy(
                        loading = false,
                        route = ClientRoute.CONNECT,
                        error = "目标域名服务端家庭编号 (${info.familyId}) 与已保存家庭 (${switched.expectedFamilyId}) 不匹配，已阻止切换"
                    )
                }
                return@launch
            }

            val adminAccount = info.authorizedAdminAccount.ifBlank { switched.authorizedAccount }
            val normalizedAdmin = HearthProtocol.normalizePhone(adminAccount)
            val normalizedSwitchedPhone = HearthProtocol.normalizePhone(switched.phone)
            val resolvedIsAdmin = switched.isAdmin || (normalizedAdmin.isNotBlank() &&
                normalizedSwitchedPhone.isNotBlank() &&
                normalizedSwitchedPhone == normalizedAdmin)

            sessionStore.updateAccountMetadata(
                accountKey = switched.accountKey,
                familyName = info.familyName,
                isAdmin = resolvedIsAdmin
            )

            if (switched.token.isNotBlank() && switched.familyPassphrase.isNotBlank()) {
                val familyDisplay = info.familyName.ifBlank { switched.familyName.ifBlank { switched.serverUrl } }
                _uiState.update {
                    it.copy(
                        loading = false,
                        serverInfo = info,
                        currentUser = MemberDto(
                            id = switched.userId,
                            displayName = switched.displayName,
                            roleLabel = switched.roleLabel,
                            phone = switched.phone,
                            online = true,
                            isAdmin = resolvedIsAdmin
                        ),
                        route = ClientRoute.ROOMS,
                        notice = "已切换至 $familyDisplay（${switched.displayName}）"
                    )
                }
                loadWorkspaceAndConnect()
            } else if (switched.pendingTunnelToken.isNotBlank()) {
                _uiState.update {
                    it.copy(
                        loading = false,
                        serverInfo = info,
                        route = ClientRoute.PAIR_HANDOFF
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        loading = false,
                        serverInfo = info,
                        route = ClientRoute.AUTH
                    )
                }
            }
        }
    }

    fun removeSavedAccount(accountKey: String) {
        val state = _uiState.value
        val isRemovingActive = accountKey == state.activeAccountKey
        viewModelScope.launch {
            if (isRemovingActive) {
                wsJob?.cancel()
                workspaceJob?.cancel()
                apiClient.disconnectWebSocket()
            }
            val remaining = sessionStore.removeAccount(accountKey)
            if (!isRemovingActive) {
                _uiState.update { it.copy(notice = "已移除保存的家庭账号") }
                return@launch
            }
            derivedKey = null
            legacyDerivedKey = null
            if (remaining.isNotEmpty()) {
                switchAccount(remaining.first().accountKey)
            } else {
                _uiState.value = ChatUiState(notice = "已移除该家庭账号")
            }
        }
    }

    fun backToConnect() {
        _uiState.update { it.copy(route = ClientRoute.CONNECT) }
    }

    fun backToHandoff() {
        val state = _uiState.value
        if (state.receivedTunnelToken.isNotBlank()) {
            _uiState.update { it.copy(route = ClientRoute.PAIR_HANDOFF) }
        } else {
            _uiState.update { it.copy(route = ClientRoute.CONNECT) }
        }
    }

    private suspend fun handleUnauthorizedSession(reason: String) {
        wsJob?.cancel()
        workspaceJob?.cancel()
        apiClient.disconnectWebSocket()
        sessionStore.clearAuth()
        _uiState.update {
            it.copy(
                token = "",
                currentUser = null,
                adminOverview = null,
                rooms = emptyList(),
                messages = emptyList(),
                activeRoom = null,
                wsConnected = false,
                route = if (it.serverUrl.isNotBlank()) ClientRoute.AUTH else ClientRoute.CONNECT,
                error = reason
            )
        }
    }

    private fun loadWorkspaceAndConnect() {
        val state = _uiState.value
        if (state.serverUrl.isBlank() || state.token.isBlank()) return
        val expectedServerUrl = state.serverUrl
        val expectedToken = state.token

        workspaceJob?.cancel()
        workspaceJob = viewModelScope.launch {
            val roomsResult = apiClient.fetchRooms(expectedServerUrl, expectedToken)
            val membersResult = apiClient.fetchMembers(expectedServerUrl, expectedToken)
            val current = _uiState.value
            if (current.serverUrl != expectedServerUrl || current.token != expectedToken) {
                return@launch
            }
            val authFailure = roomsResult.exceptionOrNull() as? UnauthorizedSessionException
                ?: membersResult.exceptionOrNull() as? UnauthorizedSessionException
            if (authFailure != null) {
                handleUnauthorizedSession("登录凭证已失效（PIN 已重置或已被移除），请重新登录")
                return@launch
            }
            _uiState.update {
                if (it.serverUrl != expectedServerUrl || it.token != expectedToken) it
                else it.copy(
                    rooms = roomsResult.getOrDefault(it.rooms),
                    members = membersResult.getOrDefault(it.members)
                )
            }
        }

        wsJob?.cancel()
        wsJob = viewModelScope.launch {
            while (true) {
                val result = runCatching {
                    apiClient.observeWebSocket(
                        baseUrl = expectedServerUrl,
                        token = expectedToken,
                        onConnected = {
                            _uiState.update {
                                if (it.serverUrl == expectedServerUrl && it.token == expectedToken) {
                                    it.copy(wsConnected = true)
                                } else it
                            }
                            val currentRoom = _uiState.value.activeRoom
                            if (currentRoom != null) {
                                viewModelScope.launch {
                                    val msgResult = apiClient.fetchMessages(expectedServerUrl, expectedToken, currentRoom.id)
                                    val msgErr = msgResult.exceptionOrNull()
                                    if (msgErr is UnauthorizedSessionException) {
                                        val latest = _uiState.value
                                        if (latest.serverUrl == expectedServerUrl && latest.token == expectedToken) {
                                            handleUnauthorizedSession("登录凭证已失效（PIN 已重置或已被移除），请重新登录")
                                        }
                                        return@launch
                                    }
                                    msgResult.onSuccess { list ->
                                        val decrypted = list.map { decryptDto(it) }
                                        _uiState.update { cur ->
                                            if (cur.serverUrl == expectedServerUrl &&
                                                cur.token == expectedToken &&
                                                cur.activeRoom?.id == currentRoom.id
                                            ) {
                                                cur.copy(messages = decrypted)
                                            } else cur
                                        }
                                    }
                                }
                            }
                        }
                    ).collect { frame ->
                        when (frame) {
                            is WsServerFrame.NewMessage -> {
                                val decrypted = decryptDto(frame.message)
                                _uiState.update { current ->
                                    if (current.activeRoom?.id == decrypted.roomId &&
                                        current.messages.none { it.id == decrypted.id }
                                    ) {
                                        current.copy(messages = current.messages + decrypted)
                                    } else {
                                        current
                                    }
                                }
                            }

                            is WsServerFrame.RoomCreated -> {
                                _uiState.update { current ->
                                    if (current.rooms.any { it.id == frame.room.id }) {
                                        current
                                    } else {
                                        current.copy(rooms = current.rooms + frame.room)
                                    }
                                }
                            }

                            is WsServerFrame.Presence -> {
                                var shouldRefreshAdmin = false
                                _uiState.update { current ->
                                    shouldRefreshAdmin = current.route == ClientRoute.ADMIN_CONSOLE &&
                                        current.currentUser?.isAdmin == true
                                    val updatedMe = frame.onlineMembers.firstOrNull {
                                        it.id == current.currentUser?.id
                                    } ?: current.currentUser
                                    current.copy(
                                        members = frame.onlineMembers,
                                        currentUser = updatedMe
                                    )
                                }
                                if (shouldRefreshAdmin) {
                                    viewModelScope.launch {
                                        val latest = _uiState.value
                                        if (latest.token.isNotBlank() && latest.serverUrl.isNotBlank()) {
                                            apiClient.fetchAdminOverview(latest.serverUrl, latest.token)
                                                .onSuccess { overview ->
                                                    _uiState.update { it.copy(adminOverview = overview) }
                                                }
                                        }
                                    }
                                }
                            }

                            is WsServerFrame.ErrorFrame -> {
                                _uiState.update { it.copy(error = frame.reason) }
                            }

                            is WsServerFrame.Pong -> Unit
                        }
                    }
                }
                val err = result.exceptionOrNull()
                if (err is UnauthorizedSessionException) {
                    handleUnauthorizedSession(err.message ?: "登录凭证已失效，请重新登录")
                    break
                }
                _uiState.update { it.copy(wsConnected = false) }
                delay(2500)
            }
        }
    }

    fun openRoom(room: RoomDto) {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(activeRoom = room, route = ClientRoute.CHAT, loading = true) }
            val result = apiClient.fetchMessages(state.serverUrl, state.token, room.id)
            result.onSuccess { list ->
                val decrypted = list.map { decryptDto(it) }
                _uiState.update { it.copy(loading = false, messages = decrypted) }
            }.onFailure { err ->
                _uiState.update { it.copy(loading = false, error = err.message) }
            }
        }
    }

    fun backToRooms() {
        _uiState.update { it.copy(route = ClientRoute.ROOMS, activeRoom = null, messages = emptyList()) }
    }

    fun createRoom(name: String, description: String) {
        val state = _uiState.value
        viewModelScope.launch {
            apiClient.createRoom(state.serverUrl, state.token, name, description)
                .onSuccess { created ->
                    _uiState.update { current ->
                        if (current.rooms.any { it.id == created.id }) current
                        else current.copy(rooms = current.rooms + created)
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(error = err.message) }
                }
        }
    }

    fun sendMessage(plaintext: String) {
        val trimmed = plaintext.trim()
        val room = _uiState.value.activeRoom ?: return
        val key = derivedKey ?: return
        if (trimmed.isEmpty()) return

        viewModelScope.launch {
            val encrypted = withContext(Dispatchers.Default) { CryptoBox.encrypt(trimmed, key) }
            val frame = WsClientFrame.SendMessage(
                roomId = room.id,
                ciphertext = encrypted.ciphertext,
                iv = encrypted.iv,
                clientMessageId = UUID.randomUUID().toString()
            )
            apiClient.sendEncryptedMessage(frame).onFailure { err ->
                _uiState.update { it.copy(error = err.message ?: "发送失败") }
            }
        }
    }

    fun openAdminConsole() {
        val state = _uiState.value
        if (state.currentUser?.isAdmin != true) {
            _uiState.update { it.copy(error = "仅家庭管理员可打开家庭管理台") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            val overviewRes = apiClient.fetchAdminOverview(state.serverUrl, state.token)
            val membersRes = apiClient.fetchMembers(state.serverUrl, state.token)
            overviewRes.onSuccess { overview ->
                _uiState.update {
                    it.copy(
                        loading = false,
                        adminOverview = overview,
                        members = membersRes.getOrDefault(it.members),
                        route = ClientRoute.ADMIN_CONSOLE
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(loading = false, error = err.message ?: "无法获取管理台信息") }
            }
        }
    }

    fun closeAdminConsole() {
        _uiState.update { it.copy(route = ClientRoute.ROOMS) }
    }

    fun refreshAdminConsole() {
        val state = _uiState.value
        if (state.currentUser?.isAdmin != true) return
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            val overviewRes = apiClient.fetchAdminOverview(state.serverUrl, state.token)
            val membersRes = apiClient.fetchMembers(state.serverUrl, state.token)
            overviewRes.onSuccess { overview ->
                _uiState.update {
                    it.copy(
                        loading = false,
                        adminOverview = overview,
                        members = membersRes.getOrDefault(it.members)
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(loading = false, error = err.message ?: "刷新管理台失败") }
            }
        }
    }

    fun authorizePhone(phone: String, note: String) {
        val state = _uiState.value
        if (state.currentUser?.isAdmin != true) return
        val cleanPhone = HearthProtocol.normalizePhone(phone)
        if (cleanPhone.length < 5) {
            _uiState.update { it.copy(error = "请输入有效的家人手机号（至少 5 位）") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            apiClient.authorizePhone(state.serverUrl, state.token, cleanPhone, note.trim()).onSuccess { overview ->
                _uiState.update {
                    it.copy(
                        loading = false,
                        adminOverview = overview,
                        notice = "已授权手机号 $cleanPhone，入家二维码已就绪"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(loading = false, error = err.message ?: "授权手机号失败") }
            }
        }
    }

    fun revokeAuthorizedPhone(phone: String) {
        val state = _uiState.value
        if (state.currentUser?.isAdmin != true) return
        val cleanPhone = HearthProtocol.normalizePhone(phone)
        if (cleanPhone.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            apiClient.revokeAuthorizedPhone(state.serverUrl, state.token, cleanPhone).onSuccess { overview ->
                _uiState.update {
                    it.copy(
                        loading = false,
                        adminOverview = overview,
                        notice = "已撤销手机号 $cleanPhone 的入家授权"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(loading = false, error = err.message ?: "撤销授权失败") }
            }
        }
    }

    fun toggleRegistrationLock(locked: Boolean) {
        val state = _uiState.value
        if (state.currentUser?.isAdmin != true) return
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            apiClient.setRegistrationLock(state.serverUrl, state.token, locked).onSuccess { overview ->
                _uiState.update {
                    it.copy(
                        loading = false,
                        adminOverview = overview,
                        serverInfo = it.serverInfo?.copy(registrationLocked = overview.registrationLocked),
                        notice = if (overview.registrationLocked) "已锁定新成员加入" else "已允许授权手机号通过扫码注册加入"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(loading = false, error = err.message ?: "更新准入开关失败") }
            }
        }
    }

    fun adminResetPin(memberId: String, newPin: String) {
        val state = _uiState.value
        if (state.currentUser?.isAdmin != true) return
        if (newPin.trim().length < 4) {
            _uiState.update { it.copy(error = "新 PIN 码至少 4 位") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            apiClient.adminResetMemberPin(state.serverUrl, state.token, memberId, newPin.trim()).onSuccess {
                val membersRes = apiClient.fetchMembers(state.serverUrl, state.token)
                val overviewRes = apiClient.fetchAdminOverview(state.serverUrl, state.token)
                _uiState.update {
                    it.copy(
                        loading = false,
                        members = membersRes.getOrDefault(it.members),
                        adminOverview = overviewRes.getOrDefault(it.adminOverview),
                        notice = "已重置该家庭成员的登录 PIN 码"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(loading = false, error = err.message ?: "重置 PIN 码失败") }
            }
        }
    }

    fun adminRemoveMember(memberId: String) {
        val state = _uiState.value
        if (state.currentUser?.isAdmin != true) return
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            apiClient.adminRemoveMember(state.serverUrl, state.token, memberId).onSuccess {
                val membersRes = apiClient.fetchMembers(state.serverUrl, state.token)
                val overviewRes = apiClient.fetchAdminOverview(state.serverUrl, state.token)
                _uiState.update {
                    it.copy(
                        loading = false,
                        members = membersRes.getOrDefault(it.members),
                        adminOverview = overviewRes.getOrDefault(it.adminOverview),
                        notice = "已将该成员从本家庭移除"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(loading = false, error = err.message ?: "移除成员失败") }
            }
        }
    }

    fun logout() {
        wsJob?.cancel()
        workspaceJob?.cancel()
        viewModelScope.launch {
            apiClient.disconnectWebSocket()
            sessionStore.clearAuth()
            _uiState.update {
                it.copy(
                    token = "",
                    currentUser = null,
                    adminOverview = null,
                    rooms = emptyList(),
                    messages = emptyList(),
                    activeRoom = null,
                    wsConnected = false,
                    route = ClientRoute.CONNECT
                )
            }
        }
    }

    fun resetConnection() {
        wsJob?.cancel()
        workspaceJob?.cancel()
        derivedKey = null
        legacyDerivedKey = null
        viewModelScope.launch {
            apiClient.disconnectWebSocket()
            sessionStore.clearAll()
            _uiState.value = ChatUiState(notice = "已清除本地保存的连接地址、隧道凭证与加密口令")
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun clearNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    override fun onCleared() {
        wsJob?.cancel()
        workspaceJob?.cancel()
        apiClient.close()
        super.onCleared()
    }

    private fun decryptDto(dto: MessageDto): DecryptedMessage {
        val key = derivedKey
        if (key == null) {
            return DecryptedMessage(
                id = dto.id,
                roomId = dto.roomId,
                senderId = dto.senderId,
                senderName = dto.senderName,
                senderRole = dto.senderRole,
                text = "[缺少家庭密钥，无法解密]",
                decryptFailed = true,
                createdAt = dto.createdAt
            )
        }
        val plain = CryptoBox.decrypt(dto.ciphertext, dto.iv, key).let { res ->
            if (res.isSuccess || legacyDerivedKey == null) res
            else CryptoBox.decrypt(dto.ciphertext, dto.iv, legacyDerivedKey!!)
        }
        return DecryptedMessage(
            id = dto.id,
            roomId = dto.roomId,
            senderId = dto.senderId,
            senderName = dto.senderName,
            senderRole = dto.senderRole,
            text = plain.getOrElse { "[家庭口令不匹配，解密失败]" },
            decryptFailed = plain.isFailure,
            createdAt = dto.createdAt
        )
    }
}
