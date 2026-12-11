package com.familychat.shared

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.util.Base64

object HearthProtocol {
    const val DEFAULT_PORT = 3000
    const val DEFAULT_MANAGER_URL = "https://v0v0.cc.cd"
    const val BUNDLE_PREFIX = "HEARTH1:"
    const val JOIN_BUNDLE_PREFIX = "JOIN1:"

    fun normalizePhone(raw: String): String = raw.trim().replace(Regex("[\\s-]+"), "")
}

@Serializable
data class ServerInfoDto(
    val familyName: String,
    val version: String = "1.4.0",
    val memberCount: Int,
    val roomCount: Int,
    val familyId: String = "",
    val authorizedAdminAccount: String = "",
    val paired: Boolean = false,
    val adminRegistered: Boolean = false,
    val registrationLocked: Boolean = false
)

@Serializable
data class AuthorizedPhoneDto(
    val phone: String,
    val note: String = "",
    val createdAt: Long = 0L,
    val usedByMemberId: String? = null,
    val usedByDisplayName: String? = null
)

@Serializable
data class AdminAuthorizePhoneRequest(
    val phone: String,
    val note: String = ""
)

@Serializable
data class AdminOverviewDto(
    val familyName: String,
    val familyId: String,
    val registrationLocked: Boolean,
    val authorizedAdminAccount: String,
    val memberCount: Int,
    val roomCount: Int,
    val messageCount: Int,
    val authorizedPhones: List<AuthorizedPhoneDto> = emptyList()
)

@Serializable
data class AdminResetPinRequest(
    val newPin: String
)

@Serializable
data class AdminToggleLockRequest(
    val locked: Boolean
)

@Serializable
data class RegisterRequest(
    val displayName: String,
    val pin: String,
    val phone: String = "",
    val roleLabel: String = "家人",
    val expectedFamilyId: String = ""
)

@Serializable
data class LoginRequest(
    val displayName: String = "",
    val pin: String,
    val account: String = "",
    val expectedFamilyId: String = ""
)

@Serializable
data class ChangePinRequest(
    val currentPin: String,
    val newPin: String
)

@Serializable
data class AuthResponse(
    val token: String,
    val user: MemberDto,
    val familyId: String = ""
)

@Serializable
data class MemberDto(
    val id: String,
    val displayName: String,
    val roleLabel: String,
    val phone: String = "",
    val online: Boolean = false,
    val isAdmin: Boolean = false
)

@Serializable
data class RoomDto(
    val id: String,
    val name: String,
    val description: String,
    val createdAt: Long,
    val lastMessagePreview: String? = null,
    val lastMessageAt: Long? = null
)

@Serializable
data class CreateRoomRequest(
    val name: String,
    val description: String = ""
)

@Serializable
data class MessageDto(
    val id: String,
    val roomId: String,
    val senderId: String,
    val senderName: String,
    val senderRole: String,
    val ciphertext: String,
    val iv: String,
    val createdAt: Long
)

@Serializable
data class ErrorResponse(
    val error: String
)

// --- TunnelOps (Cloudflare Pages + Functions + Durable Object) 管理端对接协议 ---

@Serializable
data class TunnelOpsLoginRequest(
    val phone: String
)

@Serializable
data class TunnelOpsCommands(
    val cli: String = "",
    val docker: String = ""
)

@Serializable
data class TunnelOpsLoginResponse(
    val ok: Boolean = false,
    val phone: String = "",
    val domain: String = "",
    val url: String = "",
    val tunnelId: String = "",
    val token: String = "",
    val expiresAt: Long? = null,
    val commands: TunnelOpsCommands? = null,
    val error: String = ""
)

@Serializable
data class TunnelOpsHealthResponse(
    val ok: Boolean = false,
    val authStoreBound: Boolean = false
)

@Serializable
data class BackendProvisionPayload(
    val familyId: String = "",
    val authorizedAccount: String = "",
    val tunnelDomain: String = "",
    val tunnelToken: String = "",
    val expiresAt: Long? = null
)

@Serializable
private data class FlexibleProvisionJson(
    val familyId: String = "",
    val tunnelId: String = "",
    val authorizedAccount: String = "",
    val phone: String = "",
    val tunnelDomain: String = "",
    val url: String = "",
    val domain: String = "",
    val tunnelToken: String = "",
    val token: String = "",
    val expiresAt: Long? = null
) {
    fun toPayload(): BackendProvisionPayload {
        val resolvedDomain = tunnelDomain.ifBlank { url }.ifBlank {
            if (domain.isNotBlank()) "https://${domain.removePrefix("https://").removePrefix("http://")}" else ""
        }
        return BackendProvisionPayload(
            familyId = familyId.ifBlank { tunnelId },
            authorizedAccount = authorizedAccount.ifBlank { phone },
            tunnelDomain = resolvedDomain,
            tunnelToken = tunnelToken.ifBlank { token },
            expiresAt = expiresAt
        )
    }
}

/**
 * Encodes & parses pairing credentials copied from Frontend APK to Backend APK.
 * Supports:
 * 1) "HEARTH1:<base64url-json>" (recommended one-click bundle containing token + url + phone + tunnelId)
 * 2) Raw JSON (both BackendProvisionPayload and raw TunnelOps /api/external/login response)
 * 3) CLI / Docker command containing "--token <TOKEN>" (e.g. commands.cli / commands.docker)
 * 4) Plain Cloudflare Tunnel Token (e.g. "eyJhIjoi...")
 */
object PairingBundleCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    private val cliTokenRegex = Regex("""--token\s+([^\s"']+)""")

    fun encode(payload: BackendProvisionPayload): String {
        val raw = json.encodeToString(payload)
        val b64 = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(raw.toByteArray(StandardCharsets.UTF_8))
        return "${HearthProtocol.BUNDLE_PREFIX}$b64"
    }

    fun decode(rawInput: String): BackendProvisionPayload? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null

        if (trimmed.startsWith(HearthProtocol.BUNDLE_PREFIX, ignoreCase = true)) {
            val encoded = trimmed.substring(HearthProtocol.BUNDLE_PREFIX.length).trim()
            return runCatching {
                val decoded = String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8)
                json.decodeFromString<FlexibleProvisionJson>(decoded).toPayload()
            }.getOrNull()
        }

        if (trimmed.startsWith("{")) {
            return runCatching {
                json.decodeFromString<FlexibleProvisionJson>(trimmed).toPayload()
            }.getOrNull()
        }

        val cliMatch = cliTokenRegex.find(trimmed)
        if (cliMatch != null) {
            return BackendProvisionPayload(tunnelToken = cliMatch.groupValues[1].trim())
        }

        // Plain Cloudflare Tunnel Token pasted directly (single-line base64/JWT-like token)
        val looksLikeToken = trimmed.length >= 16 &&
            !trimmed.any { it.isWhitespace() } &&
            trimmed.all { it.isLetterOrDigit() || it in "-_.=+/:" }
        return if (looksLikeToken) {
            BackendProvisionPayload(tunnelToken = trimmed)
        } else {
            null
        }
    }
}

/**
 * Invite payload generated by the family Admin's Frontend APK for other family members
 * to scan. Intentionally NEVER includes tunnelToken so tunnel credentials stay strictly
 * between the Admin's initial setup and the idle home Backend phone.
 */
@Serializable
data class FamilyInvitePayload(
    val serverUrl: String = "",
    val familyId: String = "",
    val familyName: String = ""
)

object FamilyInviteCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    fun encode(payload: FamilyInvitePayload): String {
        val raw = json.encodeToString(payload)
        val b64 = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(raw.toByteArray(StandardCharsets.UTF_8))
        return "${HearthProtocol.JOIN_BUNDLE_PREFIX}$b64"
    }

    fun decode(rawInput: String): FamilyInvitePayload? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null

        if (trimmed.startsWith(HearthProtocol.JOIN_BUNDLE_PREFIX, ignoreCase = true)) {
            val encoded = trimmed.substring(HearthProtocol.JOIN_BUNDLE_PREFIX.length).trim()
            return runCatching {
                val decoded = String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8)
                json.decodeFromString<FamilyInvitePayload>(decoded)
            }.getOrNull()
        }

        if (trimmed.startsWith("{")) {
            return runCatching {
                json.decodeFromString<FamilyInvitePayload>(trimmed)
            }.getOrNull()?.takeIf { it.serverUrl.isNotBlank() }
        }

        if (trimmed.startsWith("https://", ignoreCase = true)) {
            return FamilyInvitePayload(serverUrl = trimmed)
        }
        return null
    }
}

@Serializable
sealed interface WsClientFrame {
    @Serializable
    @SerialName("send_message")
    data class SendMessage(
        val roomId: String,
        val ciphertext: String,
        val iv: String,
        val clientMessageId: String
    ) : WsClientFrame

    @Serializable
    @SerialName("ping")
    data class Ping(val timestamp: Long) : WsClientFrame
}

@Serializable
sealed interface WsServerFrame {
    @Serializable
    @SerialName("new_message")
    data class NewMessage(val message: MessageDto) : WsServerFrame

    @Serializable
    @SerialName("room_created")
    data class RoomCreated(val room: RoomDto) : WsServerFrame

    @Serializable
    @SerialName("presence")
    data class Presence(val onlineMembers: List<MemberDto>) : WsServerFrame

    @Serializable
    @SerialName("pong")
    data class Pong(val timestamp: Long) : WsServerFrame

    @Serializable
    @SerialName("error")
    data class ErrorFrame(val reason: String) : WsServerFrame
}
