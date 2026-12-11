package com.familychat.client

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.familychat.client.data.SavedFamilyAccount
import com.familychat.client.ui.ChatUiState
import com.familychat.client.ui.ChatViewModel
import com.familychat.client.ui.ClientRoute
import com.familychat.client.ui.DecryptedMessage
import com.familychat.client.ui.QrCodeGenerator
import com.familychat.shared.FamilyInviteCodec
import com.familychat.shared.FamilyInvitePayload
import com.familychat.shared.HearthProtocol
import com.familychat.shared.MemberDto
import com.familychat.shared.RoomDto
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ClientColorScheme = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF075985),
    background = Color(0xFFF8FAFC),
    surface = Color.White,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurface = Color(0xFF0F172A),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFE2E8F0)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = ClientColorScheme) {
                val vm: ChatViewModel = viewModel()
                val state by vm.uiState.collectAsState()
                HearthClientApp(state = state, viewModel = vm)
            }
        }
    }
}

@Composable
private fun HearthClientApp(state: ChatUiState, viewModel: ChatViewModel) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.error) {
        val err = state.error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(err)
        viewModel.clearError()
    }

    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        viewModel.clearNotice()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            when (state.route) {
                ClientRoute.CONNECT -> ConnectScreen(
                    state = state,
                    onConnectViaInviteQr = viewModel::connectViaInviteQr,
                    onConnectViaManager = viewModel::connectViaManager,
                    onTestManagerHealth = viewModel::checkManagerHealth,
                    onConnectDirect = viewModel::connectToServer,
                    onSwitchAccount = viewModel::switchAccount,
                    onRemoveAccount = viewModel::removeSavedAccount,
                    onCancelAddAccount = viewModel::cancelAddAccount,
                    onResetSavedConfig = viewModel::resetConnection
                )

                ClientRoute.PAIR_HANDOFF -> PairHandoffScreen(
                    state = state,
                    onBack = viewModel::backToConnect,
                    onProceedToAuth = viewModel::proceedFromHandoff
                )

                ClientRoute.AUTH -> AuthScreen(
                    state = state,
                    onBack = viewModel::backToHandoff,
                    onLogin = viewModel::login,
                    onRegister = viewModel::register
                )

                ClientRoute.ROOMS -> RoomsScreen(
                    state = state,
                    onOpenRoom = viewModel::openRoom,
                    onCreateRoom = viewModel::createRoom,
                    onChangePin = viewModel::changePin,
                    onUpdatePassphrase = viewModel::updateFamilyPassphrase,
                    onOpenAdminConsole = viewModel::openAdminConsole,
                    onSwitchAccount = viewModel::switchAccount,
                    onStartAddAccount = viewModel::startAddAccount,
                    onRemoveAccount = viewModel::removeSavedAccount,
                    onLogout = viewModel::logout
                )

                ClientRoute.ADMIN_CONSOLE -> AdminConsoleScreen(
                    state = state,
                    onBack = viewModel::closeAdminConsole,
                    onRefresh = viewModel::refreshAdminConsole,
                    onAuthorizePhone = viewModel::authorizePhone,
                    onRevokeAuthorizedPhone = viewModel::revokeAuthorizedPhone,
                    onToggleLock = viewModel::toggleRegistrationLock,
                    onResetMemberPin = viewModel::adminResetPin,
                    onRemoveMember = viewModel::adminRemoveMember
                )

                ClientRoute.CHAT -> ChatScreen(
                    state = state,
                    onBack = viewModel::backToRooms,
                    onUpdatePassphrase = viewModel::updateFamilyPassphrase,
                    onSend = viewModel::sendMessage
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectScreen(
    state: ChatUiState,
    onConnectViaInviteQr: (String, String) -> Unit,
    onConnectViaManager: (String, String, String) -> Unit,
    onTestManagerHealth: (String) -> Unit,
    onConnectDirect: (String, String) -> Unit,
    onSwitchAccount: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onCancelAddAccount: () -> Unit,
    onResetSavedConfig: () -> Unit
) {
    var connectMode by remember { mutableIntStateOf(0) } // 0 = 家人扫码加入家庭, 1 = 建家管理员取域名/Token
    var managerUrl by remember(state.managerUrl) {
        mutableStateOf(state.managerUrl.ifBlank { HearthProtocol.DEFAULT_MANAGER_URL })
    }
    var authorizedPhone by remember(state.authorizedAccount, state.addingAccount) {
        mutableStateOf(if (state.addingAccount) "" else state.authorizedAccount)
    }
    var serverUrl by remember(state.serverUrl, state.addingAccount) {
        mutableStateOf(if (state.addingAccount) "" else state.serverUrl)
    }
    var passphrase by remember(state.familyPassphrase, state.addingAccount) {
        mutableStateOf(if (state.addingAccount) "" else state.familyPassphrase)
    }
    var localHint by remember { mutableStateOf<String?>(null) }
    var showResetAllConfirm by remember { mutableStateOf(false) }

    val qrScannerLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val raw = result.contents?.trim().orEmpty()
        if (raw.isNotEmpty()) {
            localHint = null
            onConnectViaInviteQr(raw, passphrase)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    if (state.addingAccount && state.currentUser != null && state.token.isNotBlank()) {
                        IconButton(onClick = onCancelAddAccount) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回当前家庭")
                        }
                    }
                },
                title = {
                    Text(
                        if (state.addingAccount) "添加家庭账号（扫码 / 建家）" else "HearthChat 家庭私密聊天",
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (state.savedAccounts.isNotEmpty()) {
                item {
                    OutlinedCard(shape = RoundedCornerShape(16.dp)) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "已保存的家庭账号 (${state.savedAccounts.size}) · 点击直接切换",
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            state.savedAccounts.forEach { account ->
                                SavedAccountRow(
                                    account = account,
                                    isCurrent = account.accountKey == state.activeAccountKey,
                                    enabled = !state.loading,
                                    onSelect = { onSwitchAccount(account.accountKey) },
                                    onRemove = { onRemoveAccount(account.accountKey) }
                                )
                            }
                        }
                    }
                }
            }

            item {
                OutlinedCard(shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("专属隧道 HTTPS 接入 + 端到端加密", fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "已取消局域网明文连接。家庭成员扫描管理员前端展示的「入家二维码」即可自动切换至家里闲置后端手机的专属 HTTPS 域名；多个家庭可在此共存并自由切换。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = connectMode == 0,
                        onClick = {
                            connectMode = 0
                            localHint = null
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) { Text("家人扫码加入") }
                    SegmentedButton(
                        selected = connectMode == 1,
                        onClick = {
                            connectMode = 1
                            localHint = null
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) { Text("建家管理员授权") }
                }
            }

            if (connectMode == 0) {
                item {
                    OutlinedCard(shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = passphrase,
                                onValueChange = {
                                    passphrase = it
                                    localHint = null
                                },
                                label = { Text("家庭共享加密口令（可先扫码，稍后在注册页填写）") },
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            Button(
                                onClick = {
                                    localHint = null
                                    val options = ScanOptions().apply {
                                        setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                        setPrompt("请扫描管理员前端「家庭管理」中的入家二维码")
                                        setBeepEnabled(false)
                                        setOrientationLocked(false)
                                    }
                                    qrScannerLauncher.launch(options)
                                },
                                enabled = !state.loading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("扫描管理员入家二维码")
                            }

                            HorizontalDivider()

                            OutlinedTextField(
                                value = serverUrl,
                                onValueChange = { serverUrl = it },
                                label = { Text("或手动输入家庭 HTTPS 域名 / 粘贴 JOIN1: 入家码") },
                                placeholder = { Text("例如：https://1.v0v0.cc.cd") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            OutlinedButton(
                                onClick = { onConnectDirect(serverUrl, passphrase) },
                                enabled = !state.loading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (state.loading) "连接验证中..." else "连接家庭专属域名")
                            }

                            localHint?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            } else {
                item {
                    OutlinedCard(shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = managerUrl,
                                onValueChange = { managerUrl = it },
                                label = { Text("管理端地址 (TunnelOps)") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = authorizedPhone,
                                onValueChange = { authorizedPhone = it },
                                label = { Text("Bot 授权手机号 (如 13800138000)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = passphrase,
                                onValueChange = { passphrase = it },
                                label = { Text("设定家庭共享加密口令 (E2EE 密钥)") },
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            Button(
                                onClick = {
                                    onConnectViaManager(managerUrl, authorizedPhone, passphrase)
                                },
                                enabled = !state.loading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (state.loading) "验证并获取隧道 Token..." else "登录管理端并获取专属域名")
                            }
                            TextButton(
                                onClick = { onTestManagerHealth(managerUrl) },
                                enabled = !state.loading,
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("检测管理端状态 (/api/health)")
                            }
                        }
                    }
                }
            }

            if (state.serverUrl.isNotBlank() || state.receivedTunnelToken.isNotBlank() || state.savedAccounts.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { showResetAllConfirm = true },
                            enabled = !state.loading
                        ) {
                            Text("清除全部已保存家庭与口令", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    if (showResetAllConfirm) {
        AlertDialog(
            onDismissRequest = { showResetAllConfirm = false },
            title = { Text("清除全部已保存家庭？") },
            text = {
                Text(
                    text = "此操作会清除本机保存的全部 ${state.savedAccounts.size} 个家庭账号、连接地址、隧道凭证与本地加密口令，确定继续吗？",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetAllConfirm = false
                        onResetSavedConfig()
                    }
                ) { Text("确认清除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showResetAllConfirm = false }) { Text("取消") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PairHandoffScreen(
    state: ChatUiState,
    onBack: () -> Unit,
    onProceedToAuth: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var copiedLabel by remember { mutableStateOf<String?>(null) }
    val expiryText = remember(state.expiresAt) {
        val ts = state.expiresAt
        if (ts == null) "永久有效"
        else "到期时间：" + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ts))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回修改管理端")
                    }
                },
                title = { Text("复制凭证粘贴到后端", fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0F172A),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "TunnelOps 鉴权成功 · 已自动切换并断开管理端",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF5EEAD4)
                        )
                        Text(
                            text = "专属公网地址：${state.serverUrl}",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                        Text(
                            text = "授权手机号 (AI 管理员)：${state.authorizedAccount} · $expiryText",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFCBD5E1)
                        )
                        if (state.expectedFamilyId.isNotBlank()) {
                            Text(
                                text = "隧道 ID (家庭隔离标识)：${state.expectedFamilyId}",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                }
            }

            item {
                val qrContent = remember(state.pairingBundle, state.receivedTunnelToken) {
                    state.pairingBundle.ifBlank { state.receivedTunnelToken }
                }
                val qrBitmap = remember(qrContent) {
                    QrCodeGenerator.generateBitmap(qrContent, 640)
                }
                OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("第 1 步：请家里闲置后端手机扫描配对二维码", fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "此二维码含隧道 Token，仅限家里闲置后端手机扫描使用（请勿发给其他家人）。后端初始化并扫码后会自动以 HTTP/2 启动隧道并映射本地 ${HearthProtocol.DEFAULT_PORT} 端口。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (qrBitmap != null) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Image(
                                        bitmap = qrBitmap.asImageBitmap(),
                                        contentDescription = "后端扫码配对二维码",
                                        modifier = Modifier.size(210.dp)
                                    )
                                    Text(
                                        text = "HEARTH1 配对二维码 · 仅限闲置后端手机扫描",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Tunnel Token（映射端口 ${HearthProtocol.DEFAULT_PORT}）", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    text = state.receivedTunnelToken,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 3
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val textToCopy = state.pairingBundle.ifBlank { state.receivedTunnelToken }
                                clipboard.setText(AnnotatedString(textToCopy))
                                copiedLabel = "已复制完整配对包，请打开后端 APK 粘贴激活"
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("一键复制后端配对包（推荐）")
                        }

                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(state.receivedTunnelToken))
                                copiedLabel = "已仅复制纯隧道 Token"
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("仅复制纯隧道 Token")
                        }

                        copiedLabel?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            item {
                OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("第 2 步：连接专属家庭域名", fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "在后端粘贴并启动隧道后（如后端已运行同一隧道可直接点击），进入 ${state.serverUrl} 登录或激活管理员。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onProceedToAuth,
                            enabled = !state.loading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(if (state.loading) "正在连接专属域名..." else "后端已开启隧道，验证并进入登录")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthScreen(
    state: ChatUiState,
    onBack: () -> Unit,
    onLogin: (String, String, String) -> Unit,
    onRegister: (String, String, String, String, String) -> Unit
) {
    val serverInfo = state.serverInfo
    val normAuth = HearthProtocol.normalizePhone(state.authorizedAccount)
    val normAdmin = HearthProtocol.normalizePhone(serverInfo?.authorizedAdminAccount.orEmpty())
    val needsAdminActivation = serverInfo != null &&
        !serverInfo.adminRegistered &&
        state.authorizedAccount.isNotBlank() &&
        (state.authorizedAccount.equals(serverInfo.authorizedAdminAccount, ignoreCase = true) ||
            (normAuth.isNotBlank() && normAuth.equals(normAdmin, ignoreCase = true)))

    var mode by remember(needsAdminActivation, state.serverUrl) {
        mutableIntStateOf(if (needsAdminActivation || state.authorizedAccount.isBlank()) 1 else 0)
    }
    var phone by remember(state.authorizedAccount, state.serverUrl) { mutableStateOf(state.authorizedAccount) }
    var loginAccount by remember(state.authorizedAccount, state.serverUrl) { mutableStateOf(state.authorizedAccount) }
    var displayName by remember(state.serverUrl) { mutableStateOf("") }
    var roleLabel by remember(needsAdminActivation, state.serverUrl) {
        mutableStateOf(if (needsAdminActivation) "管理员" else "家人")
    }
    var pin by remember(state.serverUrl) { mutableStateOf("") }
    var confirmPin by remember(state.serverUrl) { mutableStateOf("") }
    var passphrase by remember(state.familyPassphrase, state.serverUrl) { mutableStateOf(state.familyPassphrase) }
    var showPassphraseField by remember(state.familyPassphrase, state.serverUrl) {
        mutableStateOf(state.familyPassphrase.length < 4)
    }
    var localError by remember(state.serverUrl) { mutableStateOf<String?>(null) }

    val normInputPhone = HearthProtocol.normalizePhone(phone)
    val isCurrentAdminClaim = needsAdminActivation &&
        ((normAdmin.isNotBlank() && normInputPhone.equals(normAdmin, ignoreCase = true)) ||
            phone.trim().equals(serverInfo?.authorizedAdminAccount.orEmpty(), ignoreCase = true))
    val registrationBlocked = serverInfo?.registrationLocked == true && !isCurrentAdminClaim

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                title = {
                    Column {
                        Text(state.serverInfo?.familyName ?: "注册或登录家庭", fontWeight = FontWeight.Bold)
                        val subtitle = buildString {
                            if (state.expectedFamilyId.isNotBlank()) append("家庭 ${state.expectedFamilyId} · ")
                            append(state.serverUrl)
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (needsAdminActivation) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFCCFBF1),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "检测到授权管理员「${state.authorizedAccount}」首次激活！请保留授权手机号，并设置您的聊天昵称（例如：爸爸）与登录密码。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF134E4A),
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else if (mode == 1) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFE0F2FE),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "安全验证：请填写管理员为您授权的手机号，并设置专属聊天昵称与密码（聊天室将显示您的昵称）。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF075985),
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            if (registrationBlocked) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFFEF3C7),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "管理员已开启「新成员锁定」，暂不接受新成员注册；已加入的家庭成员可直接登录。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF92400E),
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = mode == 0,
                        onClick = {
                            mode = 0
                            localError = null
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) { Text("已有账号登录") }
                    SegmentedButton(
                        selected = mode == 1,
                        onClick = {
                            mode = 1
                            localError = null
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) { Text(if (needsAdminActivation) "管理员首次激活" else "授权手机号注册") }
                }
            }

            item {
                OutlinedCard(shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (mode == 1) {
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it },
                                label = {
                                    Text(
                                        if (needsAdminActivation) "管理员授权手机号"
                                        else "授权手机号（需管理员提前加入白名单）"
                                    )
                                },
                                placeholder = { Text("例如 13612345678") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = displayName,
                                onValueChange = { displayName = it },
                                label = { Text("设置聊天昵称（在聊天室中展示）") },
                                placeholder = { Text("例如：爸爸、妈妈、外婆") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = roleLabel,
                                onValueChange = { roleLabel = it },
                                label = { Text("家庭角色称呼（可选，如 妈妈）") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                        } else {
                            OutlinedTextField(
                                value = loginAccount,
                                onValueChange = { loginAccount = it },
                                label = { Text("授权手机号 或 聊天昵称") },
                                placeholder = { Text("输入已注册的手机号或昵称") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                        }

                        OutlinedTextField(
                            value = pin,
                            onValueChange = { pin = it },
                            label = { Text(if (mode == 1) "设置登录密码 / PIN 码 (至少4位)" else "登录密码 / PIN 码") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        if (mode == 1) {
                            OutlinedTextField(
                                value = confirmPin,
                                onValueChange = { confirmPin = it },
                                label = { Text("确认登录密码 / PIN 码") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                        }

                        if (showPassphraseField) {
                            OutlinedTextField(
                                value = passphrase,
                                onValueChange = { passphrase = it },
                                label = { Text("家庭共享加密口令 (至少 4 位，需与管理员一致)") },
                                placeholder = { Text("用于端到端加密，服务端不保存") },
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "已预设家庭加密口令 (${passphrase.length} 位)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = { showPassphraseField = true }) {
                                    Text("修改口令")
                                }
                            }
                        }

                        localError?.let { err ->
                            Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }

                        Button(
                            onClick = {
                                if (passphrase.trim().length < 4) {
                                    showPassphraseField = true
                                    localError = "请输入至少 4 位的家庭共享加密口令（向管理员索取）"
                                    return@Button
                                }
                                if (mode == 0) {
                                    if (loginAccount.trim().length < 2 || pin.length < 4) {
                                        localError = "请输入已注册的手机号或昵称，以及至少 4 位密码"
                                        return@Button
                                    }
                                    localError = null
                                    onLogin(loginAccount, pin, passphrase)
                                } else {
                                    if (registrationBlocked) {
                                        localError = "管理员已锁定新成员加入，请联系家庭管理员解锁后再试"
                                        return@Button
                                    }
                                    if (HearthProtocol.normalizePhone(phone).length < 5) {
                                        localError = "请输入管理员已授权的手机号（至少 5 位）"
                                        return@Button
                                    }
                                    if (displayName.trim().length < 2 || pin.length < 4) {
                                        localError = "聊天昵称至少 2 字，登录密码至少 4 位"
                                        return@Button
                                    }
                                    if (pin != confirmPin) {
                                        localError = "两次输入的密码不一致"
                                        return@Button
                                    }
                                    localError = null
                                    onRegister(phone, displayName, roleLabel, pin, passphrase)
                                }
                            },
                            enabled = !state.loading && !(mode == 1 && registrationBlocked),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(
                                when {
                                    mode == 0 -> "登录进入家庭聊天室"
                                    isCurrentAdminClaim -> "设置昵称密码并激活管理员"
                                    registrationBlocked -> "新成员注册已锁定"
                                    else -> "验证授权手机号并加入聊天室"
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoomsScreen(
    state: ChatUiState,
    onOpenRoom: (RoomDto) -> Unit,
    onCreateRoom: (String, String) -> Unit,
    onChangePin: (String, String) -> Unit,
    onUpdatePassphrase: (String) -> Unit,
    onOpenAdminConsole: () -> Unit,
    onSwitchAccount: (String) -> Unit,
    onStartAddAccount: () -> Unit,
    onRemoveAccount: (String) -> Unit,
    onLogout: () -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showAccountSwitcherDialog by remember { mutableStateOf(false) }
    val isAdmin = state.currentUser?.isAdmin == true

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                title = {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showAccountSwitcherDialog = true }
                            .padding(vertical = 2.dp, horizontal = 2.dp)
                    ) {
                        Text(state.serverInfo?.familyName ?: "家庭频道", fontWeight = FontWeight.Bold)
                        val roleBadge = if (isAdmin) "管理员" else "家庭成员"
                        Text(
                            text = "${state.currentUser?.displayName ?: ""} ($roleBadge) · " +
                                (if (state.wsConnected) "实时已连接" else "正在重连") +
                                if (state.savedAccounts.size > 1) " · 共${state.savedAccounts.size}个家" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (isAdmin) {
                        TextButton(onClick = onOpenAdminConsole) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("管理")
                        }
                    }
                    IconButton(onClick = { showAccountSwitcherDialog = true }) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = "切换家庭与账号")
                    }
                    IconButton(onClick = { showSecurityDialog = true }) {
                        Icon(Icons.Default.Key, contentDescription = "密码与家庭加密口令")
                    }
                    IconButton(onClick = onLogout) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "退出当前登录")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreateDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "新建家庭频道")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                val onlineNames = state.members.filter { it.online }.joinToString("、") { it.displayName }
                Text(
                    text = if (onlineNames.isNotBlank()) "在线家人: $onlineNames" else "暂无其他家人在线",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            items(state.rooms, key = { it.id }) { room ->
                OutlinedCard(
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenRoom(room) }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = room.name.take(1),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = room.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                room.lastMessageAt?.let { ts ->
                                    val timeStr = remember(ts) {
                                        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))
                                    }
                                    Text(
                                        text = timeStr,
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (room.description.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = room.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSecurityDialog) {
        var securityTab by remember { mutableIntStateOf(0) }
        var currentPin by remember { mutableStateOf("") }
        var newPin by remember { mutableStateOf("") }
        var newPassphrase by remember(state.familyPassphrase) { mutableStateOf(state.familyPassphrase) }
        AlertDialog(
            onDismissRequest = { showSecurityDialog = false },
            title = { Text("安全与口令设置") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = securityTab == 0,
                            onClick = { securityTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                        ) { Text("修改登录 PIN") }
                        SegmentedButton(
                            selected = securityTab == 1,
                            onClick = { securityTab = 1 },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                        ) { Text("家庭加密口令") }
                    }
                    if (securityTab == 0) {
                        OutlinedTextField(
                            value = currentPin,
                            onValueChange = { currentPin = it },
                            label = { Text("当前 PIN 码") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = newPin,
                            onValueChange = { newPin = it },
                            label = { Text("新 PIN 码（至少 4 位）") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true
                        )
                    } else {
                        Text(
                            text = "当更换家庭或消息提示「解密失败」时，可在此输入管理员统一的端到端加密口令。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = newPassphrase,
                            onValueChange = { newPassphrase = it },
                            label = { Text("家庭共享加密口令（至少 4 位）") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true
                        )
                    }
                }
            },
            confirmButton = {
                if (securityTab == 0) {
                    TextButton(
                        onClick = {
                            if (currentPin.isNotBlank() && newPin.length >= 4) {
                                onChangePin(currentPin, newPin)
                                showSecurityDialog = false
                            }
                        },
                        enabled = currentPin.isNotBlank() && newPin.length >= 4
                    ) { Text("确认修改 PIN") }
                } else {
                    TextButton(
                        onClick = {
                            if (newPassphrase.trim().length >= 4) {
                                onUpdatePassphrase(newPassphrase)
                                showSecurityDialog = false
                            }
                        },
                        enabled = newPassphrase.trim().length >= 4
                    ) { Text("更新加密口令") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showSecurityDialog = false }) { Text("取消") }
            }
        )
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("新建家庭私密频道") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("频道名称") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("用途说明 (可选)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreateRoom(name, desc)
                            showCreateDialog = false
                        }
                    }
                ) { Text("创建") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("取消") }
            }
        )
    }

    if (showAccountSwitcherDialog) {
        AlertDialog(
            onDismissRequest = { showAccountSwitcherDialog = false },
            title = { Text("切换家庭与账号", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "点击任意已保存的家庭即可切换至对应加密聊天室；点击下方按钮可扫码加入新家庭。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (state.savedAccounts.isEmpty()) {
                        Text(
                            text = "暂无其他已保存的家庭账号",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        state.savedAccounts.forEach { account ->
                            SavedAccountRow(
                                account = account,
                                isCurrent = account.accountKey == state.activeAccountKey,
                                enabled = !state.loading,
                                onSelect = {
                                    showAccountSwitcherDialog = false
                                    onSwitchAccount(account.accountKey)
                                },
                                onRemove = { onRemoveAccount(account.accountKey) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAccountSwitcherDialog = false
                        onStartAddAccount()
                    }
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("添加家庭账号")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccountSwitcherDialog = false }) {
                    Text("关闭")
                }
            }
        )
    }
}

@Composable
private fun SavedAccountRow(
    account: SavedFamilyAccount,
    isCurrent: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    onRemove: () -> Unit
) {
    val familyTitle = account.familyName.ifBlank {
        account.expectedFamilyId.ifBlank { account.serverUrl }
    }
    val memberLabel = buildString {
        append(account.displayName.ifBlank { "待完成登录" })
        if (account.roleLabel.isNotBlank()) append(" · ${account.roleLabel}")
        if (account.isAdmin) append(" (管理员)")
    }
    OutlinedCard(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (isCurrent) 1.5.dp else 1.dp,
            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onSelect)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = familyTitle,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (isCurrent) {
                        Text(
                            text = "当前",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = memberLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = account.serverUrl,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isCurrent) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "当前家庭",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onRemove,
                enabled = enabled
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "移除账号",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminConsoleScreen(
    state: ChatUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onAuthorizePhone: (String, String) -> Unit,
    onRevokeAuthorizedPhone: (String) -> Unit,
    onToggleLock: (Boolean) -> Unit,
    onResetMemberPin: (String, String) -> Unit,
    onRemoveMember: (String) -> Unit
) {
    val overview = state.adminOverview
    val clipboard = LocalClipboardManager.current
    var authPhoneInput by remember { mutableStateOf("") }
    var authNoteInput by remember { mutableStateOf("") }
    var resettingMember by remember { mutableStateOf<MemberDto?>(null) }
    var deletingMember by remember { mutableStateOf<MemberDto?>(null) }
    var newPinInput by remember { mutableStateOf("") }

    // QR intentionally contains ONLY the domain + familyId + familyName (no secret inviteCode/token).
    // Even if leaked, only pre-authorized phone numbers in the server allowlist can register.
    val joinPayload = remember(state.serverUrl, overview?.familyId, overview?.familyName) {
        if (overview == null) ""
        else FamilyInviteCodec.encode(
            FamilyInvitePayload(
                serverUrl = state.serverUrl,
                familyId = overview.familyId,
                familyName = overview.familyName
            )
        )
    }
    val joinQrBitmap = remember(joinPayload) {
        if (joinPayload.isBlank()) null else QrCodeGenerator.generateBitmap(joinPayload, 640)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回频道")
                    }
                },
                title = {
                    Column {
                        Text("家庭管理控制台", fontWeight = FontWeight.Bold)
                        Text(
                            text = "仅家庭管理员可见 · 授权家人手机号并生成防泄露入家码",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !state.loading) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新成员与白名单")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (overview != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF0F172A),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "${overview.familyName} · 专属后端状态",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF5EEAD4)
                            )
                            Text(
                                text = "专属公网域名：${state.serverUrl}",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White
                            )
                            Text(
                                text = "家庭 ID：${overview.familyId}",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8)
                            )
                            Text(
                                text = "成员 ${overview.memberCount} · 白名单 ${overview.authorizedPhones.size} · 频道 ${overview.roomCount} · 密文 ${overview.messageCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                    }
                }

                item {
                    OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("授权家人手机号并生成入家二维码", fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "请先输入并授权要邀请的家人手机号，再让对方扫描下方二维码。此二维码不含免密凭证与隧道 Token，即使泄露，未授权手机号也无法注册加入。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            OutlinedTextField(
                                value = authPhoneInput,
                                onValueChange = { authPhoneInput = it },
                                label = { Text("授权家人手机号") },
                                placeholder = { Text("例如 13612345678") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = authNoteInput,
                                onValueChange = { authNoteInput = it },
                                label = { Text("成员备注（可选，如 妈妈）") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    val clean = HearthProtocol.normalizePhone(authPhoneInput)
                                    if (clean.length >= 5) {
                                        onAuthorizePhone(clean, authNoteInput.trim())
                                        authPhoneInput = ""
                                        authNoteInput = ""
                                    }
                                },
                                enabled = !state.loading && HearthProtocol.normalizePhone(authPhoneInput).length >= 5,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("授权手机号并生成入家二维码")
                            }

                            if (joinQrBitmap != null) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Image(
                                            bitmap = joinQrBitmap.asImageBitmap(),
                                            contentDescription = "家人入家二维码",
                                            modifier = Modifier.size(210.dp)
                                        )
                                        Text(
                                            text = "仅限白名单手机号注册（已授权 ${overview.authorizedPhones.size} 个）",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = { clipboard.setText(AnnotatedString(joinPayload)) },
                                enabled = joinPayload.isNotBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("复制入家二维码链接 (JOIN1)")
                            }

                            if (overview.authorizedPhones.isNotEmpty()) {
                                HorizontalDivider()
                                Text(
                                    text = "已授权手机号白名单 (${overview.authorizedPhones.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val normAdminPhone = HearthProtocol.normalizePhone(
                                    state.serverInfo?.authorizedAdminAccount.orEmpty()
                                )
                                overview.authorizedPhones.forEach { entry ->
                                    val isAdminPhone = normAdminPhone.isNotBlank() &&
                                        HearthProtocol.normalizePhone(entry.phone) == normAdminPhone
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
                                            val noteText = if (entry.note.isNotBlank()) "${entry.note} · " else ""
                                            val statusText = if (!entry.usedByDisplayName.isNullOrBlank()) {
                                                "已绑定昵称：${entry.usedByDisplayName}"
                                            } else {
                                                "待扫码注册加入"
                                            }
                                            Text(
                                                text = "$noteText$statusText",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (!isAdminPhone) {
                                            IconButton(
                                                onClick = { onRevokeAuthorizedPhone(entry.phone) },
                                                enabled = !state.loading
                                            ) {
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
                    OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("锁定新成员加入", fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "家人全部进群后建议开启，锁定期间即使白名单内未注册的手机号也无法新注册",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = overview.registrationLocked,
                                onCheckedChange = onToggleLock,
                                enabled = !state.loading
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "家庭成员管理 (${state.members.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            items(state.members, key = { it.id }) { member ->
                val isSelf = member.id == state.currentUser?.id
                OutlinedCard(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = member.displayName + if (member.isAdmin) " (管理员)" else "",
                                fontWeight = FontWeight.SemiBold
                            )
                            val phonePart = if (member.phone.isNotBlank()) " · ${member.phone}" else ""
                            Text(
                                text = "${member.roleLabel}$phonePart · " + if (member.online) "在线" else "离线",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    resettingMember = member
                                    newPinInput = ""
                                }
                            ) {
                                Icon(Icons.Default.LockReset, contentDescription = "重置 PIN 码")
                            }
                            if (!isSelf && !member.isAdmin) {
                                IconButton(onClick = { deletingMember = member }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "移除成员",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    resettingMember?.let { member ->
        AlertDialog(
            onDismissRequest = { resettingMember = null },
            title = { Text("重置「${member.displayName}」的 PIN 码") },
            text = {
                OutlinedTextField(
                    value = newPinInput,
                    onValueChange = { newPinInput = it },
                    label = { Text("新 PIN 码（至少 4 位）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResetMemberPin(member.id, newPinInput)
                        resettingMember = null
                        newPinInput = ""
                    },
                    enabled = newPinInput.trim().length >= 4
                ) { Text("确认重置") }
            },
            dismissButton = {
                TextButton(onClick = { resettingMember = null }) { Text("取消") }
            }
        )
    }

    deletingMember?.let { member ->
        AlertDialog(
            onDismissRequest = { deletingMember = null },
            title = { Text("移除家庭成员「${member.displayName}」？") },
            text = { Text("移除后该成员将立即下线，同时撤销其手机号入家授权。", style = MaterialTheme.typography.bodySmall) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveMember(member.id)
                        deletingMember = null
                    }
                ) { Text("确认移除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deletingMember = null }) { Text("取消") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatScreen(
    state: ChatUiState,
    onBack: () -> Unit,
    onUpdatePassphrase: (String) -> Unit,
    onSend: (String) -> Unit
) {
    var draft by remember { mutableStateOf("") }
    var showPassphraseDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val myUserId = state.currentUser?.id
    val hasDecryptError = state.messages.any { it.decryptFailed }

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                title = {
                    Column {
                        Text(state.activeRoom?.name ?: "聊天", fontWeight = FontWeight.Bold)
                        Text(
                            "AES-256-GCM 端到端加密",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showPassphraseDialog = true }) {
                        Icon(Icons.Default.Key, contentDescription = "修改家庭加密口令")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (hasDecryptError) {
                Surface(
                    color = Color(0xFFFEF3C7),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showPassphraseDialog = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "部分消息提示解密失败，可能是本机家庭加密口令与发送方不一致。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF92400E),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "修改口令",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFB45309)
                        )
                    }
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.messages, key = { it.id }) { msg ->
                    MessageBubble(
                        message = msg,
                        isMine = msg.senderId == myUserId
                    )
                }
            }

            HorizontalDivider()
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("输入家庭加密消息...") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        maxLines = 3
                    )
                    IconButton(
                        onClick = {
                            if (draft.isNotBlank()) {
                                onSend(draft)
                                draft = ""
                            }
                        }
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = "发送",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }

    if (showPassphraseDialog) {
        var newPassphrase by remember(state.familyPassphrase) { mutableStateOf(state.familyPassphrase) }
        AlertDialog(
            onDismissRequest = { showPassphraseDialog = false },
            title = { Text("更新本机家庭加密口令") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "请输入管理员设定的家庭共享加密口令（至少 4 位），保存后立即重新解密当前频道历史记录。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newPassphrase,
                        onValueChange = { newPassphrase = it },
                        label = { Text("家庭共享加密口令") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newPassphrase.trim().length >= 4) {
                            onUpdatePassphrase(newPassphrase)
                            showPassphraseDialog = false
                        }
                    },
                    enabled = newPassphrase.trim().length >= 4
                ) { Text("保存并解密") }
            },
            dismissButton = {
                TextButton(onClick = { showPassphraseDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun MessageBubble(message: DecryptedMessage, isMine: Boolean) {
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!isMine) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = message.senderName.take(1),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }

        Column(horizontalAlignment = if (isMine) Alignment.End else Alignment.Start) {
            Text(
                text = "${message.senderName} (${message.senderRole}) · ${timeFormat.format(Date(message.createdAt))}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(3.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = when {
                    message.decryptFailed -> MaterialTheme.colorScheme.errorContainer
                    isMine -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.surface
                },
                border = if (!isMine && !message.decryptFailed) {
                    androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                } else null,
                modifier = Modifier.widthIn(max = 280.dp)
            ) {
                Text(
                    text = message.text,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    color = if (isMine && !message.decryptFailed) Color.White else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}
