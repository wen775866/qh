package com.familychat.server.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import com.familychat.server.data.AuthorizedPhoneEntity
import com.familychat.server.data.ServerConfigEntity
import com.familychat.server.data.ServerDatabase
import com.familychat.server.network.KtorChatEngine
import com.familychat.server.security.AuthSecurity
import com.familychat.server.tunnel.CloudflareTunnelManager
import com.familychat.server.tunnel.TunnelKind
import com.familychat.server.tunnel.TunnelRuntimeState
import com.familychat.shared.BackendProvisionPayload
import com.familychat.shared.HearthProtocol
import com.familychat.shared.PairingBundleCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ServerRuntimeState(
    val running: Boolean = false,
    val port: Int = HearthProtocol.DEFAULT_PORT,
    val localIp: String = "127.0.0.1",
    val familyName: String = "温暖一家",
    val onlineCount: Int = 0,
    val paired: Boolean = false,
    val registrationLocked: Boolean = false,
    val boundFamilyId: String = "",
    val authorizedAdminAccount: String = "",
    val tunnel: TunnelRuntimeState = TunnelRuntimeState(),
    val savedTunnelDomain: String = "",
    val savedTunnelToken: String = "",
    val error: String? = null
)

class HearthServerService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var db: ServerDatabase
    private lateinit var chatEngine: KtorChatEngine
    private lateinit var tunnelManager: CloudflareTunnelManager
    private val provisionMutex = Mutex()

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onCreate() {
        super.onCreate()
        db = ServerDatabase.getInstance(this)
        chatEngine = KtorChatEngine(
            db = db,
            onRegistrationLockChanged = { locked ->
                _runtimeState.value = _runtimeState.value.copy(registrationLocked = locked)
            }
        )
        tunnelManager = CloudflareTunnelManager(this, serviceScope)
        createNotificationChannel()
        _runtimeState.value = _runtimeState.value.copy(tunnel = tunnelManager.state.value)

        serviceScope.launch {
            val configDao = db.configDao()
            val savedFamily = configDao.getValue(KtorChatEngine.KEY_FAMILY_NAME) ?: "温暖一家"
            val savedPort = configDao.getValue(KEY_SAVED_PORT)?.toIntOrNull() ?: HearthProtocol.DEFAULT_PORT
            val savedDomain = configDao.getValue(KEY_TUNNEL_DOMAIN) ?: ""
            val savedToken = configDao.getValue(KEY_TUNNEL_TOKEN) ?: ""
            val savedFamilyId = configDao.getValue(KtorChatEngine.KEY_FAMILY_ID) ?: ""
            val savedAdmin = configDao.getValue(KtorChatEngine.KEY_AUTHORIZED_ADMIN) ?: ""
            val isPaired = configDao.getValue(KtorChatEngine.KEY_PAIRED) == "true"
            val registrationLocked = configDao.getValue(KtorChatEngine.KEY_REGISTRATION_LOCKED) == "true"

            _runtimeState.value = _runtimeState.value.copy(
                familyName = savedFamily,
                port = savedPort,
                paired = isPaired,
                registrationLocked = registrationLocked,
                boundFamilyId = savedFamilyId,
                authorizedAdminAccount = savedAdmin,
                savedTunnelDomain = savedDomain,
                savedTunnelToken = savedToken
            )
        }

        serviceScope.launch {
            chatEngine.onlineMemberIds.collect { ids ->
                _runtimeState.value = _runtimeState.value.copy(onlineCount = ids.size)
            }
        }
        serviceScope.launch {
            tunnelManager.state.collect { tunnelState ->
                _runtimeState.value = _runtimeState.value.copy(tunnel = tunnelState)
                if (_runtimeState.value.running) {
                    val text = when {
                        tunnelState.connected && !tunnelState.publicUrl.isNullOrBlank() ->
                            "专属隧道已打通 · ${tunnelState.publicUrl}"
                        tunnelState.running ->
                            "正在连接专属隧道 · ${tunnelState.publicUrl ?: "HTTP/2"}"
                        tunnelState.reconnecting ->
                            "专属隧道断开，第 ${tunnelState.reconnectAttempt} 次自动重连中..."
                        else ->
                            "本地服务运行中 · 127.0.0.1:${_runtimeState.value.port}"
                    }
                    getSystemService(NotificationManager::class.java)?.notify(
                        NOTIFICATION_ID,
                        buildNotification(text)
                    )
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val port = intent.getIntExtra(EXTRA_PORT, HearthProtocol.DEFAULT_PORT)
                val familyName = intent.getStringExtra(EXTRA_FAMILY_NAME) ?: "温暖一家"
                startForeground(NOTIFICATION_ID, buildNotification("正在启动家庭私密聊天服务端..."))
                startServer(port, familyName)
            }

            ACTION_TOGGLE_REGISTRATION_LOCK -> {
                val locked = intent.getBooleanExtra(EXTRA_REGISTRATION_LOCKED, false)
                serviceScope.launch {
                    db.configDao().setValue(
                        ServerConfigEntity(KtorChatEngine.KEY_REGISTRATION_LOCKED, locked.toString())
                    )
                    _runtimeState.value = _runtimeState.value.copy(registrationLocked = locked)
                }
            }

            ACTION_REMOVE_MEMBER -> {
                val memberId = intent.getStringExtra(EXTRA_MEMBER_ID) ?: ""
                if (memberId.isNotBlank()) {
                    serviceScope.launch {
                        val target = db.memberDao().findById(memberId)
                        if (target != null && !target.isAdmin) {
                            db.memberDao().bumpTokenVersion(memberId)
                            db.memberDao().deleteById(memberId)
                            if (target.phone.isNotBlank()) {
                                db.authorizedPhoneDao().deleteByPhone(target.phone)
                            }
                            chatEngine.kickMember(memberId)
                        }
                    }
                }
            }

            ACTION_AUTHORIZE_PHONE -> {
                val cleanPhone = HearthProtocol.normalizePhone(intent.getStringExtra(EXTRA_PHONE) ?: "")
                val note = intent.getStringExtra(EXTRA_PHONE_NOTE)?.trim().orEmpty()
                if (cleanPhone.length >= 5) {
                    serviceScope.launch {
                        val existing = db.memberDao().findByPhone(cleanPhone)
                        db.authorizedPhoneDao().insert(
                            AuthorizedPhoneEntity(
                                phone = cleanPhone,
                                note = note,
                                createdAt = System.currentTimeMillis(),
                                usedByMemberId = existing?.id,
                                usedByDisplayName = existing?.displayName
                            )
                        )
                    }
                }
            }

            ACTION_REVOKE_PHONE -> {
                val cleanPhone = HearthProtocol.normalizePhone(intent.getStringExtra(EXTRA_PHONE) ?: "")
                if (cleanPhone.isNotBlank()) {
                    serviceScope.launch {
                        val normalizedAdmin = HearthProtocol.normalizePhone(
                            db.configDao().getValue(KtorChatEngine.KEY_AUTHORIZED_ADMIN).orEmpty()
                        )
                        val boundMember = db.memberDao().findByPhone(cleanPhone)
                        if (cleanPhone == normalizedAdmin || boundMember?.isAdmin == true) {
                            _runtimeState.value = _runtimeState.value.copy(error = "管理员自身手机号不可从白名单移除")
                            return@launch
                        }
                        db.authorizedPhoneDao().deleteByPhone(cleanPhone)
                        if (boundMember != null) {
                            db.memberDao().bumpTokenVersion(boundMember.id)
                            db.memberDao().deleteById(boundMember.id)
                            chatEngine.kickMember(boundMember.id)
                        }
                    }
                }
            }

            ACTION_RESET_MEMBER_PIN -> {
                val memberId = intent.getStringExtra(EXTRA_MEMBER_ID) ?: ""
                val newPin = intent.getStringExtra(EXTRA_NEW_PIN) ?: ""
                if (memberId.isNotBlank() && newPin.length >= 4) {
                    serviceScope.launch {
                        val salt = AuthSecurity.generateSalt()
                        val pinHash = AuthSecurity.hashPin(newPin, salt)
                        db.memberDao().updatePinAndBumpVersion(memberId, pinHash, salt)
                        chatEngine.kickMember(memberId)
                    }
                }
            }

            ACTION_APPLY_TOKEN_CONFIG -> {
                val rawTokenOrBundle = intent.getStringExtra(EXTRA_TUNNEL_TOKEN) ?: ""
                val domain = intent.getStringExtra(EXTRA_TUNNEL_DOMAIN) ?: ""
                val familyId = intent.getStringExtra(EXTRA_FAMILY_ID) ?: ""
                val adminAccount = intent.getStringExtra(EXTRA_ADMIN_ACCOUNT) ?: ""
                if (!_runtimeState.value.running) {
                    startForeground(NOTIFICATION_ID, buildNotification("正在启动家庭服务与专属隧道..."))
                }
                serviceScope.launch {
                    val decoded = PairingBundleCodec.decode(rawTokenOrBundle)
                    val payload = BackendProvisionPayload(
                        familyId = familyId.ifBlank { decoded?.familyId.orEmpty() },
                        authorizedAccount = adminAccount.ifBlank { decoded?.authorizedAccount.orEmpty() },
                        tunnelDomain = domain.ifBlank { decoded?.tunnelDomain.orEmpty() },
                        tunnelToken = decoded?.tunnelToken.orEmpty().ifBlank { rawTokenOrBundle.trim() },
                        expiresAt = decoded?.expiresAt
                    )
                    applyPastedProvision(payload)
                }
            }

            ACTION_RESET_PAIRING -> {
                serviceScope.launch {
                    provisionMutex.withLock {
                        resetFamilyDataLocked()
                        val configDao = db.configDao()
                        configDao.setValue(ServerConfigEntity(KtorChatEngine.KEY_PAIRED, "false"))
                        configDao.setValue(ServerConfigEntity(KtorChatEngine.KEY_FAMILY_ID, ""))
                        configDao.setValue(ServerConfigEntity(KtorChatEngine.KEY_AUTHORIZED_ADMIN, ""))
                        configDao.setValue(ServerConfigEntity(KtorChatEngine.KEY_REGISTRATION_LOCKED, "false"))
                        configDao.setValue(ServerConfigEntity(KEY_TUNNEL_DOMAIN, ""))
                        configDao.setValue(ServerConfigEntity(KEY_TUNNEL_TOKEN, ""))
                        tunnelManager.stop()
                        _runtimeState.value = _runtimeState.value.copy(
                            paired = false,
                            registrationLocked = false,
                            boundFamilyId = "",
                            authorizedAdminAccount = "",
                            savedTunnelDomain = "",
                            savedTunnelToken = "",
                            error = null
                        )
                        if (_runtimeState.value.running) {
                            getSystemService(NotificationManager::class.java)?.notify(
                                NOTIFICATION_ID,
                                buildNotification("已解绑家庭 · 等待扫码配对")
                            )
                        }
                    }
                }
            }

            ACTION_START_TUNNEL -> {
                val token = intent.getStringExtra(EXTRA_TUNNEL_TOKEN) ?: ""
                val domain = intent.getStringExtra(EXTRA_TUNNEL_DOMAIN) ?: ""
                if (!_runtimeState.value.running) {
                    startForeground(NOTIFICATION_ID, buildNotification("正在启动家庭服务与专属隧道..."))
                }
                serviceScope.launch {
                    if (!_runtimeState.value.running) {
                        startServerSuspend(_runtimeState.value.port, _runtimeState.value.familyName)
                    }
                    db.configDao().setValue(ServerConfigEntity(KEY_TUNNEL_DOMAIN, domain.trim()))
                    db.configDao().setValue(ServerConfigEntity(KEY_TUNNEL_TOKEN, token.trim()))
                    _runtimeState.value = _runtimeState.value.copy(
                        savedTunnelDomain = domain.trim(),
                        savedTunnelToken = token.trim()
                    )
                    tunnelManager.start(
                        tunnelToken = token,
                        customDomain = domain,
                        kind = TunnelKind.DEDICATED
                    )
                }
            }

            ACTION_STOP_TUNNEL -> {
                tunnelManager.stop()
                if (_runtimeState.value.running) {
                    getSystemService(NotificationManager::class.java)?.notify(
                        NOTIFICATION_ID,
                        buildNotification("本地服务运行中 · 隧道已关闭")
                    )
                }
            }

            ACTION_STOP -> {
                stopServer()
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun startServer(port: Int, familyName: String) {
        serviceScope.launch {
            startServerSuspend(port, familyName)
        }
    }

    private suspend fun startServerSuspend(port: Int, familyName: String) {
        runCatching {
            acquireLocks()
            val configDao = db.configDao()
            configDao.setValue(ServerConfigEntity(KtorChatEngine.KEY_FAMILY_NAME, familyName))
            configDao.setValue(ServerConfigEntity(KEY_SAVED_PORT, port.toString()))
            chatEngine.start(port)
            val savedDomain = configDao.getValue(KEY_TUNNEL_DOMAIN) ?: ""
            val savedToken = configDao.getValue(KEY_TUNNEL_TOKEN) ?: ""
            val savedFamilyId = configDao.getValue(KtorChatEngine.KEY_FAMILY_ID) ?: ""
            val savedAdmin = configDao.getValue(KtorChatEngine.KEY_AUTHORIZED_ADMIN) ?: ""
            val isPaired = configDao.getValue(KtorChatEngine.KEY_PAIRED) == "true"
            val registrationLocked = configDao.getValue(KtorChatEngine.KEY_REGISTRATION_LOCKED) == "true"

            _runtimeState.value = _runtimeState.value.copy(
                running = true,
                port = port,
                localIp = "127.0.0.1",
                familyName = familyName,
                paired = isPaired,
                registrationLocked = registrationLocked,
                boundFamilyId = savedFamilyId,
                authorizedAdminAccount = savedAdmin,
                savedTunnelDomain = savedDomain,
                savedTunnelToken = savedToken,
                onlineCount = chatEngine.onlineMemberIds.value.size,
                error = null
            )

            // If a dedicated family tunnel token was previously pasted & saved, auto-resume it.
            if (savedToken.isNotBlank() && !tunnelManager.state.value.running) {
                tunnelManager.start(
                    tunnelToken = savedToken,
                    customDomain = savedDomain,
                    kind = TunnelKind.DEDICATED
                )
            }

            val manager = getSystemService(NotificationManager::class.java)
            manager.notify(
                NOTIFICATION_ID,
                buildNotification(
                    if (savedDomain.isNotBlank()) "隧道运行中 · $savedDomain"
                    else "本地服务运行中 · 127.0.0.1:$port"
                )
            )
        }.onFailure { err ->
            _runtimeState.value = _runtimeState.value.copy(
                running = false,
                error = err.message ?: "服务端启动失败"
            )
        }
    }

    private suspend fun resetFamilyDataLocked() {
        chatEngine.kickAll()
        db.messageDao().deleteAll()
        db.extractedFormDao().deleteAll()
        db.roomDao().deleteAll()
        db.authorizedPhoneDao().deleteAll()
        db.memberDao().deleteAll()
        db.configDao().setValue(
            ServerConfigEntity(KtorChatEngine.KEY_SERVER_SECRET, AuthSecurity.generateServerSecret())
        )
        db.configDao().setValue(
            ServerConfigEntity(KtorChatEngine.KEY_REGISTRATION_LOCKED, "false")
        )
        chatEngine.ensureDefaults()
    }

    private suspend fun applyPastedProvision(payload: BackendProvisionPayload) {
        provisionMutex.withLock {
            val cleanToken = payload.tunnelToken.trim()
            if (cleanToken.isBlank()) {
                _runtimeState.value = _runtimeState.value.copy(error = "隧道 Token 不能为空")
                return
            }

            val configDao = db.configDao()
            val cleanDomain = payload.tunnelDomain.trim()
            val cleanAdmin = payload.authorizedAccount.trim()
            val cleanFamilyId = payload.familyId.trim().ifBlank {
                if (cleanDomain.isNotBlank()) {
                    "FAM-${cleanDomain.removePrefix("https://").removePrefix("http://").substringBefore('.').uppercase()}"
                } else {
                    ""
                }
            }

            val previousFamilyId = configDao.getValue(KtorChatEngine.KEY_FAMILY_ID).orEmpty()
            val previousAdmin = configDao.getValue(KtorChatEngine.KEY_AUTHORIZED_ADMIN).orEmpty()
            val familyChanged = (previousFamilyId.isNotBlank() && cleanFamilyId.isNotBlank() &&
                !previousFamilyId.equals(cleanFamilyId, ignoreCase = true)) ||
                (previousAdmin.isNotBlank() && cleanAdmin.isNotBlank() &&
                    HearthProtocol.normalizePhone(previousAdmin) != HearthProtocol.normalizePhone(cleanAdmin))
            if (familyChanged) {
                resetFamilyDataLocked()
            }

            configDao.setValue(ServerConfigEntity(KtorChatEngine.KEY_PAIRED, "true"))
            configDao.setValue(ServerConfigEntity(KtorChatEngine.KEY_FAMILY_ID, cleanFamilyId))
            configDao.setValue(ServerConfigEntity(KtorChatEngine.KEY_AUTHORIZED_ADMIN, cleanAdmin))
            configDao.setValue(ServerConfigEntity(KEY_TUNNEL_DOMAIN, cleanDomain))
            configDao.setValue(ServerConfigEntity(KEY_TUNNEL_TOKEN, cleanToken))
            if (cleanAdmin.isNotBlank()) {
                val adminKey = HearthProtocol.normalizePhone(cleanAdmin).ifBlank { cleanAdmin }
                db.memberDao().setOnlyAdminByAccount(adminKey)
                val existingAdmin = db.memberDao().findByPhone(adminKey)
                if (HearthProtocol.normalizePhone(cleanAdmin).length >= 5) {
                    db.authorizedPhoneDao().insert(
                        AuthorizedPhoneEntity(
                            phone = HearthProtocol.normalizePhone(cleanAdmin),
                            note = "管理员（家庭创建者）",
                            createdAt = System.currentTimeMillis(),
                            usedByMemberId = existingAdmin?.id,
                            usedByDisplayName = existingAdmin?.displayName
                        )
                    )
                }
            }

            val wasRunning = _runtimeState.value.running
            val effectiveLocked = if (familyChanged) false else _runtimeState.value.registrationLocked
            _runtimeState.value = _runtimeState.value.copy(
                paired = true,
                registrationLocked = effectiveLocked,
                boundFamilyId = cleanFamilyId,
                authorizedAdminAccount = cleanAdmin,
                savedTunnelDomain = cleanDomain,
                savedTunnelToken = cleanToken,
                error = null
            )

            if (wasRunning) {
                tunnelManager.start(
                    tunnelToken = cleanToken,
                    customDomain = cleanDomain,
                    kind = TunnelKind.DEDICATED
                )
            } else {
                startServerSuspend(_runtimeState.value.port, _runtimeState.value.familyName)
            }

            val manager = getSystemService(NotificationManager::class.java)
            val statusLabel = buildString {
                if (cleanFamilyId.isNotBlank()) append("家庭 $cleanFamilyId ")
                append("隧道已激活")
                if (cleanAdmin.isNotBlank()) append(" · AI 管理员: $cleanAdmin")
            }
            manager.notify(NOTIFICATION_ID, buildNotification(statusLabel))
        }
    }

    private fun stopServer() {
        tunnelManager.stop()
        chatEngine.stop()
        releaseLocks()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        _runtimeState.value = _runtimeState.value.copy(running = false, onlineCount = 0)
    }

    private fun acquireLocks() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (wakeLock == null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HearthChat::ServerWakeLock")
                .apply { acquire() }
        }
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        if (wifiLock == null) {
            @Suppress("DEPRECATION")
            wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "HearthChat::WifiLock")
                .apply { acquire() }
        }
    }

    private fun releaseLocks() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        wifiLock?.let { if (it.isHeld) it.release() }
        wifiLock = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "家庭私密聊天服务端",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(content: String): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("HearthChat 家庭服务端")
            .setContentText(content)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        stopServer()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "hearth_server_channel"
        private const val NOTIFICATION_ID = 1001
        private const val KEY_SAVED_PORT = "saved_port"
        private const val KEY_TUNNEL_DOMAIN = "tunnel_domain"
        private const val KEY_TUNNEL_TOKEN = "tunnel_token"

        const val ACTION_START = "com.familychat.server.START"
        const val ACTION_STOP = "com.familychat.server.STOP"
        const val ACTION_TOGGLE_REGISTRATION_LOCK = "com.familychat.server.TOGGLE_REGISTRATION_LOCK"
        const val ACTION_REMOVE_MEMBER = "com.familychat.server.REMOVE_MEMBER"
        const val ACTION_RESET_MEMBER_PIN = "com.familychat.server.RESET_MEMBER_PIN"
        const val ACTION_APPLY_TOKEN_CONFIG = "com.familychat.server.APPLY_TOKEN_CONFIG"
        const val ACTION_RESET_PAIRING = "com.familychat.server.RESET_PAIRING"
        const val ACTION_START_TUNNEL = "com.familychat.server.START_TUNNEL"
        const val ACTION_STOP_TUNNEL = "com.familychat.server.STOP_TUNNEL"
        const val ACTION_AUTHORIZE_PHONE = "com.familychat.server.AUTHORIZE_PHONE"
        const val ACTION_REVOKE_PHONE = "com.familychat.server.REVOKE_PHONE"
        const val EXTRA_PORT = "extra_port"
        const val EXTRA_FAMILY_NAME = "extra_family_name"
        const val EXTRA_MEMBER_ID = "extra_member_id"
        const val EXTRA_NEW_PIN = "extra_new_pin"
        const val EXTRA_PHONE = "extra_phone"
        const val EXTRA_PHONE_NOTE = "extra_phone_note"
        const val EXTRA_REGISTRATION_LOCKED = "extra_registration_locked"
        const val EXTRA_FAMILY_ID = "extra_family_id"
        const val EXTRA_ADMIN_ACCOUNT = "extra_admin_account"
        const val EXTRA_TUNNEL_TOKEN = "extra_tunnel_token"
        const val EXTRA_TUNNEL_DOMAIN = "extra_tunnel_domain"

        private val _runtimeState = MutableStateFlow(ServerRuntimeState())
        val runtimeState: StateFlow<ServerRuntimeState> = _runtimeState.asStateFlow()
    }
}
