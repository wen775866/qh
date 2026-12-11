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
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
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
                    BackendAuthScreen(
                        state = consoleAuth,
                        onActivate = adminVm::activateBackendFromManager,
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
                        consoleDisplayName = consoleAuth.displayName.ifBlank { consoleAuth.username },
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
                        onStartTunnel = {
                            val intent = Intent(this, HearthServerService::class.java).apply {
                                action = HearthServerService.ACTION_START_TUNNEL
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                startForegroundService(intent)
                            } else {
                                startService(intent)
                            }
                        },
                        onStopTunnel = {
                            startService(
                                Intent(this, HearthServerService::class.java).apply {
                                    action = HearthServerService.ACTION_STOP_TUNNEL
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
                        onRevokeAuthorizedPhone = { phone ->
                            startService(
                                Intent(this, HearthServerService::class.java).apply {
                                    action = HearthServerService.ACTION_REVOKE_PHONE
                                    putExtra(HearthServerService.EXTRA_PHONE, phone)
                                }
                            )
                        },
                        onResyncPendingPhones = {
                            startService(
                                Intent(this, HearthServerService::class.java).apply {
                                    action = HearthServerService.ACTION_RESYNC_PENDING_PHONES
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
                        onResetPairing = {
                            startService(
                                Intent(this, HearthServerService::class.java).apply {
                                    action = HearthServerService.ACTION_RESET_PAIRING
                                }
                            )
                            adminVm.resetConsoleAuthState()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BackendAuthScreen(
    state: ConsoleAuthState,
    onActivate: (String, String, String, String, String, String, String) -> Unit,
    onLogin: (String, String) -> Unit
) {
    var phone by remember(state.username, state.configured) { mutableStateOf(state.username) }
    var passcode by remember(state.configured) { mutableStateOf("") }
    var displayName by remember(state.displayName, state.configured) { mutableStateOf(state.displayName) }
    var password by remember(state.configured) { mutableStateOf("") }
    var confirmPassword by remember(state.configured) { mutableStateOf("") }
    var managerUrl by remember(state.managerUrl) { mutableStateOf(state.managerUrl) }
    var familyName by remember { mutableStateOf("温暖一家") }
    var showAdvanced by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(22.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OutlinedCard(
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                            text = if (state.configured) "服务端管理员登录" else "激活家庭服务端",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (state.configured) {
                                "输入授权手机号（或昵称）与管理员密码解锁控制台"
                            } else {
                                "填写管理端授权手机号与 32 位口令码，自动获取隧道并启动服务"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (!state.configured) {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("管理端授权手机号") },
                        placeholder = { Text("例如 13612345678") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = passcode,
                        onValueChange = { passcode = it },
                        label = { Text("32 位口令码（管理端发放）") },
                        placeholder = { Text("粘贴管理端生成的 32 位口令码") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("管理员昵称（将在家庭聊天室显示）") },
                        placeholder = { Text("例如：爸爸") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("设置管理员登录密码（至少 4 位）") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text("确认管理员密码") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showAdvanced = !showAdvanced }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "高级设置（管理端地址 / 家庭名称）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (showAdvanced) {
                        OutlinedTextField(
                            value = managerUrl,
                            onValueChange = { managerUrl = it },
                            label = { Text("管理端地址") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = familyName,
                            onValueChange = { familyName = it },
                            label = { Text("家庭名称") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("管理员手机号 或 昵称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("管理员密码") },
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
                            onLogin(phone, password)
                        } else {
                            onActivate(
                                managerUrl,
                                phone,
                                passcode,
                                displayName,
                                password,
                                confirmPassword,
                                familyName
                            )
                        }
                    },
                    enabled = !state.activating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    if (state.activating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("正在向管理端验证并启动隧道...")
                    } else {
                        Text(if (state.configured) "登录进入控制台" else "验证授权并启动隧道")
                    }
                }

                Text(
                    text = if (state.configured) {
                        "该手机号与密码同时作为前端管理员登录凭证。"
                    } else {
                        "注册完成后，同一组「手机号 + 32 位口令码 + 密码」即可在前端 App 以管理员身份登录。"
                    },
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
    consoleDisplayName: String,
    onLockConsole: () -> Unit,
    onStartServer: (Int, String) -> Unit,
    onStopServer: () -> Unit,
    onStartTunnel: () -> Unit,
    onStopTunnel: () -> Unit,
    onToggleRegistrationLock: (Boolean) -> Unit,
    onRevokeAuthorizedPhone: (String) -> Unit,
    onResyncPendingPhones: () -> Unit,
    onRemoveMember: (String) -> Unit,
    onResetMemberPin: (String, String) -> Unit,
    onResetPairing: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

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
                                if (consoleDisplayName.isNotBlank()) append("$consoleDisplayName · ")
                                append(if (runtime.running) "服务运行中" else "服务待机")
                                if (runtime.tunnel.connected) {
                                    append(" · 隧道已打通")
                                } else if (runtime.tunnel.running) {
                                    append(" · 隧道连接中")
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
                    icon = { Icon(Icons.Default.Cloud, contentDescription = null) },
                    label = { Text("服务与隧道") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                    label = { Text("离线 AI 表单") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> BackendDashboardTab(
                    runtime = runtime,
                    members = members,
                    authorizedPhones = authorizedPhones,
                    rooms = rooms,
                    messageCount = messageCount,
                    onStartServer = onStartServer,
                    onStopServer = onStopServer,
                    onStartTunnel = onStartTunnel,
                    onStopTunnel = onStopTunnel,
                    onToggleRegistrationLock = onToggleRegistrationLock,
                    onRevokeAuthorizedPhone = onRevokeAuthorizedPhone,
                    onResyncPendingPhones = onResyncPendingPhones,
                    onRemoveMember = onRemoveMember,
                    onResetMemberPin = onResetMemberPin,
                    onResetPairing = onResetPairing
                )

                1 -> AdminOfflineAiTab(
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
private fun BackendDashboardTab(
    runtime: ServerRuntimeState,
    members: List<MemberEntity>,
    authorizedPhones: List<AuthorizedPhoneEntity>,
    rooms: List<RoomEntity>,
    messageCount: Int,
    onStartServer: (Int, String) -> Unit,
    onStopServer: () -> Unit,
    onStartTunnel: () -> Unit,
    onStopTunnel: () -> Unit,
    onToggleRegistrationLock: (Boolean) -> Unit,
    onRevokeAuthorizedPhone: (String) -> Unit,
    onResyncPendingPhones: () -> Unit,
    onRemoveMember: (String) -> Unit,
    onResetMemberPin: (String, String) -> Unit,
    onResetPairing: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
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

    var familyNameInput by remember(runtime.familyName) { mutableStateOf(runtime.familyName) }
    var portInput by remember(runtime.port) { mutableStateOf(runtime.port.toString()) }
    var showAdvanced by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var resettingMember by remember { mutableStateOf<MemberEntity?>(null) }
    var deletingMember by remember { mutableStateOf<MemberEntity?>(null) }
    var newMemberPin by remember { mutableStateOf("") }

    val normAdmin = HearthProtocol.normalizePhone(runtime.authorizedAdminAccount)
    val unsyncedCount = authorizedPhones.count {
        val normEntry = HearthProtocol.normalizePhone(it.phone)
        normEntry != normAdmin && !it.syncedToManager
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            val tunnel = runtime.tunnel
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = when {
                            runtime.running && tunnel.connected -> "家庭专属隧道已打通 (HTTP/2)"
                            runtime.running && tunnel.running && tunnel.error != null -> "隧道连接受阻，请查看高级日志"
                            runtime.running && tunnel.running -> "正在连接 Cloudflare 边缘节点..."
                            runtime.running && tunnel.reconnecting -> "隧道断开，第 ${tunnel.reconnectAttempt} 次自动重连中..."
                            runtime.running -> "本地服务运行中 · 隧道未启动"
                            else -> "服务端未启动"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = primaryText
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

                    val domain = tunnel.publicUrl?.takeIf { it.isNotBlank() } ?: runtime.savedTunnelDomain
                    if (domain.isNotBlank()) {
                        HorizontalDivider(color = if (runtime.running) Color(0xFF1E293B) else MaterialTheme.colorScheme.outline)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("家庭专属域名", style = MaterialTheme.typography.labelSmall, color = mutedText)
                                Text(
                                    text = domain,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (runtime.running) Color(0xFF5EEAD4) else MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            IconButton(onClick = { clipboard.setText(AnnotatedString(domain)) }) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "复制域名",
                                    tint = primaryText
                                )
                            }
                        }
                    }

                    if (runtime.authorizedAdminAccount.isNotBlank() || runtime.boundFamilyId.isNotBlank()) {
                        Text(
                            text = "管理员：${runtime.authorizedAdminAccount.ifBlank { "-" }} · 家庭：${runtime.boundFamilyId.ifBlank { "-" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = mutedText
                        )
                    }

                    (runtime.error ?: tunnel.error)?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (runtime.running) Color(0xFFFCA5A5) else MaterialTheme.colorScheme.error
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("成员 ${members.size}", style = MaterialTheme.typography.bodySmall, color = mutedText)
                        Text("在线 ${runtime.onlineCount}", style = MaterialTheme.typography.bodySmall, color = mutedText)
                        Text("频道 ${rooms.size}", style = MaterialTheme.typography.bodySmall, color = mutedText)
                        Text("密文 $messageCount", style = MaterialTheme.typography.bodySmall, color = mutedText)
                    }
                }
            }
        }

        if (!ignoringBattery && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            item {
                OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("建议开启后台常驻放行", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "防止手机息屏后系统清理进程导致隧道断开",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB45309)
                            )
                        }
                        OutlinedButton(
                            onClick = {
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
                        ) {
                            Text("去设置")
                        }
                    }
                }
            }
        }

        item {
            OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                val parsedPort = portInput.toIntOrNull()?.coerceIn(1024, 65535)
                                    ?: HearthProtocol.DEFAULT_PORT
                                onStartServer(parsedPort, familyNameInput.ifBlank { "温暖一家" })
                            },
                            enabled = !runtime.running,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("启动服务与隧道")
                        }
                        OutlinedButton(
                            onClick = onStopServer,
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

                    if (runtime.running) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = onStartTunnel,
                                enabled = !runtime.tunnel.running,
                                modifier = Modifier.weight(1f)
                            ) { Text("开启隧道") }
                            OutlinedButton(
                                onClick = onStopTunnel,
                                enabled = runtime.tunnel.running,
                                modifier = Modifier.weight(1f)
                            ) { Text("断开隧道") }
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("锁定新成员加入", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                text = if (runtime.registrationLocked) "已禁止未注册家人加入" else "允许管理员已授权成员凭口令码加入",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = runtime.registrationLocked,
                            onCheckedChange = onToggleRegistrationLock
                        )
                    }
                }
            }
        }

        item {
            OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "授权成员名单 (${authorizedPhones.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (unsyncedCount > 0) {
                            OutlinedButton(onClick = onResyncPendingPhones) {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("同步管理端 ($unsyncedCount)")
                            }
                        }
                    }

                    Text(
                        text = "家庭成员请在前端 App「管理员授权」中新增并生成 32 位独立口令码，后端会自动保存并同步给管理端。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (authorizedPhones.isEmpty()) {
                        Text(
                            text = "暂无授权记录",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        authorizedPhones.forEach { entry ->
                            val isAdminPhone = normAdmin.isNotBlank() &&
                                HearthProtocol.normalizePhone(entry.phone) == normAdmin
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isAdminPhone) "${entry.phone}（管理员）" else entry.phone,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val notePart = if (entry.note.isNotBlank()) "${entry.note} · " else ""
                                    val joinStatus = if (!entry.usedByDisplayName.isNullOrBlank()) {
                                        "已加入：${entry.usedByDisplayName}"
                                    } else {
                                        "待成员登录"
                                    }
                                    val syncStatus = if (isAdminPhone) "" else if (entry.syncedToManager) " · 已同步管理端" else " · 待同步管理端"
                                    Text(
                                        text = "$notePart$joinStatus$syncStatus",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (!isAdminPhone && !entry.syncedToManager) {
                                            Color(0xFFB45309)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                if (!isAdminPhone) {
                                    IconButton(onClick = { onRevokeAuthorizedPhone(entry.phone) }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "撤销授权",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (members.isNotEmpty()) {
                        HorizontalDivider()
                        Text(
                            text = "已注册账号 (${members.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        members.forEach { member ->
                            val isThisAdmin = member.isAdmin || (
                                normAdmin.isNotBlank() &&
                                    HearthProtocol.normalizePhone(member.phone).equals(normAdmin, ignoreCase = true)
                                )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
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
                                        Text(
                                            text = member.displayName + if (isThisAdmin) "（管理员）" else "",
                                            fontWeight = FontWeight.Medium
                                        )
                                        val phoneTag = if (member.phone.isNotBlank()) " · ${member.phone}" else ""
                                        Text(
                                            text = "${member.roleLabel}$phoneTag",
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
                                            contentDescription = "重置密码",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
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
            }
        }

        item {
            OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAdvanced = !showAdvanced },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("高级设置、端口与隧道日志", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Icon(
                            imageVector = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null
                        )
                    }

                    if (showAdvanced) {
                        Text(
                            text = "当前管理端：${runtime.managerUrl}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = familyNameInput,
                            onValueChange = { familyNameInput = it },
                            label = { Text("家庭名称（停止服务后可修改）") },
                            enabled = !runtime.running,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = portInput,
                            onValueChange = { portInput = it.filter(Char::isDigit) },
                            label = { Text("本地监听端口 (默认 ${HearthProtocol.DEFAULT_PORT})") },
                            enabled = !runtime.running,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (runtime.tunnel.recentLogs.isNotEmpty()) {
                            Text("cloudflared 日志", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            runtime.tunnel.recentLogs.takeLast(12).forEach { line ->
                                Text(
                                    text = line,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { showResetConfirm = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("解绑当前家庭并清空服务端数据")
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
                    text = "解绑将立即停止隧道与服务，并清空本机保存的成员、授权名单、聊天密文与管理员凭据，之后可使用新的授权手机号重新激活。",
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

    resettingMember?.let { target ->
        AlertDialog(
            onDismissRequest = { resettingMember = null },
            title = { Text("重置「${target.displayName}」的登录密码") },
            text = {
                OutlinedTextField(
                    value = newMemberPin,
                    onValueChange = { newMemberPin = it },
                    label = { Text("新密码（至少 4 位）") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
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
                    text = "移除后该成员的登录凭证与授权将被撤销，并同步通知管理端移除该成员。",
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
                            text = "管理员离线 AI 整理中心",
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
                        text = "授权管理员：${runtime.authorizedAdminAccount.ifBlank { "待激活" }} · 引擎：${aiState.activeModelName}",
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
                        Text("离线 AI 二次身份核验", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (runtime.authorizedAdminAccount.isBlank()) {
                                "请先完成服务端激活登录。"
                            } else {
                                "请输入管理员账号「${runtime.authorizedAdminAccount}」与您设置的管理员密码解锁。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = adminAccountInput,
                            onValueChange = { adminAccountInput = it },
                            label = { Text("授权管理员手机号 / 昵称") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = adminPinInput,
                            onValueChange = { adminPinInput = it },
                            label = { Text("管理员登录密码") },
                            visualTransformation = PasswordVisualTransformation(),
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
                        text = "默认自动使用本机家庭密钥解密；如有历史旧消息可留填或手动填写旧加密口令。",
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
                        label = { Text("加密口令（留空则自动解密）") },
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
