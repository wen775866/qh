package com.familychat.server.ai

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.familychat.server.data.ExtractedFormEntity
import com.familychat.server.data.ServerConfigEntity
import com.familychat.server.data.ServerDatabase
import com.familychat.server.security.AuthSecurity
import com.familychat.shared.CryptoBox
import com.familychat.shared.HearthProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.UUID

data class AdminAiUiState(
    val totalRamGb: Int = 4,
    val availRamGb: Int = 2,
    val recommendedTier: DeviceRamTier = DeviceRamTier.LOW,
    val useCnMirror: Boolean = true,
    val aiUnlocked: Boolean = false,
    val unlockedAccount: String = "",
    val loadedModelId: String? = null,
    val activeModelName: String = "离线 OCR + 本地结构化解析",
    val processing: Boolean = false,
    val statusMessage: String? = null,
    val inputText: String = "",
    val formType: String = "BILL"
)

data class ConsoleAuthState(
    val loaded: Boolean = false,
    val configured: Boolean = false,
    val unlocked: Boolean = false,
    val username: String = "",
    val error: String? = null
)

class ServerAdminViewModel(application: Application) : AndroidViewModel(application) {
    private val db = ServerDatabase.getInstance(application)
    val downloadManager = ModelDownloadManager(application, viewModelScope)
    private val aiEngine = OfflineAiEngine(application)

    private val _consoleAuth = MutableStateFlow(ConsoleAuthState())
    val consoleAuth: StateFlow<ConsoleAuthState> = _consoleAuth.asStateFlow()

    private val _aiState = MutableStateFlow(initRamState())
    val aiState: StateFlow<AdminAiUiState> = _aiState.asStateFlow()

    val downloadState: StateFlow<ModelDownloadState> = downloadManager.downloadState
    val downloadedFiles: StateFlow<Map<String, File>> = downloadManager.downloadedFiles

    private var consoleLoginFailures = 0
    private var consoleLoginCooldownUntil = 0L

    init {
        loadConsoleAdmin()
    }

    private fun loadConsoleAdmin() {
        viewModelScope.launch {
            val configDao = db.configDao()
            val savedUser = configDao.getValue(KEY_CONSOLE_ADMIN_USER).orEmpty()
            val savedHash = configDao.getValue(KEY_CONSOLE_ADMIN_HASH).orEmpty()
            val configured = savedUser.isNotBlank() && savedHash.isNotBlank()
            _consoleAuth.value = ConsoleAuthState(
                loaded = true,
                configured = configured,
                unlocked = false,
                username = savedUser
            )
        }
    }

    fun setupConsoleAdmin(username: String, password: String, confirmPassword: String) {
        val cleanUser = username.trim()
        if (cleanUser.length < 2) {
            _consoleAuth.update { it.copy(error = "管理员用户名至少需要 2 个字符") }
            return
        }
        if (password.length < 4) {
            _consoleAuth.update { it.copy(error = "管理员密码至少需要 4 位（建议 6 位以上）") }
            return
        }
        if (password != confirmPassword) {
            _consoleAuth.update { it.copy(error = "两次输入的密码不一致") }
            return
        }
        viewModelScope.launch {
            val configDao = db.configDao()
            val existingHash = configDao.getValue(KEY_CONSOLE_ADMIN_HASH).orEmpty()
            val existingUser = configDao.getValue(KEY_CONSOLE_ADMIN_USER).orEmpty()
            if (existingHash.isNotBlank() && existingUser.isNotBlank()) {
                _consoleAuth.value = ConsoleAuthState(
                    loaded = true,
                    configured = true,
                    unlocked = false,
                    username = existingUser,
                    error = "本机已设置管理员账号「$existingUser」，请直接登录"
                )
                return@launch
            }
            val salt = AuthSecurity.generateSalt()
            val hash = withContext(Dispatchers.Default) {
                AuthSecurity.hashPin(password, salt)
            }
            configDao.setValue(ServerConfigEntity(KEY_CONSOLE_ADMIN_USER, cleanUser))
            configDao.setValue(ServerConfigEntity(KEY_CONSOLE_ADMIN_SALT, salt))
            configDao.setValue(ServerConfigEntity(KEY_CONSOLE_ADMIN_HASH, hash))
            _consoleAuth.value = ConsoleAuthState(
                loaded = true,
                configured = true,
                unlocked = true,
                username = cleanUser,
                error = null
            )
        }
    }

    fun loginConsoleAdmin(username: String, password: String) {
        val now = System.currentTimeMillis()
        if (now < consoleLoginCooldownUntil) {
            _consoleAuth.update { it.copy(error = "密码错误次数过多，请 1 分钟后再试") }
            return
        }
        val cleanUser = username.trim()
        if (cleanUser.isBlank() || password.isBlank()) {
            _consoleAuth.update { it.copy(error = "请输入管理员用户名与密码") }
            return
        }
        viewModelScope.launch {
            val configDao = db.configDao()
            val savedUser = configDao.getValue(KEY_CONSOLE_ADMIN_USER).orEmpty()
            val savedSalt = configDao.getValue(KEY_CONSOLE_ADMIN_SALT).orEmpty()
            val savedHash = configDao.getValue(KEY_CONSOLE_ADMIN_HASH).orEmpty()
            if (savedUser.isBlank() || savedHash.isBlank()) {
                _consoleAuth.value = ConsoleAuthState(loaded = true, configured = false, unlocked = false)
                return@launch
            }
            val matched = withContext(Dispatchers.Default) {
                cleanUser.equals(savedUser, ignoreCase = true) &&
                    AuthSecurity.verifyPin(password, savedSalt, savedHash)
            }
            if (!matched) {
                consoleLoginFailures += 1
                if (consoleLoginFailures >= 5) {
                    consoleLoginCooldownUntil = System.currentTimeMillis() + 60_000L
                    consoleLoginFailures = 0
                }
                _consoleAuth.update { it.copy(error = "用户名或密码错误") }
                return@launch
            }
            consoleLoginFailures = 0
            _consoleAuth.value = ConsoleAuthState(
                loaded = true,
                configured = true,
                unlocked = true,
                username = savedUser,
                error = null
            )
        }
    }

    fun lockConsole() {
        _consoleAuth.update { it.copy(unlocked = false, error = null) }
    }

    private fun initRamState(): AdminAiUiState {
        val (total, avail) = ModelCatalog.detectDeviceRamGb(getApplication())
        return AdminAiUiState(
            totalRamGb = total,
            availRamGb = avail,
            recommendedTier = ModelCatalog.recommendedTier(total)
        )
    }

    fun unlockAiForAuthorizedAccount(
        expectedAdminAccount: String,
        enteredAccount: String,
        pin: String
    ) {
        val expected = expectedAdminAccount.trim()
        val entered = enteredAccount.trim()
        if (expected.isBlank()) {
            _aiState.update {
                it.copy(
                    aiUnlocked = false,
                    statusMessage = "尚未接收到管理端下发的授权账号，请先完成前端授权与后端配对"
                )
            }
            return
        }
        val normExpected = HearthProtocol.normalizePhone(expected)
        val normEntered = HearthProtocol.normalizePhone(entered)
        viewModelScope.launch {
            val expectedAdminMember = (if (normExpected.isNotBlank()) {
                db.memberDao().findByPhone(normExpected)
            } else null) ?: db.memberDao().findByPhoneOrName(expected) ?: db.memberDao().findAdmin()

            val member = (if (normEntered.isNotBlank()) {
                db.memberDao().findByPhone(normEntered)
            } else null) ?: db.memberDao().findByPhoneOrName(entered)

            val matchesExpected = entered.equals(expected, ignoreCase = true) ||
                (normExpected.isNotBlank() && normEntered.equals(normExpected, ignoreCase = true)) ||
                (expectedAdminMember != null && member != null && expectedAdminMember.id == member.id)

            if (!matchesExpected) {
                _aiState.update {
                    it.copy(
                        aiUnlocked = false,
                        statusMessage = "账号与管理端下发的 AI 管理员 ($expected) 不匹配，拒绝访问"
                    )
                }
                return@launch
            }
            if (member == null) {
                _aiState.update {
                    it.copy(
                        aiUnlocked = false,
                        statusMessage = "管理员账号「$expected」尚未在客户端注册设定昵称与 PIN 码，请先在前端激活后再解锁"
                    )
                }
                return@launch
            }
            if (pin.isBlank() || !AuthSecurity.verifyPin(pin, member.salt, member.pinHash)) {
                _aiState.update {
                    it.copy(aiUnlocked = false, statusMessage = "管理员 PIN 码验证失败")
                }
                return@launch
            }
            _aiState.update {
                it.copy(
                    aiUnlocked = true,
                    unlockedAccount = expected,
                    statusMessage = "已验证 AI 管理员身份：${member.displayName}（$expected）"
                )
            }
        }
    }

    fun lockAi() {
        _aiState.update {
            it.copy(aiUnlocked = false, unlockedAccount = "", statusMessage = "已锁定离线 AI 控制台")
        }
    }

    fun setUseCnMirror(enabled: Boolean) {
        _aiState.update { it.copy(useCnMirror = enabled) }
    }

    fun setFormType(type: String) {
        _aiState.update { it.copy(formType = type) }
    }

    fun setInputText(text: String) {
        _aiState.update { it.copy(inputText = text) }
    }

    fun downloadModel(spec: OfflineModelSpec) {
        downloadManager.startDownload(spec, useCnMirror = _aiState.value.useCnMirror)
    }

    fun cancelDownload() {
        downloadManager.cancelDownload()
    }

    fun toggleLoadModel(modelId: String, displayName: String, file: File) {
        if (_aiState.value.loadedModelId == modelId) {
            aiEngine.unloadModel()
            _aiState.update {
                it.copy(
                    loadedModelId = null,
                    activeModelName = "离线 OCR + 本地结构化解析",
                    statusMessage = "已卸载模型并释放内存"
                )
            }
            return
        }
        viewModelScope.launch {
            _aiState.update { it.copy(processing = true, statusMessage = "正在加载 $displayName...") }
            aiEngine.loadModel(file).onSuccess {
                _aiState.update {
                    it.copy(
                        processing = false,
                        loadedModelId = modelId,
                        activeModelName = displayName,
                        statusMessage = "已加载 $displayName"
                    )
                }
            }.onFailure { err ->
                _aiState.update {
                    it.copy(processing = false, statusMessage = "模型加载失败: ${err.message}")
                }
            }
        }
    }

    fun deleteModel(modelId: String) {
        if (_aiState.value.loadedModelId == modelId) {
            aiEngine.unloadModel()
            _aiState.update {
                it.copy(loadedModelId = null, activeModelName = "离线 OCR + 本地结构化解析")
            }
        }
        downloadManager.deleteModel(modelId)
    }

    fun importLocalModel(uri: Uri) {
        viewModelScope.launch {
            _aiState.update { it.copy(processing = true, statusMessage = "正在导入本地离线模型...") }
            downloadManager.importLocalModel(uri).onSuccess { file ->
                aiEngine.loadModel(file).onSuccess {
                    _aiState.update {
                        it.copy(
                            processing = false,
                            loadedModelId = "custom-local",
                            activeModelName = "本地导入模型 (${file.name})",
                            statusMessage = "已加载本地导入模型"
                        )
                    }
                }.onFailure { err ->
                    _aiState.update {
                        it.copy(processing = false, statusMessage = "模型加载失败: ${err.message}")
                    }
                }
            }.onFailure { err ->
                _aiState.update {
                    it.copy(processing = false, statusMessage = "导入失败: ${err.message}")
                }
            }
        }
    }

    fun recognizeImage(uri: Uri) {
        viewModelScope.launch {
            _aiState.update { it.copy(processing = true, statusMessage = "正在离线 OCR 识别图片/账单...") }
            aiEngine.recognizeImageOffline(uri).onSuccess { text ->
                _aiState.update {
                    it.copy(
                        processing = false,
                        inputText = text,
                        statusMessage = "已离线识别文字 (${text.length} 字)，请点击整理成结构化表单"
                    )
                }
            }.onFailure { err ->
                _aiState.update {
                    it.copy(processing = false, statusMessage = "图片 OCR 失败: ${err.message}")
                }
            }
        }
    }

    private var decryptFailures = 0
    private var decryptCooldownUntil = 0L

    fun decryptAndImportRoomMessages(roomId: String, familyPassphrase: String) {
        val now = System.currentTimeMillis()
        if (now < decryptCooldownUntil) {
            _aiState.update { it.copy(statusMessage = "口令尝试过于频繁，请稍后再试") }
            return
        }
        if (familyPassphrase.isBlank()) {
            _aiState.update { it.copy(statusMessage = "请输入家庭共享加密口令以解密该频道记录") }
            return
        }
        viewModelScope.launch {
            _aiState.update { it.copy(processing = true, statusMessage = "正在本地解密房间聊天记录...") }
            val recent = db.messageDao().getRecentByRoom(roomId, limit = 50).asReversed()
            if (recent.isEmpty()) {
                _aiState.update { it.copy(processing = false, statusMessage = "该频道暂无聊天记录") }
                return@launch
            }
            val boundFamilyId = db.configDao().getValue("bound_family_id").orEmpty()
            val decryptedText = withContext(Dispatchers.Default) {
                val scopedKey = CryptoBox.deriveKey(familyPassphrase, boundFamilyId)
                val legacyKey = if (boundFamilyId.isNotBlank()) CryptoBox.deriveLegacyKey(familyPassphrase) else null
                recent.mapNotNull { msg ->
                    val plain = CryptoBox.decrypt(msg.ciphertext, msg.iv, scopedKey).getOrNull()
                        ?: legacyKey?.let { CryptoBox.decrypt(msg.ciphertext, msg.iv, it).getOrNull() }
                    plain?.let { "${msg.senderName}: $it" }
                }.joinToString("\n")
            }
            if (decryptedText.isBlank()) {
                decryptFailures += 1
                if (decryptFailures >= 5) {
                    decryptCooldownUntil = System.currentTimeMillis() + 60_000L
                    decryptFailures = 0
                }
                _aiState.update {
                    it.copy(processing = false, statusMessage = "口令不匹配，无法解密消息")
                }
            } else {
                decryptFailures = 0
                _aiState.update {
                    it.copy(
                        processing = false,
                        formType = "CHAT_SUMMARY",
                        inputText = decryptedText,
                        statusMessage = "已解密导入 ${recent.size} 条最新聊天记录（口令仅在内存中使用）"
                    )
                }
            }
        }
    }

    fun extractForm() {
        val current = _aiState.value
        if (current.inputText.isBlank()) return
        viewModelScope.launch {
            _aiState.update { it.copy(processing = true, statusMessage = "正在离线整理结构化表单...") }
            val result = aiEngine.extractStructuredForm(
                rawInputText = current.inputText,
                formTypeHint = current.formType,
                modelDisplayName = current.activeModelName
            )
            db.extractedFormDao().insert(
                ExtractedFormEntity(
                    id = UUID.randomUUID().toString(),
                    formType = result.formType,
                    title = result.title,
                    rowsJson = aiEngine.rowsToJson(result.rows),
                    csvContent = result.csvContent,
                    sourceSnippet = current.inputText.take(80),
                    modelUsed = result.modelUsed,
                    createdAt = System.currentTimeMillis()
                )
            )
            _aiState.update {
                it.copy(
                    processing = false,
                    statusMessage = "已生成 ${result.title}（共 ${result.rows.size} 行记录）"
                )
            }
        }
    }

    fun deleteForm(id: String) {
        viewModelScope.launch {
            db.extractedFormDao().deleteById(id)
        }
    }

    fun exportCsvToUri(uri: Uri, csvContent: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { stream ->
                    // Write UTF-8 BOM so Excel opens Chinese CSV without garbled characters
                    stream.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                    OutputStreamWriter(stream, StandardCharsets.UTF_8).use { writer ->
                        writer.write(csvContent)
                    }
                }
            }.onSuccess {
                _aiState.update { it.copy(statusMessage = "已导出 Excel 兼容 CSV 文件") }
            }.onFailure { err ->
                _aiState.update { it.copy(statusMessage = "导出失败: ${err.message}") }
            }
        }
    }

    override fun onCleared() {
        downloadManager.cancelDownload()
        aiEngine.close()
        super.onCleared()
    }

    companion object {
        private const val KEY_CONSOLE_ADMIN_USER = "console_admin_username"
        private const val KEY_CONSOLE_ADMIN_HASH = "console_admin_password_hash"
        private const val KEY_CONSOLE_ADMIN_SALT = "console_admin_password_salt"
    }
}
