package com.familychat.client

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.PersonAdd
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
import com.familychat.shared.HearthProtocol
import com.familychat.shared.MemberDto
import com.familychat.shared.RoomDto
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
                    onConnectWithPasscode = viewModel::connectAndAuthWithPasscode,
                    onReloginSavedAccount = viewModel::reloginSavedAccount,
                    onTestManagerHealth = viewModel::checkManagerHealth,
                    onSwitchAccount = viewModel::switchAccount,
                    onRemoveAccount = viewModel::removeSavedAccount,
                    onCancelAddAccount = viewModel::cancelAddAccount,
                    onResetSavedConfig = viewModel::resetConnection
                )

                ClientRoute.ROOMS -> RoomsScreen(
                    state = state,
                    onOpenRoom = viewModel::openRoom,
                    onCreateRoom = viewModel::createRoom,
                    onChangePin = viewModel::changePin,
                    onUpdatePassphrase = viewModel::updateFamilyPassphrase,
                    onOpenAdminConsole = viewModel::openAdminConsole,
                    onSwitchAccount = viewModel::switchAccount,
                    onReloginSavedAccount = viewModel::reloginSavedAccount,
                    onStartAddAccount = viewModel::startAddAccount,
                    onRemoveAccount = viewModel::removeSavedAccount,
                    onLogout = viewModel::logout
                )

                ClientRoute.ADMIN_CONSOLE -> AdminConsoleScreen(
                    state = state,
                    onBack = viewModel::closeAdminConsole,
                    onRefresh = viewModel::refreshAdminConsole,
                    onAuthorizePhone = viewModel::authorizePhone,
                    onResyncPhone = viewModel::resyncAuthorizedPhone,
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
    onConnectWithPasscode: (String, String, String, String, String) -> Unit,
    onReloginSavedAccount: (SavedFamilyAccount, String) -> Unit,
    onTestManagerHealth: (String) -> Unit,
    onSwitchAccount: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onCancelAddAccount: () -> Unit,
    onResetSavedConfig: () -> Unit
) {
    var managerUrl by remember(state.managerUrl) {
        mutableStateOf(state.managerUrl.ifBlank { HearthProtocol.DEFAULT_MANAGER_URL })
    }
    var phone by remember(state.addingAccount) { mutableStateOf("") }
    var passcode by remember(state.addingAccount) { mutableStateOf("") }
    var displayName by remember(state.addingAccount) { mutableStateOf("") }
    var password by remember(state.addingAccount) { mutableStateOf("") }
    var showAdvanced by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    var showResetAllConfirm by remember { mutableStateOf(false) }
    var reloginTarget by remember { mutableStateOf<SavedFamilyAccount?>(null) }
    var reloginPassword by remember { mutableStateOf("") }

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
                        text = if (state.addingAccount) "加入或切换新家庭" else "HearthChat 家庭私密聊天",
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
                                text = "已保存的家庭 (${state.savedAccounts.size}) · 点击进入",
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            state.savedAccounts.forEach { account ->
                                SavedAccountRow(
                                    account = account,
                                    isCurrent = account.accountKey == state.activeAccountKey && account.token.isNotBlank(),
                                    enabled = !state.loading,
                                    onSelect = {
                                        if (account.token.isNotBlank()) {
                                            onSwitchAccount(account.accountKey)
                                        } else if (account.serverUrl.isNotBlank() &&
                                            (account.phone.isNotBlank() || account.displayName.isNotBlank())
                                        ) {
                                            reloginPassword = ""
                                            reloginTarget = account
                                        }
                                    },
                                    onRemove = { onRemoveAccount(account.accountKey) }
                                )
                            }
                        }
                    }
                }
            }

            item {
                OutlinedCard(shape = RoundedCornerShape(16.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "口令码登录 / 加入家庭",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "输入授权手机号与 32 位口令码，管理端校验通过后将自动切换专属家庭域名并接入聊天室（管理员与家庭成员各自使用独立口令码）。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = phone,
                            onValueChange = {
                                phone = it
                                localError = null
                            },
                            label = { Text("授权手机号") },
                            placeholder = { Text("例如 13800138000") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        OutlinedTextField(
                            value = passcode,
                            onValueChange = {
                                passcode = it
                                localError = null
                            },
                            label = { Text("32 位口令码") },
                            placeholder = { Text("粘贴管理端或管理员发放的 32 位口令码") },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        OutlinedTextField(
                            value = displayName,
                            onValueChange = {
                                displayName = it
                                localError = null
                            },
                            label = { Text("聊天昵称（首次注册填写，已注册可留空）") },
                            placeholder = { Text("例如：爸爸、妈妈、小宝") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                localError = null
                            },
                            label = { Text("登录密码（至少 4 位）") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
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
                                text = "高级设置（管理端地址与连通测试）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(visible = showAdvanced) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = managerUrl,
                                    onValueChange = { managerUrl = it },
                                    label = { Text("管理端地址") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )
                                OutlinedButton(
                                    onClick = { onTestManagerHealth(managerUrl) },
                                    enabled = !state.loading,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("检测管理端状态 (/api/health)")
                                }
                            }
                        }

                        localError?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        Button(
                            onClick = {
                                val cleanPhone = HearthProtocol.normalizePhone(phone)
                                val cleanPasscode = HearthProtocol.normalizePasscode(passcode)
                                when {
                                    cleanPhone.length < 5 ->
                                        localError = "请输入有效的授权手机号（至少 5 位）"
                                    cleanPasscode.length < 8 ->
                                        localError = "请粘贴有效的 32 位口令码"
                                    password.length < 4 ->
                                        localError = "登录密码至少 4 位"
                                    else -> {
                                        localError = null
                                        onConnectWithPasscode(
                                            managerUrl,
                                            cleanPhone,
                                            cleanPasscode,
                                            displayName,
                                            password
                                        )
                                    }
                                }
                            },
                            enabled = !state.loading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (state.loading) "验证并连接家庭中..." else "验证口令码并进入家庭")
                        }
                    }
                }
            }

            if (state.serverUrl.isNotBlank() || state.savedAccounts.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { showResetAllConfirm = true },
                            enabled = !state.loading
                        ) {
                            Text("清除全部已保存家庭与密钥", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    reloginTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { reloginTarget = null },
            title = {
                Text(
                    text = "重新登录 ${target.familyName.ifBlank { target.serverUrl }}",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "账号：${target.displayName.ifBlank { target.phone }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = reloginPassword,
                        onValueChange = { reloginPassword = it },
                        label = { Text("请输入登录密码") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val pwd = reloginPassword
                        val acc = target
                        reloginTarget = null
                        onReloginSavedAccount(acc, pwd)
                    },
                    enabled = !state.loading && reloginPassword.length >= 4
                ) { Text("登录") }
            },
            dismissButton = {
                TextButton(onClick = { reloginTarget = null }) { Text("取消") }
            }
        )
    }

    if (showResetAllConfirm) {
        AlertDialog(
            onDismissRequest = { showResetAllConfirm = false },
            title = { Text("清除全部已保存家庭？") },
            text = {
                Text(
                    text = "此操作会清除本机保存的全部 ${state.savedAccounts.size} 个家庭账号、连接域名与本地会话密钥，确定继续吗？",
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
private fun RoomsScreen(
    state: ChatUiState,
    onOpenRoom: (RoomDto) -> Unit,
    onCreateRoom: (String, String) -> Unit,
    onChangePin: (String, String) -> Unit,
    onUpdatePassphrase: (String) -> Unit,
    onOpenAdminConsole: () -> Unit,
    onSwitchAccount: (String) -> Unit,
    onReloginSavedAccount: (SavedFamilyAccount, String) -> Unit,
    onStartAddAccount: () -> Unit,
    onRemoveAccount: (String) -> Unit,
    onLogout: () -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showAccountSwitcherDialog by remember { mutableStateOf(false) }
    var reloginTarget by remember { mutableStateOf<SavedFamilyAccount?>(null) }
    var reloginPassword by remember { mutableStateOf("") }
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
                            Text("授权")
                        }
                    }
                    IconButton(onClick = { showAccountSwitcherDialog = true }) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = "切换家庭与账号")
                    }
                    IconButton(onClick = { showSecurityDialog = true }) {
                        Icon(Icons.Default.Key, contentDescription = "修改密码与安全设置")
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
            title = { Text("账号安全设置") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = securityTab == 0,
                            onClick = { securityTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                        ) { Text("修改登录密码") }
                        SegmentedButton(
                            selected = securityTab == 1,
                            onClick = { securityTab = 1 },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                        ) { Text("端到端密钥") }
                    }
                    if (securityTab == 0) {
                        OutlinedTextField(
                            value = currentPin,
                            onValueChange = { currentPin = it },
                            label = { Text("当前登录密码") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = newPin,
                            onValueChange = { newPin = it },
                            label = { Text("新登录密码（至少 4 位）") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true
                        )
                    } else {
                        Text(
                            text = "本机端到端加密密钥在登录时自动从家庭后端同步；一般无需手动修改。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = newPassphrase,
                            onValueChange = { newPassphrase = it },
                            label = { Text("端到端加密密钥（至少 4 位）") },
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
                    ) { Text("确认修改") }
                } else {
                    TextButton(
                        onClick = {
                            if (newPassphrase.trim().length >= 4) {
                                onUpdatePassphrase(newPassphrase)
                                showSecurityDialog = false
                            }
                        },
                        enabled = newPassphrase.trim().length >= 4
                    ) { Text("更新密钥") }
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
                        text = "点击已保存的家庭即可切换，或点击下方按钮使用新口令码加入家庭。",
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
                                    if (account.token.isNotBlank()) {
                                        onSwitchAccount(account.accountKey)
                                    } else if (account.serverUrl.isNotBlank()) {
                                        reloginPassword = ""
                                        reloginTarget = account
                                    }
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
                    Text("加入新家庭")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccountSwitcherDialog = false }) {
                    Text("关闭")
                }
            }
        )
    }

    reloginTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { reloginTarget = null },
            title = { Text("重新登录 ${target.familyName.ifBlank { target.serverUrl }}", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = reloginPassword,
                    onValueChange = { reloginPassword = it },
                    label = { Text("请输入登录密码") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val pwd = reloginPassword
                        val acc = target
                        reloginTarget = null
                        onReloginSavedAccount(acc, pwd)
                    },
                    enabled = !state.loading && reloginPassword.length >= 4
                ) { Text("登录") }
            },
            dismissButton = {
                TextButton(onClick = { reloginTarget = null }) { Text("取消") }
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
        append(account.displayName.ifBlank { account.phone.ifBlank { "待完成登录" } })
        if (account.roleLabel.isNotBlank()) append(" · ${account.roleLabel}")
        if (account.isAdmin) append(" (管理员)")
        if (account.token.isBlank()) append(" · 需验证密码")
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
    onResyncPhone: (String) -> Unit,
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
                        Text("管理员成员授权中心", fontWeight = FontWeight.Bold)
                        Text(
                            text = "仅家庭管理员可见 · 生成成员专属 32 位口令码并同步管理端",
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
                                text = "${overview.familyName} · 管理员控制台",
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
                                text = "成员 ${overview.memberCount} · 已授权 ${overview.authorizedPhones.size} · 频道 ${overview.roomCount} · 密文 ${overview.messageCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                    }
                }

                item {
                    OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("授权家庭成员手机号并生成 32 位口令码", fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "为每位家人生成独立 32 位口令码（与管理员口令完全隔离），自动保存至家庭后端并同步到管理端。把「手机号 + 口令码」发给家人即可注册登录。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            OutlinedTextField(
                                value = authPhoneInput,
                                onValueChange = { authPhoneInput = it },
                                label = { Text("家人手机号") },
                                placeholder = { Text("例如 13612345678") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = authNoteInput,
                                onValueChange = { authNoteInput = it },
                                label = { Text("成员称呼备注（可选，如 妈妈）") },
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
                                Text("授权并生成 32 位口令码")
                            }

                            state.latestAuthorizedPhone?.let { latest ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFFF0FDF4),
                                    border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "最新生成：${latest.phone}",
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF166534)
                                            )
                                            Text(
                                                text = if (latest.syncedToManager) "已同步管理端" else "待同步管理端",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (latest.syncedToManager) Color(0xFF15803D) else Color(0xFFB45309)
                                            )
                                        }
                                        Text(
                                            text = latest.passcode,
                                            fontFamily = FontFamily.Monospace,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF0F172A)
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    val copyText = "手机号：${latest.phone}\n32位口令码：${latest.passcode}"
                                                    clipboard.setText(AnnotatedString(copyText))
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("复制手机号+口令码")
                                            }
                                            if (!latest.syncedToManager) {
                                                OutlinedButton(
                                                    onClick = { onResyncPhone(latest.phone) },
                                                    enabled = !state.loading
                                                ) {
                                                    Text("重新同步")
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (overview.authorizedPhones.isNotEmpty()) {
                                HorizontalDivider()
                                Text(
                                    text = "已授权成员白名单 (${overview.authorizedPhones.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val normAdminPhone = HearthProtocol.normalizePhone(
                                    state.serverInfo?.authorizedAdminAccount.orEmpty()
                                )
                                overview.authorizedPhones.forEach { entry ->
                                    val isAdminPhone = normAdminPhone.isNotBlank() &&
                                        HearthProtocol.normalizePhone(entry.phone) == normAdminPhone
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Text(
                                                        text = if (isAdminPhone) "${entry.phone}（管理员）" else entry.phone,
                                                        fontFamily = FontFamily.Monospace,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    if (!isAdminPhone) {
                                                        Text(
                                                            text = if (entry.syncedToManager) "已同步管理端" else "待同步",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (entry.syncedToManager) Color(0xFF15803D) else Color(0xFFB45309)
                                                        )
                                                    }
                                                }
                                                val noteText = if (entry.note.isNotBlank()) "${entry.note} · " else ""
                                                val statusText = if (!entry.usedByDisplayName.isNullOrBlank()) {
                                                    "已绑定昵称：${entry.usedByDisplayName}"
                                                } else {
                                                    "待家人首次登录激活"
                                                }
                                                Text(
                                                    text = "$noteText$statusText",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (!isAdminPhone && entry.passcode.isNotBlank()) {
                                                    Text(
                                                        text = "口令：${entry.passcode}",
                                                        fontFamily = FontFamily.Monospace,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                            if (!isAdminPhone) {
                                                Row {
                                                    if (entry.passcode.isNotBlank()) {
                                                        IconButton(
                                                            onClick = {
                                                                val copyText = "手机号：${entry.phone}\n32位口令码：${entry.passcode}"
                                                                clipboard.setText(AnnotatedString(copyText))
                                                            }
                                                        ) {
                                                            Icon(
                                                                Icons.Default.ContentCopy,
                                                                contentDescription = "复制成员手机号与口令码"
                                                            )
                                                        }
                                                    }
                                                    if (!entry.syncedToManager) {
                                                        IconButton(
                                                            onClick = { onResyncPhone(entry.phone) },
                                                            enabled = !state.loading
                                                        ) {
                                                            Icon(
                                                                Icons.Default.Refresh,
                                                                contentDescription = "重新同步管理端",
                                                                tint = Color(0xFFB45309)
                                                            )
                                                        }
                                                    }
                                                    IconButton(
                                                        onClick = { onRevokeAuthorizedPhone(entry.phone) },
                                                        enabled = !state.loading
                                                    ) {
                                                        Icon(
                                                            Icons.Default.Delete,
                                                            contentDescription = "撤销手机号授权",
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
                                    text = "家人全部进群后建议开启，锁定期间即使已有口令码的未注册手机号也无法新注册",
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
                                Icon(Icons.Default.LockReset, contentDescription = "重置登录密码")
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
            title = { Text("重置「${member.displayName}」的登录密码") },
            text = {
                OutlinedTextField(
                    value = newPinInput,
                    onValueChange = { newPinInput = it },
                    label = { Text("新登录密码（至少 4 位）") },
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
            text = { Text("移除后该成员将立即下线，同时从后端和管理端撤销其授权口令。", style = MaterialTheme.typography.bodySmall) },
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
                        Icon(Icons.Default.Key, contentDescription = "端到端密钥设置")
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
                            text = "部分消息提示解密失败，可能是本机端到端密钥不同步。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF92400E),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "设置密钥",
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
            title = { Text("更新本机端到端加密密钥") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "登录时系统已自动同步密钥，仅在异常解密失败时才需手动核对更新。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newPassphrase,
                        onValueChange = { newPassphrase = it },
                        label = { Text("端到端加密密钥") },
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
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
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
