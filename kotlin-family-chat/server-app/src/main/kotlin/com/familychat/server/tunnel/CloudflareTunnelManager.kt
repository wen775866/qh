package com.familychat.server.tunnel

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

enum class TunnelKind(val label: String) {
    NONE("未开启"),
    DEDICATED("家庭专属隧道 (HTTP/2)")
}

data class TunnelRuntimeState(
    val binaryAvailable: Boolean = false,
    val running: Boolean = false,
    val reconnecting: Boolean = false,
    val reconnectAttempt: Int = 0,
    val kind: TunnelKind = TunnelKind.NONE,
    val publicUrl: String? = null,
    val boundDomain: String = "",
    val protocol: String = "http2",
    val vpnWarning: String? = null,
    val recentLogs: List<String> = emptyList(),
    val error: String? = null
)

/**
 * Manages the embedded Cloudflare Tunnel (cloudflared) process packaged inside
 * nativeLibraryDir as libcloudflared.so. Defaults to HTTP/2 (--protocol http2)
 * for reliable residential broadband traversal with automatic exponential-backoff reconnect.
 */
class CloudflareTunnelManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(
        TunnelRuntimeState(
            binaryAvailable = resolveBinary().exists(),
            vpnWarning = detectActiveVpnWarning()
        )
    )
    val state: StateFlow<TunnelRuntimeState> = _state.asStateFlow()

    private var process: Process? = null
    private var logJob: Job? = null
    private var reconnectJob: Job? = null
    @Volatile
    private var shouldStayRunning: Boolean = false
    private var activeToken: String = ""
    private var activeDomain: String = ""
    private var activeKind: TunnelKind = TunnelKind.NONE

    fun resolveBinary(): File {
        return File(context.applicationInfo.nativeLibraryDir, "libcloudflared.so")
    }

    fun refreshVpnStatus() {
        _state.value = _state.value.copy(vpnWarning = detectActiveVpnWarning())
    }

    private fun detectActiveVpnWarning(): String? {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return null
            val active = cm.activeNetwork ?: return null
            val caps = cm.getNetworkCapabilities(active) ?: return null
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                "检测到当前手机开启了系统 VPN/代理，建议关闭代理后再运行服务端以防 Cloudflare 隧道断连"
            } else {
                null
            }
        }.getOrNull()
    }

    fun start(
        tunnelToken: String,
        customDomain: String = "",
        kind: TunnelKind = TunnelKind.DEDICATED
    ) {
        stopInternal(keepReconnect = false)
        activeToken = tunnelToken.trim()
        activeDomain = customDomain.trim()
        activeKind = kind
        shouldStayRunning = activeToken.isNotBlank() && activeKind != TunnelKind.NONE
        launchProcess(attempt = 0)
    }

    private fun launchProcess(attempt: Int) {
        val vpnHint = detectActiveVpnWarning()
        val binary = resolveBinary()
        if (!binary.exists()) {
            shouldStayRunning = false
            _state.value = _state.value.copy(
                binaryAvailable = false,
                running = false,
                reconnecting = false,
                reconnectAttempt = 0,
                kind = TunnelKind.NONE,
                vpnWarning = vpnHint,
                error = "未找到内置隧道组件 libcloudflared.so（仅 arm64-v8a 构建版本包含）"
            )
            return
        }

        val cleanToken = activeToken
        if (cleanToken.isBlank()) {
            shouldStayRunning = false
            _state.value = _state.value.copy(
                running = false,
                reconnecting = false,
                reconnectAttempt = 0,
                kind = TunnelKind.NONE,
                vpnWarning = vpnHint,
                error = "隧道 Token 为空，请扫描前端二维码或粘贴配置包"
            )
            return
        }

        val command = listOf(
            binary.absolutePath,
            "tunnel",
            "--no-autoupdate",
            "--protocol",
            "http2",
            "run",
            "--token",
            cleanToken
        )

        runCatching {
            val pb = ProcessBuilder(command).redirectErrorStream(true)
            pb.environment()["HOME"] = context.filesDir.absolutePath
            pb.environment()["TMPDIR"] = context.cacheDir.absolutePath
            val started = pb.start()
            process = started

            val resolvedUrl = activeDomain.takeIf { it.isNotBlank() }?.let {
                normalizeHttpsDomain(it)
            }

            val startLog = if (attempt == 0) {
                "Cloudflare Tunnel [${activeKind.label}] 已以 HTTP/2 协议启动"
            } else {
                "第 $attempt 次自动重连成功，隧道已恢复 (HTTP/2)"
            }
            val priorLogs = if (attempt == 0) emptyList() else _state.value.recentLogs

            _state.value = TunnelRuntimeState(
                binaryAvailable = true,
                running = true,
                reconnecting = false,
                reconnectAttempt = attempt,
                kind = activeKind,
                publicUrl = resolvedUrl,
                boundDomain = activeDomain,
                protocol = "http2",
                vpnWarning = vpnHint,
                recentLogs = (priorLogs + startLog).takeLast(30),
                error = null
            )

            logJob = scope.launch(Dispatchers.IO) {
                var dnsHint: String? = null
                val reader = BufferedReader(InputStreamReader(started.inputStream))
                while (isActive) {
                    val line = reader.readLine() ?: break
                    if (dnsHint == null && (line.contains("resolv.conf") || line.contains("[::1]:53") || line.contains("127.0.0.1:53"))) {
                        dnsHint = "检测到非 Root 安卓设备无 /etc/resolv.conf 导致标准 Linux cloudflared DNS 解析失败，如需真机长稳穿透请使用带 Android DNS 补丁的 arm64 静态二进制。"
                    }
                    val current = _state.value
                    val updatedLogs = (current.recentLogs + line).takeLast(30)
                    _state.value = current.copy(
                        recentLogs = updatedLogs,
                        error = dnsHint ?: current.error
                    )
                }
                val exitCode = runCatching { started.waitFor() }.getOrDefault(-1)
                if (shouldStayRunning && isActive) {
                    val nextAttempt = attempt + 1
                    val backoffMs = (3_000L * (1L shl (nextAttempt - 1).coerceAtMost(4))).coerceAtMost(30_000L)
                    val cur = _state.value
                    _state.value = cur.copy(
                        running = false,
                        reconnecting = true,
                        reconnectAttempt = nextAttempt,
                        kind = TunnelKind.NONE,
                        recentLogs = (cur.recentLogs + "隧道进程退出 (code=$exitCode)，${backoffMs / 1000}s 后自动重连...").takeLast(30),
                        error = dnsHint ?: "隧道意外断开 (code=$exitCode)，正在第 $nextAttempt 次重连..."
                    )
                    reconnectJob?.cancel()
                    reconnectJob = scope.launch(Dispatchers.IO) {
                        delay(backoffMs)
                        if (shouldStayRunning && isActive) {
                            launchProcess(nextAttempt)
                        }
                    }
                } else if (_state.value.running) {
                    _state.value = _state.value.copy(
                        running = false,
                        reconnecting = false,
                        kind = TunnelKind.NONE,
                        error = dnsHint ?: "隧道进程已退出 (code=$exitCode)"
                    )
                }
            }
        }.onFailure { err ->
            if (shouldStayRunning) {
                val nextAttempt = attempt + 1
                val backoffMs = (3_000L * (1L shl (nextAttempt - 1).coerceAtMost(4))).coerceAtMost(30_000L)
                val cur = _state.value
                _state.value = cur.copy(
                    running = false,
                    reconnecting = true,
                    reconnectAttempt = nextAttempt,
                    kind = TunnelKind.NONE,
                    vpnWarning = vpnHint,
                    error = "${err.message ?: "启动失败"}，${backoffMs / 1000}s 后重试"
                )
                reconnectJob?.cancel()
                reconnectJob = scope.launch(Dispatchers.IO) {
                    delay(backoffMs)
                    if (shouldStayRunning && isActive) {
                        launchProcess(nextAttempt)
                    }
                }
            } else {
                _state.value = _state.value.copy(
                    running = false,
                    reconnecting = false,
                    kind = TunnelKind.NONE,
                    vpnWarning = vpnHint,
                    error = err.message ?: "启动 Cloudflare Tunnel 失败"
                )
            }
        }
    }

    fun stop() {
        stopInternal(keepReconnect = false)
    }

    private fun stopInternal(keepReconnect: Boolean) {
        if (!keepReconnect) {
            shouldStayRunning = false
            reconnectJob?.cancel()
            reconnectJob = null
        }
        logJob?.cancel()
        logJob = null
        process?.let { proc ->
            runCatching { proc.destroy() }
            runCatching {
                if (proc.isAlive) proc.destroyForcibly()
            }
        }
        process = null
        _state.value = _state.value.copy(
            running = false,
            reconnecting = false,
            reconnectAttempt = 0,
            kind = TunnelKind.NONE,
            publicUrl = null,
            vpnWarning = detectActiveVpnWarning()
        )
    }

    private fun normalizeHttpsDomain(domain: String): String {
        val cleaned = domain.trim().removeSuffix("/")
        return when {
            cleaned.startsWith("https://", ignoreCase = true) -> cleaned
            cleaned.startsWith("http://", ignoreCase = true) -> "https://" + cleaned.substring(7)
            else -> "https://$cleaned"
        }
    }
}
