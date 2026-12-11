package com.familychat.server

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.familychat.server.ai.ConsoleAuthState
import com.familychat.server.ai.ModelCatalog
import com.familychat.server.ai.OfflineModelSpec
import com.familychat.server.ai.ServerAdminViewModel
import com.familychat.server.data.AuthorizedPhoneEntity
import com.familychat.server.data.ExtractedFormEntity
import com.familychat.server.data.MemberEntity
import com.familychat.server.data.RoomEntity
import com.familychat.server.data.ServerDatabase
import com.familychat.server.service.HearthServerService
import com.familychat.server.service.ServerRuntimeState
import com.familychat.shared.HearthProtocol
import com.familychat.shared.PairingBundleCodec
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

private val ServerColorScheme = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCCFBF1),
    onPrimaryContainer = Color(0xFF134E4A),
    background = Color(0xFFF8FAFC),
    surface = Color.White,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurface = Color(0xFF0F172A),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFE2E8F0)
)

class ServerActivity : ComponentActivity() {
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val db = ServerDatabase.getInstance(this)
        setContent {
            MaterialTheme(colorScheme = ServerColorScheme) {
                val adminVm: ServerAdminViewModel = viewModel()
                val consoleAuth by adminVm.consoleAuth.collectAsState()
                val runtime by HearthServerService.runtimeState.collectAsState()
                val members by db.memberDao().observeAll().collectAsState(initial = emptyList())
                val authorizedPhones by db.authorizedPhoneDao().observeAll().collectAsState(initial = emptyList())
                val rooms by db.roomDao().observeAll().collectAsState(initial = emptyList())
                val messageCount by db.messageDao().observeTotalCount().collectAsState(initial = 0)
                val forms by db.extractedFormDao().observeAll().collectAsState(initial = emptyList())

                if (!consoleAuth.loaded) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (!consoleAuth.unlocked) {
                    ConsoleAuthGateScreen(
                        state = consoleAuth,
                        onSetup = adminVm::setupConsoleAdmin,
                        onLogin = adminVm::loginConsoleAdmin
                    )
                } else {
                    ServerAdminRoot(
                        runtime = runtime,
                        members = members,
                        authorizedPhones = authorizedPhones,
                        rooms = rooms,
                        messageCount = messageCount,
                        forms = forms,
                        adminVm = adminVm,
                        consoleUsername = consoleAuth.username,
                        onLockConsole = adminVm::lockConsole,
                    onStartServer = { port, familyName ->
                        val intent = Intent(this, HearthServerService::class.java).apply {
                            action = HearthServerService.ACTION_START
                            putExtra(HearthServerService.EXTRA_PORT, port)
                            putExtra(HearthServerService.EXTRA_FAMILY_NAME, familyName)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            startForegroundService(intent)
                        } else {
                            startService(intent)
                        }
                    },
                    onStopServer = {
                        startService(
                            Intent(this, HearthServerService::class.java).apply {
                                action = HearthServerService.ACTION_STOP
                            }
                        )
                    },
                    onAuthorizePhone = { phone, note ->
                        startService(
                            Intent(this, HearthServerService::class.java).apply {
                                action = HearthServerService.ACTION_AUTHORIZE_PHONE
                                putExtra(HearthServerService.EXTRA_PHONE, phone)
                                putExtra(HearthServerService.EXTRA_PHONE_NOTE, note)
                            }
                        )
                    },
                    onRevokeAuthorizedPhone = { phone ->
                        startService(
                            Intent(this, HearthServerService::class.java).apply {
                                action = HearthServerService.ACTION_REVOKE_PHONE
                                putExtra(HearthServerService.EXTRA_PHONE, phone)
                            }
                        )
                    },
                    onToggleRegistrationLock = { locked ->
                        startService(
                            Intent(this, HearthServerService::class.java).apply {
                                action = HearthServerService.ACTION_TOGGLE_REGISTRATION_LOCK
                                putExtra(HearthServerService.EXTRA_REGISTRATION_LOCKED, locked)
                            }
                        )
                    },
                    onRemoveMember = { memberId ->
                        startService(
                            Intent(this, HearthServerService::class.java).apply {
                                action = HearthServerService.ACTION_REMOVE_MEMBER
                                putExtra(HearthServerService.EXTRA_MEMBER_ID, memberId)
                            }
                        )
                    },
                    onResetMemberPin = { memberId, newPin ->
                        startService(
                            Intent(this, HearthServerService::class.java).apply {
                                action = HearthServerService.ACTION_RESET_MEMBER_PIN
                                putExtra(HearthServerService.EXTRA_MEMBER_ID, memberId)
                                putExtra(HearthServerService.EXTRA_NEW_PIN, newPin)
                            }
                        )
                    },
                    onStartTunnel = { token, domain ->
                        startService(
                            Intent(this, HearthServerService::class.java).apply {
                                action = HearthServerService.ACTION_START_TUNNEL
                                putExtra(HearthServerService.EXTRA_TUNNEL_TOKEN, token)
                                putExtra(HearthServerService.EXTRA_TUNNEL_DOMAIN, domain)
                            }
                        )
                    },
                    onStopTunnel = {
                        startService(
                            Intent(this, HearthServerService::class.java).apply {
                                action = HearthServerService.ACTION_STOP_TUNNEL
                            }
                        )
                    },
                    onApplyTokenConfig = { rawTokenOrBundle, domain, familyId, adminAccount ->
                        val intent = Intent(this, HearthServerService::class.java).apply {
                            action = HearthServerService.ACTION_APPLY_TOKEN_CONFIG
                            putExtra(HearthServerService.EXTRA_TUNNEL_TOKEN, rawTokenOrBundle)
                            putExtra(HearthServerService.EXTRA_TUNNEL_DOMAIN, domain)
                            putExtra(HearthServerService.EXTRA_FAMILY_ID, familyId)
                            putExtra(HearthServerService.EXTRA_ADMIN_ACCOUNT, adminAccount)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            startForegroundService(intent)
                        } else {
                            startService(intent)
                        }
                    },
                    onResetPairing = {
                        startService(
                            Intent(this, HearthServerService::class.java).apply {
                                action = HearthServerService.ACTION_RESET_PAIRING
                            }
                        )
                    }
                )
                }
            }
        }
    }
}

@Composable
private fun ConsoleAuthGateScreen(
    state: ConsoleAuthState,
    onSetup: (String, String, String) -> Unit,
    onLogin: (String, String) -> Unit
) {
    var username by remember(state.username, state.configured) {
        mutableStateOf(state.username)
    }
    var password by remember(state.configured) { mutableStateOf("") }
    var confirmPassword by remember(state.configured) { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OutlinedCard(
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Column {
                        Text(
                            text = if (state.configured) "服务端管理员登录" else "首次安装 · 设置管理员账号",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (state.configured) {
                                "验证本机服务端控制台管理员用户名与密码"
                            } else {
                                "设置完成后即可进入服务端控制台并扫描前端二维码"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("管理员用户名") },
                    placeholder = { Text("例如：admin 或 爸爸") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(if (state.configured) "管理员密码" else "设置管理员密码（至少 4 位）") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!state.configured) {
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text("确认管理员密码") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                state.error?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Button(
                    onClick = {
                        if (state.configured) {
                            onLogin(username, password)
                        } else {
                            onSetup(username, password, confirmPassword)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(if (state.configured) "登录进入后端界面" else "保存并进入后端界面")
                }

                Text(
                    text = "安全说明：管理员密码采用随机盐 PBKDF2-HMAC-SHA256 哈希保存于本机私有数据库，不上传任何服务器。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServerAdminRoot(
    runtime: ServerRuntimeState,
    members: List<MemberEntity>,
    authorizedPhones: List<AuthorizedPhoneEntity>,
    rooms: List<RoomEntity>,
    messageCount: Int,
    forms: List<ExtractedFormEntity>,
    adminVm: ServerAdminViewModel,
    consoleUsername: String,
    onLockConsole: () -> Unit,
    onStartServer: (Int, String) -> Unit,
    onStopServer: () -> Unit,
    onAuthorizePhone: (String, String) -> Unit,
    onRevokeAuthorizedPhone: (String) -> Unit,
    onToggleRegistrationLock: (Boolean) -> Unit,
    onRemoveMember: (String) -> Unit,
    onResetMemberPin: (String, String) -> Unit,
    onStartTunnel: (String, String) -> Unit,
    onStopTunnel: () -> Unit,
    onApplyTokenConfig: (String, String, String, String) -> Unit,
    onResetPairing: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var scanFeedback by remember { mutableStateOf<String?>(null) }
    var scanError by remember { mutableStateOf<String?>(null) }

    val qrScannerLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val contents = result.contents?.trim().orEmpty()
        if (contents.isBlank()) {
            return@rememberLauncherForActivityResult
        }
        val decoded = PairingBundleCodec.decode(contents)
        if (decoded == null || decoded.tunnelToken.isBlank()) {
            scanError = "未能从二维码中解析出有效的 Cloudflare 隧道 Token，请确认扫描的是前端授权配对二维码。"
            scanFeedback = null
        } else {
            scanError = null
            onApplyTokenConfig(
                decoded.tunnelToken,
                decoded.tunnelDomain,
                decoded.familyId,
                decoded.authorizedAccount
            )
            selectedTab = 1
            scanFeedback = buildString {
                append("扫码成功！")
                if (decoded.tunnelDomain.isNotBlank()) {
                    append("域名 ${decoded.tunnelDomain} 已填入，")
                }
                append("正在自动启动本地服务与 Cloudflare 隧道。")
            }
        }
    }

    fun launchFrontendQrScanner() {
        val options = ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt("请对准前端 App 生成的隧道配对二维码")
            setBeepEnabled(true)
            setOrientationLocked(false)
        }
        qrScannerLauncher.launch(options)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                title = {
                    Column {
                        Text(
                            "HearthChat 家庭服务端",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = buildString {
                                if (consoleUsername.isNotBlank()) append("管理员:$consoleUsername · ")
                                append(if (runtime.running) "Ktor:${runtime.port} 运行中" else "服务待机")
                                if (runtime.tunnel.connected) {
                                    append(" · 隧道已打通")
                                } else if (runtime.tunnel.running) {
                                    append(" · 隧道连接中")
                                }
                                if (runtime.paired && runtime.boundFamilyId.isNotBlank()) {
                                    append(" · 家庭 ${runtime.boundFamilyId}")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onLockConsole) {
                        Icon(Icons.Default.Lock, contentDescription = "锁定控制台")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text("服务与成员") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Cloud, contentDescription = null) },
                    label = { Text("隧道与配对") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                    label = { Text("离线 AI 表单") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> ServerStatusTab(
                    runtime = runtime,
                    members = members,
                    authorizedPhones = authorizedPhones,
                    rooms = rooms,
                    messageCount = messageCount,
                    onScanFrontendQr = ::launchFrontendQrScanner,
                    scanFeedback = scanFeedback,
                    scanError = scanError,
                    onStart = onStartServer,
                    onStop = onStopServer,
                    onAuthorizePhone = onAuthorizePhone,
                    onRevokeAuthorizedPhone = onRevokeAuthorizedPhone,
                    onToggleRegistrationLock = onToggleRegistrationLock,
                    onRemoveMember = onRemoveMember,
                    onResetMemberPin = onResetMemberPin
                )

                1 -> CloudflareTunnelTab(
                    runtime = runtime,
                    onScanFrontendQr = ::launchFrontendQrScanner,
                    scanFeedback = scanFeedback,
                    scanError = scanError,
                    onStartTunnel = onStartTunnel,
                    onStopTunnel = onStopTunnel,
                    onApplyTokenConfig = onApplyTokenConfig,
                    onResetPairing = onResetPairing
                )

                2 -> AdminOfflineAiTab(
                    runtime = runtime,
                    rooms = rooms,
                    forms = forms,
                    adminVm = adminVm
                )
            }
        }
    }
}

@Composable
private fun ServerStatusTab(
    runtime: ServerRuntimeState,
    members: List<MemberEntity>,
    authorizedPhones: List<AuthorizedPhoneEntity>,
    rooms: List<RoomEntity>,
    messageCount: Int,
    onScanFrontendQr: () -> Unit,
    scanFeedback: String?,
    scanError: String?,
    onStart: (Int, String) -> Unit,
    onStop: () -> Unit,
    onAuthorizePhone: (String, String) -> Unit,
    onRevokeAuthorizedPhone: (String) -> Unit,
    onToggleRegistrationLock: (Boolean) -> Unit,
    onRemoveMember: (String) -> Unit,
    onResetMemberPin: (String, String) -> Unit
) {
    var familyName by remember(runtime.familyName) { mutableStateOf(runtime.familyName) }
    var portInput by remember(runtime.port) { mutableStateOf(runtime.port.toString()) }
    var newPhoneInput by remember { mutableStateOf("") }
    var newPhoneNoteInput by remember { mutableStateOf("") }
    var resettingMember by remember { mutableStateOf<MemberEntity?>(null) }
    var deletingMember by remember { mutableStateOf<MemberEntity?>(null) }
    var newMemberPin by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (runtime.running) Color(0xFF0F172A) else MaterialTheme.colorScheme.surface,
                border = if (runtime.running) null else androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                val primaryText = if (runtime.running) Color.White else MaterialTheme.colorScheme.onSurface
                val mutedText = if (runtime.running) Color(0xFF94A3B8) else MaterialTheme.colorScheme.onSurfaceVariant

                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (runtime.running) {
                            when {
                                runtime.tunnel.running -> "服务端与专属隧道运行中 (HTTP/2)"
                                runtime.tunnel.reconnecting -> "服务端运行中 · 隧道正在第 ${runtime.tunnel.reconnectAttempt} 次自动重连"
                                else -> "本地回环服务运行中 · 等待扫码开启隧道"
                            }
                        } else {
                            "服务端未启动"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryText
                    )

                    runtime.tunnel.vpnWarning?.let { warning ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFEF3C7),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = warning,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF92400E),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (runtime.running) {
                        val endpoint = runtime.tunnel.publicUrl?.takeIf { it.isNotBlank() }
                            ?: "http://127.0.0.1:${runtime.port}（仅限本机隧道回源）"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (runtime.tunnel.publicUrl != null) "家庭专属公网地址" else "本地隧道回源地址",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = mutedText
                                )
                                Text(
                                    text = endpoint,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFF5EEAD4),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (runtime.tunnel.publicUrl != null) {
                                IconButton(onClick = { clipboard.setText(AnnotatedString(endpoint)) }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "复制公网地址", tint = Color.White)
                                }
                            }
                        }

                        HorizontalDivider(color = Color(0xFF1E293B))

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("入家安全校验", style = MaterialTheme.typography.labelSmall, color = mutedText)
                            Text(
                                text = "已启用「授权手机号白名单」· 已授权 ${authorizedPhones.size} 个（二维码泄露也无法陌生注册）",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF5EEAD4)
                            )
                        }

                        HorizontalDivider(color = Color(0xFF1E293B))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("新成员加入权限", style = MaterialTheme.typography.labelSmall, color = mutedText)
                                Text(
                                    text = if (runtime.registrationLocked) "已锁定名额 · 禁止所有新成员加入" else "仅限管理员预授权手机号扫码加入",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (runtime.registrationLocked) Color(0xFFFBBF24) else Color.White
                                )
                            }
                            Switch(
                                checked = runtime.registrationLocked,
                                onCheckedChange = onToggleRegistrationLock
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("注册成员 ${members.size}", style = MaterialTheme.typography.bodySmall, color = mutedText)
                        Text("在线 ${runtime.onlineCount}", style = MaterialTheme.typography.bodySmall, color = mutedText)
                        Text("频道 ${rooms.size}", style = MaterialTheme.typography.bodySmall, color = mutedText)
                        Text("密文 $messageCount", style = MaterialTheme.typography.bodySmall, color = mutedText)
                    }
                }
            }
        }

        item {
            val context = LocalContext.current
            val powerManager = remember(context) {
                context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            }
            var ignoringBattery by remember(context, runtime.running) {
                mutableStateOf(
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                        (powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true)
                )
            }
            OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("闲置手机后台常驻保护", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (ignoringBattery) {
                                    "已加入系统电池优化白名单，息屏与长时间后台运行更稳定。"
                                } else {
                                    "建议设为「不限制后台/忽略电池优化」，防止国产 ROM 息屏杀进程导致隧道断线。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (ignoringBattery) MaterialTheme.colorScheme.primary else Color(0xFFB45309)
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                                Uri.parse("package:${context.packageName}")
                                            )
                                        )
                                    }.onFailure {
                                        runCatching {
                                            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                        }
                                    }
                                    ignoringBattery = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
                                }
                            }
                        ) {
                            Text(if (ignoringBattery) "已放行" else "忽略电池优化")
                        }
                    }
                }
            }
        }

        item {
            OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (runtime.tunnel.running) "已通过扫码配对开启隧道" else "扫码连接前端并自动启动隧道",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (runtime.tunnel.running) {
                            "专属域名：${runtime.tunnel.publicUrl ?: runtime.savedTunnelDomain}，前端可直接连接。"
                        } else {
                            "打开前端 App 登录后生成的配对二维码，点击下方按钮扫一扫，即可自动填入隧道 Token 与域名并启动服务。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    scanFeedback?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    scanError?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        onClick = onScanFrontendQr,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (runtime.tunnel.running) "重新扫描前端配对二维码" else "扫描前端二维码并启动隧道")
                    }
                }
            }
        }

        item {
            OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("服务配置", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = familyName,
                        onValueChange = { familyName = it },
                        label = { Text("家庭名称") },
                        enabled = !runtime.running,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = portInput,
                        onValueChange = { portInput = it.filter(Char::isDigit) },
                        label = { Text("监听端口 (默认 ${HearthProtocol.DEFAULT_PORT})") },
                        enabled = !runtime.running,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = {
                                val parsedPort = portInput.toIntOrNull()?.coerceIn(1024, 65535)
                                    ?: HearthProtocol.DEFAULT_PORT
                                onStart(parsedPort, familyName.ifBlank { "温暖一家" })
                            },
                            enabled = !runtime.running,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("启动服务")
                        }
                        OutlinedButton(
                            onClick = onStop,
                            enabled = runtime.running,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("停止服务")
                        }
                    }
                }
            }
        }

        item {
            OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "入家授权手机号白名单 (${authorizedPhones.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "只有在此白名单中的手机号才能在扫描入家二维码后注册成为家庭成员，防止二维码泄露被陌生人扫码混入。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newPhoneInput,
                        onValueChange = { newPhoneInput = it },
                        label = { Text("授权家人手机号") },
                        placeholder = { Text("例如 13612345678") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPhoneNoteInput,
                        onValueChange = { newPhoneNoteInput = it },
                        label = { Text("成员备注（可选，如 妈妈）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val clean = HearthProtocol.normalizePhone(newPhoneInput)
                            if (clean.length >= 5) {
                                onAuthorizePhone(clean, newPhoneNoteInput.trim())
                                newPhoneInput = ""
                                newPhoneNoteInput = ""
                            }
                        },
                        enabled = HearthProtocol.normalizePhone(newPhoneInput).length >= 5,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("添加到入家授权白名单")
                    }

                    if (authorizedPhones.isEmpty()) {
                        Text(
                            text = "暂无额外授权手机号（管理员也可直接在前端「管理控制台」授权家人手机号并生成入家二维码）。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val normAdmin = HearthProtocol.normalizePhone(runtime.authorizedAdminAccount)
                        authorizedPhones.forEach { entry ->
                            val isAdminPhone = normAdmin.isNotBlank() &&
                                HearthProtocol.normalizePhone(entry.phone) == normAdmin
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isAdminPhone) "${entry.phone}（管理员）" else entry.phone,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val statusLabel = if (!entry.usedByDisplayName.isNullOrBlank()) {
                                        "已绑定昵称：${entry.usedByDisplayName}"
                                    } else {
                                        "待扫码注册加入"
                                    }
                                    val notePart = if (entry.note.isNotBlank()) "${entry.note} · " else ""
                                    Text(
                                        text = "$notePart$statusLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!isAdminPhone) {
                                    IconButton(onClick = { onRevokeAuthorizedPhone(entry.phone) }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "撤销手机号授权",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "已加入家人 (${members.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
        }

        items(members, key = { it.id }) { member ->
            OutlinedCard(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = member.displayName.take(1),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Column {
                            Text(member.displayName, fontWeight = FontWeight.Medium)
                            val normAdmin = HearthProtocol.normalizePhone(runtime.authorizedAdminAccount)
                            val isThisAdmin = member.isAdmin || (
                                normAdmin.isNotBlank() &&
                                    HearthProtocol.normalizePhone(member.phone).equals(normAdmin, ignoreCase = true)
                                )
                            val adminTag = if (isThisAdmin) " · 管理员" else ""
                            val phoneTag = if (member.phone.isNotBlank()) " · ${member.phone}" else ""
                            Text(
                                "${member.roleLabel}$adminTag$phoneTag",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row {
                        IconButton(onClick = {
                            resettingMember = member
                            newMemberPin = ""
                        }) {
                            Icon(
                                Icons.Default.LockReset,
                                contentDescription = "重置家人 PIN 码",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val normAdmin = HearthProtocol.normalizePhone(runtime.authorizedAdminAccount)
                        val isThisAdmin = member.isAdmin || (
                            normAdmin.isNotBlank() &&
                                HearthProtocol.normalizePhone(member.phone).equals(normAdmin, ignoreCase = true)
                            )
                        if (!isThisAdmin) {
                            IconButton(onClick = { deletingMember = member }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "移除家人",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    resettingMember?.let { target ->
        AlertDialog(
            onDismissRequest = { resettingMember = null },
            title = { Text("重置「${target.displayName}」的 PIN 码") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "设置新 PIN 码后，该账号之前的旧登录会话会立即失效。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newMemberPin,
                        onValueChange = { newMemberPin = it },
                        label = { Text("新 PIN 码（至少 4 位）") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newMemberPin.length >= 4) {
                            onResetMemberPin(target.id, newMemberPin)
                            resettingMember = null
                        }
                    },
                    enabled = newMemberPin.length >= 4
                ) { Text("确认重置") }
            },
            dismissButton = {
                TextButton(onClick = { resettingMember = null }) { Text("取消") }
            }
        )
    }

    deletingMember?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingMember = null },
            title = { Text("确认移除「${target.displayName}」？") },
            text = {
                Text(
                    text = "移除后该成员的登录凭证及手机号授权都会立即失效，无法继续访问家庭频道（如需重新加入需由管理员重新授权手机号）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveMember(target.id)
                        deletingMember = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("确认移除") }
            },
            dismissButton = {
                TextButton(onClick = { deletingMember = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun CloudflareTunnelTab(
    runtime: ServerRuntimeState,
    onScanFrontendQr: () -> Unit,
    scanFeedback: String?,
    scanError: String?,
    onStartTunnel: (String, String) -> Unit,
    onStopTunnel: () -> Unit,
    onApplyTokenConfig: (String, String, String, String) -> Unit,
    onResetPairing: () -> Unit
) {
    var pasteInput by remember { mutableStateOf("") }
    var customDomain by remember { mutableStateOf(runtime.savedTunnelDomain) }
    var tunnelToken by remember { mutableStateOf(runtime.savedTunnelToken) }
    var familyIdInput by remember { mutableStateOf(runtime.boundFamilyId) }
    var adminAccountInput by remember { mutableStateOf(runtime.authorizedAdminAccount) }
    var parseNotice by remember { mutableStateOf<String?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(
        runtime.savedTunnelDomain,
        runtime.savedTunnelToken,
        runtime.boundFamilyId,
        runtime.authorizedAdminAccount,
        runtime.paired
    ) {
        if (!runtime.paired && runtime.savedTunnelToken.isBlank()) {
            customDomain = ""
            tunnelToken = ""
            familyIdInput = ""
            adminAccountInput = ""
        } else {
            if (runtime.savedTunnelDomain.isNotBlank()) {
                customDomain = runtime.savedTunnelDomain
            }
            if (runtime.savedTunnelToken.isNotBlank()) {
                tunnelToken = runtime.savedTunnelToken
            }
            if (runtime.boundFamilyId.isNotBlank()) {
                familyIdInput = runtime.boundFamilyId
            }
            if (runtime.authorizedAdminAccount.isNotBlank()) {
                adminAccountInput = runtime.authorizedAdminAccount
            }
        }
    }

    val clipboard = LocalClipboardManager.current
    val tunnel = runtime.tunnel

    fun applyRawPaste(raw: String) {
        pasteInput = raw
        val parsed = PairingBundleCodec.decode(raw)
        if (parsed != null) {
            if (parsed.tunnelToken.isNotBlank()) tunnelToken = parsed.tunnelToken
            if (parsed.tunnelDomain.isNotBlank()) customDomain = parsed.tunnelDomain
            if (parsed.familyId.isNotBlank()) familyIdInput = parsed.familyId
            if (parsed.authorizedAccount.isNotBlank()) adminAccountInput = parsed.authorizedAccount
            parseNotice = if (parsed.tunnelDomain.isNotBlank() || parsed.authorizedAccount.isNotBlank()) {
                "已自动识别配对包（域名、Token 与 AI 管理员已填入）"
            } else {
                "已填入纯隧道 Token，请确认映射域名与授权管理员账号"
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (tunnel.running) Color(0xFF0F172A) else MaterialTheme.colorScheme.surface,
                border = if (tunnel.running) null else androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                val primaryText = if (tunnel.running) Color.White else MaterialTheme.colorScheme.onSurface
                val mutedText = if (tunnel.running) Color(0xFF94A3B8) else MaterialTheme.colorScheme.onSurfaceVariant
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = when {
                            runtime.paired && tunnel.connected -> "家庭专属隧道已打通（完全自治，无需连接管理端）"
                            tunnel.connected -> "Cloudflare 固定隧道已打通"
                            tunnel.running && tunnel.error != null -> "专属隧道连接受阻，请查看下方诊断信息"
                            tunnel.running -> "正在连接 Cloudflare 边缘节点 (HTTP/2)..."
                            tunnel.reconnecting -> "专属隧道断开，第 ${tunnel.reconnectAttempt} 次自动重连中..."
                            else -> "Cloudflare Tunnel 内网穿透（本地端口 ${runtime.port}）"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = primaryText
                    )
                    Text(
                        text = buildString {
                            append(if (tunnel.binaryAvailable) "已内置 libcloudflared.so (Android DNS)" else "未检测到 libcloudflared.so")
                            append(" · 默认传输协议：HTTP/2")
                            if (tunnel.connected) append(" · 边缘节点已注册")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = mutedText
                    )

                    tunnel.vpnWarning?.let { warning ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFEF3C7),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = warning,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF92400E),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (runtime.paired) {
                        HorizontalDivider(color = Color(0xFF1E293B))
                        Text(
                            text = "绑定家庭：${runtime.boundFamilyId.ifBlank { "默认家庭" }} · 唯一管理员：${runtime.authorizedAdminAccount.ifBlank { "待填写" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF5EEAD4)
                        )
                    }

                    tunnel.publicUrl?.let { url ->
                        HorizontalDivider(color = Color(0xFF1E293B))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("家庭专属访问地址", style = MaterialTheme.typography.labelSmall, color = mutedText)
                                Text(
                                    text = url,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFF5EEAD4)
                                )
                            }
                            IconButton(onClick = { clipboard.setText(AnnotatedString(url)) }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "复制公网地址", tint = Color.White)
                            }
                        }
                    }

                    tunnel.error?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (tunnel.running) Color(0xFFFCA5A5) else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        item {
            OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "扫码或粘贴前端隧道 Token / 配对包",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onScanFrontendQr,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("扫描前端二维码")
                        }
                        OutlinedButton(
                            onClick = {
                                val clipText = clipboard.getText()?.text ?: ""
                                if (clipText.isNotBlank()) {
                                    applyRawPaste(clipText)
                                }
                            }
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("粘贴剪贴板")
                        }
                    }

                    Text(
                        text = "请先在「前端界面」用 Bot 授权手机号登录管理端，用本端直接扫描前端生成的二维码即可自动启动服务与隧道；也支持手动粘贴 HEARTH1:... 配对包或纯 Token。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    scanFeedback?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    scanError?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }

                    OutlinedTextField(
                        value = pasteInput,
                        onValueChange = { applyRawPaste(it) },
                        label = { Text("快速导入（配对包 / JSON / CLI 命令 / 纯 Token）") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )

                    parseNotice?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }

                    OutlinedTextField(
                        value = customDomain,
                        onValueChange = { customDomain = it },
                        label = { Text("家庭专属域名 (例如 https://1.v0v0.cc.cd)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = tunnelToken,
                        onValueChange = { tunnelToken = it },
                        label = { Text("Cloudflare Zero Trust Tunnel Token") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = familyIdInput,
                            onValueChange = { familyIdInput = it },
                            label = { Text("隧道 ID / 家庭隔离标识") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = adminAccountInput,
                            onValueChange = { adminAccountInput = it },
                            label = { Text("AI 管理员手机号 / 账号") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }

                    Text(
                        text = "提示：Cloudflare Zero Trust 的 Public Hostname 请指向 http://127.0.0.1:${runtime.port}。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = {
                            onApplyTokenConfig(tunnelToken, customDomain, familyIdInput, adminAccountInput)
                        },
                        enabled = tunnelToken.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (runtime.running) "保存配置并立即开启专属隧道" else "一键启动本地服务并开启专属隧道")
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = { onStartTunnel(tunnelToken, customDomain) },
                            enabled = runtime.running && !tunnel.running && tunnelToken.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("仅启动隧道")
                        }
                        OutlinedButton(
                            onClick = onStopTunnel,
                            enabled = tunnel.running,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("关闭隧道")
                        }
                    }

                    if (runtime.paired) {
                        OutlinedButton(
                            onClick = { showResetConfirm = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("解绑当前家庭并清空隧道 Token")
                        }
                    }

                    if (!runtime.running) {
                        Text(
                            text = "提示：未启动本地服务时，点击上方按钮将自动拉起 Ktor 本地服务（端口 ${runtime.port}）并开启隧道。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (tunnel.recentLogs.isNotEmpty()) {
            item {
                OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("cloudflared 运行日志", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        tunnel.recentLogs.forEach { line ->
                            Text(
                                text = line,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("确认解绑当前家庭？") },
            text = {
                Text(
                    text = "解绑将立即停止隧道、强制下线所有成员，并清空当前家庭的成员、手机号白名单、聊天频道、密文记录与 AI 表单，以便重新配对其他家庭。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        onResetPairing()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("确认解绑并清空") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("取消") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminOfflineAiTab(
    runtime: ServerRuntimeState,
    rooms: List<RoomEntity>,
    forms: List<ExtractedFormEntity>,
    adminVm: ServerAdminViewModel
) {
    val aiState by adminVm.aiState.collectAsState()
    val downloadState by adminVm.downloadState.collectAsState()
    val downloadedFiles by adminVm.downloadedFiles.collectAsState()
    val clipboard = LocalClipboardManager.current

    var showRoomImportDialog by remember { mutableStateOf(false) }
    var pendingCsvToExport by remember { mutableStateOf<String?>(null) }
    var adminAccountInput by remember(runtime.authorizedAdminAccount) {
        mutableStateOf(runtime.authorizedAdminAccount)
    }
    var adminPinInput by remember { mutableStateOf("") }

    val isAuthorizedForAi = aiState.aiUnlocked &&
        runtime.authorizedAdminAccount.isNotBlank() &&
        aiState.unlockedAccount.equals(runtime.authorizedAdminAccount, ignoreCase = true)

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) adminVm.recognizeImage(uri)
    }

    val modelFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) adminVm.importLocalModel(uri)
    }

    val csvExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        val content = pendingCsvToExport
        pendingCsvToExport = null
        if (uri != null && content != null) {
            adminVm.exportCsvToUri(uri, content)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0F172A),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "管理员离线 AI 整理中心（仅授权管理员可用）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        if (isAuthorizedForAi) {
                            TextButton(onClick = adminVm::lockAi) {
                                Text("锁定", color = Color(0xFF5EEAD4))
                            }
                        }
                    }
                    Text(
                        text = "本机内存：总计 ${aiState.totalRamGb}GB · 当前可用 ${aiState.availRamGb}GB · 推荐档位：${aiState.recommendedTier.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF5EEAD4)
                    )
                    Text(
                        text = "授权管理员：${runtime.authorizedAdminAccount.ifBlank { "待管理端下发" }} · 引擎：${aiState.activeModelName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8)
                    )
                }
            }
        }

        if (!isAuthorizedForAi) {
            item {
                OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("离线 AI 权限锁（需验证管理端授权账号）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (runtime.authorizedAdminAccount.isBlank()) {
                                "请先在「前端界面」用 Bot 授权账号登录管理端，并将获取到的配置包 / Token 复制粘贴到「隧道与配对」页签中，即可绑定唯一的离线 AI 管理员账号。"
                            } else {
                                "已指定「${runtime.authorizedAdminAccount}」为本家庭唯一离线 AI 管理员，请输入账号与 PIN 码验证后使用模型与表单提取功能。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = adminAccountInput,
                            onValueChange = { adminAccountInput = it },
                            label = { Text("授权管理员手机号 / 账号") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = adminPinInput,
                            onValueChange = { adminPinInput = it },
                            label = { Text("管理员个人 PIN 码（需先在客户端激活设定）") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        aiState.statusMessage?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Button(
                            onClick = {
                                adminVm.unlockAiForAuthorizedAccount(
                                    expectedAdminAccount = runtime.authorizedAdminAccount,
                                    enteredAccount = adminAccountInput,
                                    pin = adminPinInput
                                )
                            },
                            enabled = runtime.authorizedAdminAccount.isNotBlank() && adminAccountInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("验证身份并解锁离线 AI")
                        }
                    }
                }
            }
        } else {
        item {
            OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("按手机内存选择并下载模型", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        OutlinedButton(onClick = { modelFilePicker.launch(arrayOf("*/*")) }) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("导入本地")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("国内镜像加速 (hf-mirror.com)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text("开启后可不挂代理直接下载模型", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = aiState.useCnMirror,
                            onCheckedChange = adminVm::setUseCnMirror
                        )
                    }

                    ModelCatalog.models.forEach { spec: OfflineModelSpec ->
                        val localFile = downloadedFiles[spec.id]
                        val isDownloading = downloadState.downloading && downloadState.modelId == spec.id
                        val isLoaded = aiState.loadedModelId == spec.id
                        val isRecommended = spec.tier == aiState.recommendedTier

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isRecommended) Color(0xFFF0FDFA) else MaterialTheme.colorScheme.surfaceVariant,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isRecommended) Color(0xFF0F766E) else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(spec.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    Text(
                                        text = "${spec.sizeMb}MB · ≥${spec.minRamGb}GB RAM",
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                Text(
                                    text = spec.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (isDownloading) {
                                    LinearProgressIndicator(
                                        progress = { downloadState.progressPercent / 100f },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "下载中 ${downloadState.progressPercent}% (${downloadState.downloadedMb}/${downloadState.totalMb}MB)",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                        OutlinedButton(onClick = adminVm::cancelDownload) {
                                            Text("取消")
                                        }
                                    }
                                } else {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (localFile == null) {
                                            Button(
                                                onClick = { adminVm.downloadModel(spec) },
                                                enabled = !downloadState.downloading
                                            ) {
                                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(if (isRecommended) "推荐下载" else "下载模型")
                                            }
                                        } else {
                                            Button(
                                                onClick = {
                                                    adminVm.toggleLoadModel(spec.id, spec.name, localFile)
                                                }
                                            ) {
                                                Text(if (isLoaded) "卸载释放内存" else "加载模型")
                                            }
                                            IconButton(onClick = { adminVm.deleteModel(spec.id) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "删除模型")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    downloadState.error?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        item {
            OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("识别聊天文本 / 图片 / 账单并整理成表单", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = aiState.formType == "BILL",
                            onClick = { adminVm.setFormType("BILL") },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3)
                        ) { Text("账单明细") }
                        SegmentedButton(
                            selected = aiState.formType == "TODO",
                            onClick = { adminVm.setFormType("TODO") },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3)
                        ) { Text("采购待办") }
                        SegmentedButton(
                            selected = aiState.formType == "CHAT_SUMMARY",
                            onClick = { adminVm.setFormType("CHAT_SUMMARY") },
                            shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3)
                        ) { Text("聊天纪要") }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { imagePicker.launch("image/*") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("账单/图片 OCR")
                        }
                        OutlinedButton(
                            onClick = { showRoomImportDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("导入房间聊天")
                        }
                    }

                    OutlinedTextField(
                        value = aiState.inputText,
                        onValueChange = adminVm::setInputText,
                        label = { Text("待整理的聊天文本 / 图片 OCR 识别结果") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )

                    aiState.statusMessage?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }

                    Button(
                        onClick = adminVm::extractForm,
                        enabled = !aiState.processing && aiState.inputText.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (aiState.processing) "离线识别整理中..." else "整理成结构化表单")
                    }
                }
            }
        }

        if (forms.isNotEmpty()) {
            item {
                Text(
                    text = "已整理的离线表单 (${forms.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            items(forms, key = { it.id }) { form ->
                OutlinedCard(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(form.title, fontWeight = FontWeight.SemiBold)
                                Text(
                                    form.modelUsed,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row {
                                IconButton(onClick = { clipboard.setText(AnnotatedString(form.csvContent)) }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "复制 CSV")
                                }
                                IconButton(
                                    onClick = {
                                        pendingCsvToExport = form.csvContent
                                        csvExporter.launch("${form.title}.csv")
                                    }
                                ) {
                                    Icon(Icons.Default.FileDownload, contentDescription = "保存 CSV 文件")
                                }
                                IconButton(onClick = { adminVm.deleteForm(form.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "删除表单")
                                }
                            }
                        }
                        Text(
                            text = form.csvContent,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        }
    }

    if (showRoomImportDialog) {
        var selectedRoomId by remember { mutableStateOf(rooms.firstOrNull()?.id ?: "") }
        var passphrase by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRoomImportDialog = false },
            title = { Text("解密并导入房间聊天记录") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "聊天记录在服务器中是密文存储，需输入家庭共享口令在内存中临时解密后整理。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    rooms.forEach { room ->
                        OutlinedButton(
                            onClick = { selectedRoomId = room.id },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (selectedRoomId == room.id) "✓ ${room.name}" else room.name)
                        }
                    }
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text("家庭共享加密口令") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        adminVm.decryptAndImportRoomMessages(selectedRoomId, passphrase)
                        showRoomImportDialog = false
                    }
                ) { Text("导入并整理") }
            },
            dismissButton = {
                TextButton(onClick = { showRoomImportDialog = false }) { Text("取消") }
            }
        )
    }
}
