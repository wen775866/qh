'use client';

import { useState, useRef, useEffect, useMemo, useSyncExternalStore } from 'react';
import QRCode from 'qrcode';
import {
  ArrowLeft,
  ArrowLeftRight,
  Lock,
  Plus,
  Send,
  LogOut,
  Check,
  CheckCircle2,
  KeyRound,
  Copy,
  ShieldCheck,
  X,
  QrCode,
  Trash2,
  UserPlus,
  Search,
  Eye,
  EyeOff,
  ChevronRight,
  Users,
  MessageSquare,
} from 'lucide-react';

export interface AuthorizedPhoneEntry {
  phone: string;
  note?: string;
  usedByMemberId?: string | null;
  usedByDisplayName?: string | null;
  createdAt: number;
}

export interface FamilyMember {
  id: string;
  phone?: string;
  displayName: string;
  roleLabel: string;
  online: boolean;
  pin: string;
  isAdmin?: boolean;
}

export interface ChatRoom {
  id: string;
  name: string;
  description: string;
  createdAt: number;
}

export interface ChatMessage {
  id: string;
  roomId: string;
  senderId: string;
  senderName: string;
  senderRole: string;
  plaintext: string;
  ciphertextPreview: string;
  ivPreview: string;
  createdAt: number;
}

export interface ServerState {
  running: boolean;
  familyName: string;
  port: number;
  tunnelKind: 'none' | 'dedicated';
  tunnelProtocol: 'http2';
  tunnelRunning: boolean;
  tunnelPublicUrl: string | null;
  tunnelToken: string;
  managerUrl: string;
  paired: boolean;
  boundFamilyId: string;
  authorizedAdminAccount: string;
  registrationLocked: boolean;
  authorizedPhones?: AuthorizedPhoneEntry[];
}

export interface SavedFrontendAccount {
  accountKey: string;
  familyKey: string;
  familyId: string;
  familyName: string;
  serverUrl: string;
  userId: string;
  phone?: string;
  displayName: string;
  roleLabel: string;
  isAdmin: boolean;
  passphrase: string;
}

export interface AvailableFamilyInvite {
  familyKey: string;
  familyId: string;
  familyName: string;
  serverUrl: string;
  authorizedCount: number;
  payload: string;
}

type ClientScreenMode = 'chat' | 'admin' | 'connect' | 'handoff' | 'auth';

interface PendingHandoff {
  familyId: string;
  authorizedAccount: string;
  targetDomain: string;
  tunnelToken: string;
  pairingBundle: string;
}

interface FrontendChatViewProps {
  familyKey: string;
  server: ServerState;
  members: FamilyMember[];
  rooms: ChatRoom[];
  messages: ChatMessage[];
  currentUserId: string;
  authorizedAccounts: string[];
  savedAccounts: SavedFrontendAccount[];
  activeAccountKey: string;
  activePassphrase?: string;
  availableFamilyInvites: AvailableFamilyInvite[];
  latestFamilyInvitePayload: string;
  onSelectUser: (userId: string) => void;
  onSwitchSavedAccount: (accountKey: string) => void;
  onRemoveSavedAccount: (accountKey: string) => void;
  onUpdatePassphrase: (passphrase: string) => void;
  onConnectTargetFamily: (params: {
    serverUrl: string;
    expectedFamilyId?: string;
  }) =>
    | { ok: true; familyKey: string; server: ServerState; needsAdminActivation: boolean }
    | { ok: false; error: string };
  onManagerAuth: (
    managerUrl: string,
    phone: string
  ) =>
    | { ok: false; error: string }
    | {
        ok: true;
        familyId: string;
        authorizedAccount: string;
        targetDomain: string;
        tunnelToken: string;
        pairingBundle: string;
        expiresAt: number | null;
      };
  onCopyToClipboard: (text: string) => void;
  onRegisterMember: (
    targetFamilyKey: string,
    phone: string,
    displayName: string,
    roleLabel: string,
    pin: string,
    passphrase: string
  ) => string | null;
  onLoginMember: (
    targetFamilyKey: string,
    account: string,
    pin: string,
    passphrase: string
  ) => string | null;
  onChangePin: (userId: string, currentPin: string, newPin: string) => string | null;
  onCreateRoom: (name: string, description: string) => void;
  onSendMessage: (roomId: string, text: string, passphrase: string) => void;
  onAuthorizePhone: (phone: string, note: string) => string | null;
  onRevokeAuthorizedPhone: (phone: string) => void;
  onToggleRegistrationLock: (locked: boolean) => void;
  onAdminResetMemberPin: (memberId: string, newPin: string) => void;
  onAdminRemoveMember: (memberId: string) => void;
}

const emptySubscribe = () => () => {};

function useIsHydrated(): boolean {
  return useSyncExternalStore(
    emptySubscribe,
    () => true,
    () => false
  );
}

function formatTime(ts: number, hydrated: boolean): string {
  const date = new Date(ts);
  const hh = String(hydrated ? date.getHours() : date.getUTCHours()).padStart(2, '0');
  const mm = String(hydrated ? date.getMinutes() : date.getUTCMinutes()).padStart(2, '0');
  return `${hh}:${mm}`;
}

function PairingQrSvg({ value, size = 192 }: { value: string; size?: number }) {
  const qrGeometry = useMemo(() => {
    if (!value) return null;
    try {
      const qr = QRCode.create(value, { errorCorrectionLevel: 'M' });
      const count = qr.modules.size;
      const quiet = 2;
      const total = count + quiet * 2;
      const parts: string[] = [];
      for (let r = 0; r < count; r += 1) {
        for (let c = 0; c < count; c += 1) {
          if (qr.modules.get(r, c)) {
            parts.push(`M${c + quiet},${r + quiet}h1v1h-1z`);
          }
        }
      }
      return { total, path: parts.join('') };
    } catch {
      return null;
    }
  }, [value]);

  if (!qrGeometry) return null;

  return (
    <svg
      width={size}
      height={size}
      viewBox={`0 0 ${qrGeometry.total} ${qrGeometry.total}`}
      shapeRendering="crispEdges"
      role="img"
      aria-label="家庭隧道配对二维码"
      className="block rounded-lg bg-white"
    >
      <rect width={qrGeometry.total} height={qrGeometry.total} fill="#ffffff" />
      <path d={qrGeometry.path} fill="#0f172a" />
    </svg>
  );
}

function decodeFamilyInvite(raw: string): {
  serverUrl: string;
  familyId: string;
  familyName: string;
} | null {
  const trimmed = raw.trim();
  if (!trimmed) return null;
  const mapObj = (obj: Record<string, unknown>) => {
    const serverUrl = typeof obj.serverUrl === 'string' ? obj.serverUrl.trim() : '';
    if (!serverUrl) return null;
    return {
      serverUrl,
      familyId: typeof obj.familyId === 'string' ? obj.familyId.trim() : '',
      familyName: typeof obj.familyName === 'string' ? obj.familyName.trim() : '',
    };
  };

  if (trimmed.toUpperCase().startsWith('JOIN1:')) {
    try {
      const b64 = trimmed.slice(6).trim().replace(/-/g, '+').replace(/_/g, '/');
      const pad = b64.length % 4 === 0 ? '' : '='.repeat(4 - (b64.length % 4));
      const binary = atob(b64 + pad);
      const bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0));
      return mapObj(JSON.parse(new TextDecoder().decode(bytes)) as Record<string, unknown>);
    } catch {
      return null;
    }
  }
  if (trimmed.startsWith('{')) {
    try {
      return mapObj(JSON.parse(trimmed) as Record<string, unknown>);
    } catch {
      return null;
    }
  }
  if (trimmed.toLowerCase().startsWith('https://')) {
    return { serverUrl: trimmed, familyId: '', familyName: '' };
  }
  return null;
}

function normalizePhone(raw: string): string {
  return raw.trim().replace(/[\s-]+/g, '');
}

function isMemberAdmin(member: FamilyMember | undefined, server: ServerState): boolean {
  if (!member) return false;
  if (member.isAdmin) return true;
  const adminAcc = server.authorizedAdminAccount?.trim();
  if (!adminAcc) return false;
  const normAdmin = normalizePhone(adminAcc).toLowerCase();
  return Boolean(member.phone) && normalizePhone(member.phone ?? '').toLowerCase() === normAdmin;
}

const INPUT_CLASS =
  'w-full min-h-[44px] px-3.5 py-2.5 text-sm bg-white border border-slate-200 rounded-xl text-slate-900 placeholder:text-slate-400 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-600 focus-visible:border-sky-600 transition-colors';

export default function FrontendChatView({
  familyKey,
  server,
  members,
  rooms,
  messages,
  currentUserId,
  authorizedAccounts,
  savedAccounts,
  activeAccountKey,
  activePassphrase,
  availableFamilyInvites,
  latestFamilyInvitePayload,
  onSelectUser,
  onSwitchSavedAccount,
  onRemoveSavedAccount,
  onUpdatePassphrase,
  onConnectTargetFamily,
  onManagerAuth,
  onCopyToClipboard,
  onRegisterMember,
  onLoginMember,
  onChangePin,
  onCreateRoom,
  onSendMessage,
  onAuthorizePhone,
  onRevokeAuthorizedPhone,
  onToggleRegistrationLock,
  onAdminResetMemberPin,
  onAdminRemoveMember,
}: FrontendChatViewProps) {
  const hydrated = useIsHydrated();
  const [screenMode, setScreenMode] = useState<ClientScreenMode>('chat');
  const [connectMethod, setConnectMethod] = useState<'join' | 'manager'>('join');
  const [addingAccount, setAddingAccount] = useState(false);
  const [showAccountSwitcher, setShowAccountSwitcher] = useState(false);
  const [pendingTarget, setPendingTarget] = useState<{
    familyKey: string;
    server: ServerState;
    needsAdminActivation: boolean;
  } | null>(null);
  const [activeRoomId, setActiveRoomId] = useState<string>(rooms[0]?.id ?? 'living-room');
  const [roomQuery, setRoomQuery] = useState('');
  const [showCipherInspector, setShowCipherInspector] = useState(false);
  const [mobileShowChat, setMobileShowChat] = useState(false);
  const [draft, setDraft] = useState('');
  const [passphrase, setPassphrase] = useState(activePassphrase ?? 'warm-home-2026');
  const [showAuthPassphraseEdit, setShowAuthPassphraseEdit] = useState(false);
  const [managerUrl, setManagerUrl] = useState(server.managerUrl);
  const [managerAccount, setManagerAccount] = useState(authorizedAccounts[0] ?? '13800138000');
  const [serverAddress, setServerAddress] = useState(server.tunnelPublicUrl ?? '');
  const [expectedFamilyId, setExpectedFamilyId] = useState(server.boundFamilyId);
  const [authorizedAccount, setAuthorizedAccount] = useState(server.authorizedAdminAccount);
  const [pendingHandoff, setPendingHandoff] = useState<PendingHandoff | null>(null);
  const [copiedType, setCopiedType] = useState<'bundle' | 'token' | 'join' | null>(null);
  const [showJoinScannerModal, setShowJoinScannerModal] = useState(false);
  const [joinScanInput, setJoinScanInput] = useState('');
  const [joinScanError, setJoinScanError] = useState<string | null>(null);
  const [showCreateRoom, setShowCreateRoom] = useState(false);
  const [newRoomName, setNewRoomName] = useState('');
  const [newRoomDesc, setNewRoomDesc] = useState('');
  const [showSecurityModal, setShowSecurityModal] = useState(false);
  const [securityModalTab, setSecurityModalTab] = useState<'pin' | 'passphrase'>('pin');
  const [pinCurrent, setPinCurrent] = useState('');
  const [pinNext, setPinNext] = useState('');
  const [pinModalMsg, setPinModalMsg] = useState<string | null>(null);
  const [passphraseDraft, setPassphraseDraft] = useState(passphrase);
  const [passphraseModalMsg, setPassphraseModalMsg] = useState<string | null>(null);

  // Admin Console member & phone allowlist modals
  const [adminResetTarget, setAdminResetTarget] = useState<FamilyMember | null>(null);
  const [adminResetPinVal, setAdminResetPinVal] = useState('');
  const [adminDeleteTarget, setAdminDeleteTarget] = useState<FamilyMember | null>(null);
  const [adminPhoneInput, setAdminPhoneInput] = useState('');
  const [adminPhoneNote, setAdminPhoneNote] = useState('');
  const [adminPhoneNotice, setAdminPhoneNotice] = useState<{ ok: boolean; text: string } | null>(null);

  // Auth screen state
  const [authTab, setAuthTab] = useState<'login' | 'register'>('login');
  const [authPhone, setAuthPhone] = useState('');
  const [authName, setAuthName] = useState(authorizedAccounts[0] ?? '');
  const [authRole, setAuthRole] = useState('家人');
  const [authPin, setAuthPin] = useState('');
  const [authConfirmPin, setAuthConfirmPin] = useState('');
  const [authError, setAuthError] = useState<string | null>(null);
  const [connectError, setConnectError] = useState<string | null>(null);
  const [handoffError, setHandoffError] = useState<string | null>(null);

  const [prevAccountKey, setPrevAccountKey] = useState(activeAccountKey);
  const [prevFamilyKey, setPrevFamilyKey] = useState(familyKey);

  if (activeAccountKey !== prevAccountKey) {
    setPrevAccountKey(activeAccountKey);
    setPassphrase(activePassphrase ?? 'warm-home-2026');
    setPassphraseDraft(activePassphrase ?? 'warm-home-2026');
    if (!activeAccountKey && savedAccounts.length === 0) {
      setShowAccountSwitcher(false);
      if (screenMode === 'chat') {
        setScreenMode('connect');
      }
    }
  }

  if (familyKey !== prevFamilyKey) {
    setPrevFamilyKey(familyKey);
    setActiveRoomId(rooms[0]?.id ?? 'living-room');
    setRoomQuery('');
    setShowSecurityModal(false);
    setShowCreateRoom(false);
  }

  const listEndRef = useRef<HTMLDivElement | null>(null);

  const currentUser = members.find((m) => m.id === currentUserId) ?? members[0];
  const isCurrentUserAdmin = isMemberAdmin(currentUser, server);
  const activeRoom = rooms.find((r) => r.id === activeRoomId) ?? rooms[0];
  const roomMessages = messages.filter((m) => m.roomId === activeRoom?.id);
  const onlineMembers = members.filter((m) => m.online);
  const filteredRooms = useMemo(() => {
    const q = roomQuery.trim().toLowerCase();
    if (!q) return rooms;
    return rooms.filter(
      (r) => r.name.toLowerCase().includes(q) || r.description.toLowerCase().includes(q)
    );
  }, [rooms, roomQuery]);

  const authTargetServer = pendingTarget?.server ?? server;
  const authTargetFamilyKey = pendingTarget?.familyKey ?? familyKey;
  const needsAdminActivation = Boolean(
    pendingTarget?.needsAdminActivation && authTargetServer.authorizedAdminAccount
  );

  useEffect(() => {
    listEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [roomMessages.length, activeRoom?.id]);

  const startAddAccountFlow = () => {
    setAddingAccount(true);
    setPendingTarget(null);
    setPendingHandoff(null);
    setConnectMethod('join');
    setServerAddress('');
    setExpectedFamilyId('');
    setAuthorizedAccount('');
    setPassphrase('');
    setShowAuthPassphraseEdit(false);
    setConnectError(null);
    setJoinScanError(null);
    setShowAccountSwitcher(false);
    setScreenMode('connect');
  };

  const triggerCopy = async (kind: 'bundle' | 'token' | 'join', value: string) => {
    onCopyToClipboard(value);
    try {
      await navigator.clipboard.writeText(value);
    } catch {
      // Fallback handled via onCopyToClipboard
    }
    setCopiedType(kind);
    setTimeout(() => setCopiedType((prev) => (prev === kind ? null : prev)), 1600);
  };

  const handleSend = () => {
    if (!server.running || !activeRoom || !draft.trim()) return;
    onSendMessage(activeRoom.id, draft.trim(), passphrase);
    setDraft('');
  };

  const applyJoinPayload = (rawQr: string): boolean => {
    const parsed = decodeFamilyInvite(rawQr);
    if (!parsed || !parsed.serverUrl) {
      setJoinScanError('未能从二维码或文本中识别有效的家庭专属 HTTPS 域名');
      return false;
    }
    if (parsed.serverUrl.toLowerCase().startsWith('http://')) {
      setJoinScanError('已取消局域网明文 HTTP 连接，请使用 HTTPS 专属家庭域名');
      return false;
    }
    const targetRes = onConnectTargetFamily({
      serverUrl: parsed.serverUrl,
      expectedFamilyId: parsed.familyId || undefined,
    });
    if (!targetRes.ok) {
      setJoinScanError(targetRes.error);
      return false;
    }
    setJoinScanError(null);
    setConnectError(null);
    setPendingTarget({
      familyKey: targetRes.familyKey,
      server: targetRes.server,
      needsAdminActivation: targetRes.needsAdminActivation,
    });
    setServerAddress(parsed.serverUrl);
    setExpectedFamilyId(targetRes.server.boundFamilyId);
    setAuthorizedAccount('');
    setAuthPhone('');
    setAuthName('');
    setAuthRole('家人');
    setAuthPin('');
    setAuthConfirmPin('');
    setAuthError(null);
    setAuthTab('register');
    setShowJoinScannerModal(false);
    setScreenMode('auth');
    return true;
  };

  const handleConnectSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (connectMethod === 'manager' && passphrase.trim().length < 4) {
      setConnectError('家庭共享加密口令至少需要 4 位');
      return;
    }

    if (connectMethod === 'manager') {
      if (!managerUrl.trim() || !managerAccount.trim()) {
        setConnectError('请填写管理端地址和 Bot 授权手机号');
        return;
      }
      const res = onManagerAuth(managerUrl, managerAccount);
      if (!res.ok) {
        setConnectError(res.error);
        return;
      }
      setServerAddress(res.targetDomain);
      setExpectedFamilyId(res.familyId);
      setAuthorizedAccount(res.authorizedAccount);
      setAuthPhone(res.authorizedAccount);
      setAuthName('');
      setPendingHandoff({
        familyId: res.familyId,
        authorizedAccount: res.authorizedAccount,
        targetDomain: res.targetDomain,
        tunnelToken: res.tunnelToken,
        pairingBundle: res.pairingBundle,
      });
      setConnectError(null);
      setHandoffError(null);
      setScreenMode('handoff');
      return;
    }

    const trimmedAddr = serverAddress.trim();
    if (!trimmedAddr) {
      setConnectError('请点击上方按钮扫描管理员入家二维码，或手动输入 HTTPS 专属域名');
      return;
    }
    if (trimmedAddr.toUpperCase().startsWith('JOIN1:')) {
      if (!applyJoinPayload(trimmedAddr)) {
        setConnectError('无法识别或连接该 JOIN1 入家二维码内容');
      }
      return;
    }
    if (trimmedAddr.toLowerCase().startsWith('http://')) {
      setConnectError('已取消局域网明文 HTTP 连接，请使用 HTTPS 专属家庭域名');
      return;
    }
    const targetRes = onConnectTargetFamily({ serverUrl: trimmedAddr });
    if (!targetRes.ok) {
      setConnectError(targetRes.error);
      return;
    }
    setPendingTarget({
      familyKey: targetRes.familyKey,
      server: targetRes.server,
      needsAdminActivation: targetRes.needsAdminActivation,
    });
    setExpectedFamilyId(targetRes.server.boundFamilyId);
    setAuthorizedAccount('');
    setAuthPhone('');
    setAuthName('');
    setAuthPin('');
    setAuthConfirmPin('');
    setAuthError(null);
    setConnectError(null);
    setAuthTab('login');
    setScreenMode('auth');
  };

  const handleProceedFromHandoff = () => {
    const targetDomain = pendingHandoff?.targetDomain || serverAddress;
    const targetRes = onConnectTargetFamily({
      serverUrl: targetDomain,
      expectedFamilyId: expectedFamilyId || undefined,
    });
    if (!targetRes.ok) {
      setHandoffError(targetRes.error);
      return;
    }
    setPendingTarget({
      familyKey: targetRes.familyKey,
      server: targetRes.server,
      needsAdminActivation: targetRes.needsAdminActivation,
    });
    setHandoffError(null);
    setAuthError(null);
    setAuthTab(targetRes.needsAdminActivation ? 'register' : 'login');
    if (targetRes.needsAdminActivation) {
      setAuthPhone(targetRes.server.authorizedAdminAccount);
      setAuthName('');
      setAuthRole('管理员');
    } else {
      setAuthPhone('');
    }
    setScreenMode('auth');
  };

  const handleAuthSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!authTargetServer.running) {
      setAuthError('服务端已停止，请先启动后端服务');
      return;
    }
    if (passphrase.trim().length < 4) {
      setAuthError('家庭共享加密口令至少需要 4 位');
      return;
    }
    if (authTab === 'register') {
      if (normalizePhone(authPhone).length < 5) {
        setAuthError('请输入管理员已授权的手机号');
        return;
      }
      if (authName.trim().length < 2) {
        setAuthError('请设置聊天昵称（至少 2 个字）');
        return;
      }
      if (authPin.length < 4) {
        setAuthError('PIN 码至少需要 4 位');
        return;
      }
      if (authPin !== authConfirmPin) {
        setAuthError('两次输入的 PIN 码不一致');
        return;
      }
    } else if (!authName.trim() || authPin.length < 4) {
      setAuthError('请输入授权手机号或昵称，以及至少 4 位的 PIN 码');
      return;
    }
    const err =
      authTab === 'login'
        ? onLoginMember(authTargetFamilyKey, authName, authPin, passphrase)
        : onRegisterMember(authTargetFamilyKey, authPhone, authName, authRole, authPin, passphrase);
    if (err) {
      setAuthError(err);
    } else {
      setAuthError(null);
      setAuthPhone('');
      setAuthName('');
      setAuthPin('');
      setAuthConfirmPin('');
      setShowAuthPassphraseEdit(false);
      setPendingTarget(null);
      setPendingHandoff(null);
      setAddingAccount(false);
      setScreenMode('chat');
    }
  };

  const handleCreateRoomSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newRoomName.trim()) return;
    onCreateRoom(newRoomName.trim(), newRoomDesc.trim());
    setNewRoomName('');
    setNewRoomDesc('');
    setShowCreateRoom(false);
  };

  const handlePinChangeSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!currentUser) return;
    const err = onChangePin(currentUser.id, pinCurrent, pinNext);
    if (err) {
      setPinModalMsg(err);
    } else {
      setPinCurrent('');
      setPinNext('');
      setPinModalMsg('PIN 码已更新，旧会话凭证已刷新');
    }
  };

  const handlePassphraseSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = passphraseDraft.trim();
    if (trimmed.length < 4) {
      setPassphraseModalMsg('家庭共享加密口令至少需要 4 位');
      return;
    }
    setPassphrase(trimmed);
    onUpdatePassphrase(trimmed);
    setPassphraseModalMsg('家庭共享加密口令已更新');
  };

  // =========================================================================
  // 1. CONNECT / ACCOUNT HUB SCREEN
  // =========================================================================
  if (screenMode === 'connect') {
    const otherFamilyInvites = availableFamilyInvites.filter(
      (inv) => inv.familyId !== server.boundFamilyId
    );
    const orderedInvites =
      otherFamilyInvites.length > 0
        ? [
            ...otherFamilyInvites,
            ...availableFamilyInvites.filter((inv) => inv.familyId === server.boundFamilyId),
          ]
        : availableFamilyInvites;

    return (
      <div className="max-w-5xl mx-auto px-4 sm:px-6 py-6 sm:py-10">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
          {/* Left Column: Saved Accounts Vault & Protocol Summary */}
          <div className="lg:col-span-5 space-y-5">
            <div className="bg-white border border-slate-200/90 rounded-2xl overflow-hidden">
              <div className="px-5 py-4 border-b border-slate-200/80 flex items-center justify-between gap-3">
                <div>
                  <h2 className="text-base font-bold text-slate-900 text-balance">
                    家庭加密通道列表
                  </h2>
                  <p className="text-xs text-slate-500 mt-0.5">
                    独立隧道与本机密钥隔离 · 点击即可切换家庭
                  </p>
                </div>
                <span className="text-xs font-mono tabular-nums text-slate-500 shrink-0">
                  {savedAccounts.length} 个已保存
                </span>
              </div>

              {savedAccounts.length > 0 ? (
                <div className="divide-y divide-slate-200/70">
                  {savedAccounts.map((acc) => {
                    const isCurrent = acc.accountKey === activeAccountKey;
                    return (
                      <div
                        key={acc.accountKey}
                        className={`px-5 py-3.5 flex items-center justify-between gap-3 transition-colors ${
                          isCurrent ? 'bg-sky-50/70' : 'hover:bg-slate-50'
                        }`}
                      >
                        <button
                          type="button"
                          onClick={() => {
                            onSwitchSavedAccount(acc.accountKey);
                            setPassphrase(acc.passphrase || 'warm-home-2026');
                            setPendingTarget(null);
                            setAddingAccount(false);
                            setScreenMode('chat');
                          }}
                          className="min-w-0 flex-1 text-left focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-600 rounded-lg"
                        >
                          <div className="flex items-center gap-2 text-sm font-semibold text-slate-900">
                            <span className="truncate">{acc.familyName}</span>
                            {isCurrent && (
                              <span className="text-xs font-medium text-sky-700 shrink-0">
                                当前会话
                              </span>
                            )}
                          </div>
                          <div className="text-xs text-slate-600 mt-0.5 truncate">
                            {acc.displayName} · {acc.roleLabel}
                            {acc.isAdmin ? ' · 管理员' : ''}
                          </div>
                          <div className="text-xs font-mono text-slate-400 mt-0.5 truncate">
                            {acc.serverUrl}
                          </div>
                        </button>
                        <button
                          type="button"
                          onClick={() => onRemoveSavedAccount(acc.accountKey)}
                          className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-xl text-slate-400 hover:text-red-600 hover:bg-red-50 transition-colors shrink-0"
                          title="移除此账号"
                          aria-label={`移除 ${acc.familyName} 的账号`}
                        >
                          <Trash2 className="w-4 h-4" />
                        </button>
                      </div>
                    );
                  })}
                </div>
              ) : (
                <div className="p-6 text-center space-y-1.5">
                  <div className="text-sm font-semibold text-slate-800">暂无已保存的家庭账号</div>
                  <p className="text-xs text-slate-500 leading-relaxed">
                    请在右侧扫描管理员的入家二维码，或使用管理端授权手机号新建专属家庭隧道。
                  </p>
                </div>
              )}

              {addingAccount && savedAccounts.length > 0 && (
                <div className="px-5 py-3 bg-slate-50/80 border-t border-slate-200/80">
                  <button
                    type="button"
                    onClick={() => {
                      setAddingAccount(false);
                      setPassphrase(activePassphrase ?? 'warm-home-2026');
                      setScreenMode('chat');
                    }}
                    className="w-full min-h-[40px] px-4 py-2 rounded-xl border border-slate-200 bg-white hover:bg-slate-50 text-xs font-medium text-slate-700 inline-flex items-center justify-center gap-1.5 whitespace-nowrap transition-colors"
                  >
                    <ArrowLeft className="w-3.5 h-3.5" />
                    返回当前聊天室
                  </button>
                </div>
              )}
            </div>

            <div className="bg-white border border-slate-200/90 rounded-2xl p-5 space-y-3">
              <div className="text-xs font-semibold text-slate-900">端到端隔离接入说明</div>
              <ol className="space-y-2.5 text-xs text-slate-600 leading-relaxed">
                <li className="flex items-start gap-2.5">
                  <span className="font-mono tabular-nums text-slate-400 font-semibold">01.</span>
                  <span>加入家庭：仅识别 HTTPS 域名与家庭 ID，必须匹配管理员预设手机号白名单。</span>
                </li>
                <li className="flex items-start gap-2.5">
                  <span className="font-mono tabular-nums text-slate-400 font-semibold">02.</span>
                  <span>建立新家：由 TunnelOps 管理端分配永久子域名与隧道 Token，客户端不留存管理端凭据。</span>
                </li>
                <li className="flex items-start gap-2.5">
                  <span className="font-mono tabular-nums text-slate-400 font-semibold">03.</span>
                  <span>口令加密：所有聊天内容均基于家庭共享口令在客户端本地加解密，服务端仅存密文。</span>
                </li>
              </ol>
            </div>
          </div>

          {/* Right Column: Connect / Provision Primary Form */}
          <div className="lg:col-span-7 bg-white border border-slate-200/90 rounded-2xl overflow-hidden">
            <div className="px-6 py-5 border-b border-slate-200/80 flex items-center justify-between gap-3">
              <div className="flex items-center gap-3 min-w-0">
                {savedAccounts.length > 0 && (
                  <button
                    type="button"
                    onClick={() => {
                      setAddingAccount(false);
                      setPassphrase(activePassphrase ?? 'warm-home-2026');
                      setScreenMode('chat');
                    }}
                    className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-600 transition-colors shrink-0"
                    aria-label="返回聊天"
                  >
                    <ArrowLeft className="w-4 h-4" />
                  </button>
                )}
                <div className="min-w-0">
                  <h2 className="text-lg font-bold text-slate-900 tracking-tight text-balance">
                    {addingAccount ? '添加家庭账号' : '专属隧道接入'}
                  </h2>
                  <p className="text-xs text-slate-500 mt-0.5 truncate">
                    支持家人扫码加入现有家庭，或管理员授权创建独立家庭后端
                  </p>
                </div>
              </div>
            </div>

            <form onSubmit={handleConnectSubmit} className="p-6 space-y-5">
              <div className="grid grid-cols-2 gap-1 p-1 bg-slate-100 rounded-xl">
                <button
                  type="button"
                  onClick={() => {
                    setConnectMethod('join');
                    setConnectError(null);
                  }}
                  className={`min-h-[40px] px-3 py-2 text-xs font-semibold rounded-lg transition-colors whitespace-nowrap ${
                    connectMethod === 'join'
                      ? 'bg-white text-slate-900 shadow-xs'
                      : 'text-slate-600 hover:text-slate-900'
                  }`}
                >
                  家人扫码加入
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setConnectMethod('manager');
                    setConnectError(null);
                  }}
                  className={`min-h-[40px] px-3 py-2 text-xs font-semibold rounded-lg transition-colors whitespace-nowrap ${
                    connectMethod === 'manager'
                      ? 'bg-white text-slate-900 shadow-xs'
                      : 'text-slate-600 hover:text-slate-900'
                  }`}
                >
                  建家管理员授权
                </button>
              </div>

              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                  {connectMethod === 'join'
                    ? '家庭共享加密口令（可先扫码，稍后在注册/登录页填写）'
                    : '家庭共享加密口令（E2EE 密钥）'}
                </label>
                <input
                  type="password"
                  value={passphrase}
                  onChange={(e) => setPassphrase(e.target.value)}
                  placeholder="至少 4 位，同一家庭成员保持一致"
                  className={`${INPUT_CLASS} font-mono`}
                />
              </div>

              {connectMethod === 'join' ? (
                <div className="space-y-4 pt-1">
                  <button
                    type="button"
                    onClick={() => {
                      setConnectError(null);
                      setJoinScanError(null);
                      setShowJoinScannerModal(true);
                    }}
                    className="w-full min-h-[46px] px-4 py-2.5 rounded-xl bg-slate-900 hover:bg-slate-800 text-white text-sm font-medium flex items-center justify-center gap-2 transition-colors whitespace-nowrap shrink-0"
                  >
                    <QrCode className="w-4 h-4" />
                    扫描管理员入家二维码
                  </button>

                  <div>
                    <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                      或手动输入家庭 HTTPS 域名 / 粘贴 JOIN1: 二维码文本
                    </label>
                    <input
                      type="text"
                      value={serverAddress}
                      onChange={(e) => setServerAddress(e.target.value)}
                      placeholder="例如：https://2.v0v0.cc.cd"
                      className={`${INPUT_CLASS} font-mono`}
                    />
                  </div>
                </div>
              ) : (
                <div className="space-y-4 pt-1">
                  <div className="py-3 px-4 rounded-xl bg-slate-50 border border-slate-200/80 text-xs text-slate-600 leading-relaxed">
                    对接 TunnelOps <span className="font-mono font-semibold text-slate-800">/api/external/login</span> · 当前示例授权手机号：
                    <span className="font-mono font-semibold text-sky-700 ml-1">
                      {authorizedAccounts.join(' / ')}
                    </span>
                  </div>
                  <div>
                    <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                      管理端地址（TunnelOps）
                    </label>
                    <input
                      type="text"
                      value={managerUrl}
                      onChange={(e) => setManagerUrl(e.target.value)}
                      className={`${INPUT_CLASS} font-mono`}
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                      Bot 授权手机号
                    </label>
                    <input
                      type="tel"
                      value={managerAccount}
                      onChange={(e) => setManagerAccount(e.target.value)}
                      placeholder="例如：13800138000"
                      className={`${INPUT_CLASS} font-mono`}
                    />
                  </div>
                </div>
              )}

              {connectError && (
                <div className="p-3.5 rounded-xl bg-red-50 border border-red-200 text-xs text-red-700">
                  {connectError}
                </div>
              )}

              <button
                type="submit"
                className="w-full min-h-[48px] px-4 py-3 rounded-xl bg-sky-600 hover:bg-sky-700 text-white font-semibold text-sm flex items-center justify-center gap-2 transition-colors whitespace-nowrap shrink-0"
              >
                <Lock className="w-4 h-4" />
                {connectMethod === 'manager' ? '登录管理端并获取专属域名' : '连接家庭专属域名'}
              </button>
            </form>
          </div>
        </div>

        {showJoinScannerModal && (
          <div className="fixed inset-0 z-50 bg-slate-900/50 backdrop-blur-xs flex items-center justify-center p-4">
            <div className="bg-white border border-slate-200 rounded-2xl w-full max-w-lg max-h-[90vh] overflow-y-auto p-6 space-y-5">
              <div className="flex items-start justify-between gap-3">
                <div>
                  <h3 className="text-base font-bold text-slate-900">扫描管理员入家二维码</h3>
                  <p className="text-xs text-slate-500 mt-1 leading-relaxed">
                    仅读取 HTTPS 域名与家庭编号；扫码后需输入管理员已授权的手机号，并设置个人昵称与登录密码。
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setShowJoinScannerModal(false)}
                  className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-xl text-slate-400 hover:text-slate-700 hover:bg-slate-100 shrink-0"
                  aria-label="关闭扫码弹窗"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>

              {orderedInvites.length > 0 ? (
                <div className="divide-y divide-slate-200/80 border border-slate-200 rounded-xl overflow-hidden">
                  {orderedInvites.map((inv) => {
                    const isOther = inv.familyId !== server.boundFamilyId;
                    return (
                      <div
                        key={inv.familyId}
                        className={`p-4 flex items-center gap-4 ${
                          isOther ? 'bg-sky-50/40' : 'bg-white'
                        }`}
                      >
                        <div className="p-1.5 rounded-lg bg-white border border-slate-200 shrink-0">
                          <PairingQrSvg value={inv.payload} size={76} />
                        </div>
                        <div className="flex-1 min-w-0 space-y-2">
                          <div>
                            <div className="flex items-center justify-between gap-2">
                              <span className="text-sm font-bold text-slate-900 truncate">
                                {inv.familyName}
                              </span>
                              <span className="text-xs font-medium text-sky-700 shrink-0">
                                {isOther ? '可加入新家庭' : '当前所在家庭'}
                              </span>
                            </div>
                            <div className="text-xs text-slate-500 font-mono tabular-nums truncate mt-0.5">
                              {inv.serverUrl} · 白名单 {inv.authorizedCount} 人
                            </div>
                          </div>
                          <button
                            type="button"
                            onClick={() => applyJoinPayload(inv.payload)}
                            className="w-full min-h-[40px] px-3 py-2 rounded-xl bg-sky-600 hover:bg-sky-700 text-white text-xs font-semibold flex items-center justify-center gap-1.5 transition-colors whitespace-nowrap"
                          >
                            <QrCode className="w-3.5 h-3.5" />
                            扫码加入「{inv.familyName}」
                          </button>
                        </div>
                      </div>
                    );
                  })}
                </div>
              ) : (
                <div className="p-4 rounded-xl bg-slate-50 border border-slate-200 text-xs text-slate-600 leading-relaxed">
                  暂无在线家庭隧道。请先在「后端界面」开启服务端与 Cloudflare HTTP/2 隧道。
                </div>
              )}

              <div className="space-y-2.5 pt-2 border-t border-slate-200/80">
                <label className="block text-xs font-semibold text-slate-700">
                  或粘贴 JOIN1:... 入家二维码内容 / https:// 域名
                </label>
                <textarea
                  rows={2}
                  value={joinScanInput}
                  onChange={(e) => setJoinScanInput(e.target.value)}
                  placeholder="粘贴 JOIN1:... 或 https://2.v0v0.cc.cd"
                  className="w-full px-3.5 py-2.5 text-xs bg-slate-50 border border-slate-200 rounded-xl font-mono focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-600"
                />
                {joinScanError && <div className="text-xs text-red-600">{joinScanError}</div>}
                <button
                  type="button"
                  disabled={!joinScanInput.trim()}
                  onClick={() => applyJoinPayload(joinScanInput)}
                  className="w-full min-h-[44px] rounded-xl bg-slate-900 hover:bg-slate-800 disabled:bg-slate-200 disabled:text-slate-400 text-white text-xs font-semibold"
                >
                  解析并前往注册/登录
                </button>
              </div>
            </div>
          </div>
        )}
      </div>
    );
  }

  // =========================================================================
  // 2. BACKEND PAIRING HANDOFF SCREEN
  // =========================================================================
  if (screenMode === 'handoff' && pendingHandoff) {
    return (
      <div className="max-w-5xl mx-auto px-4 sm:px-6 py-6 sm:py-10">
        <div className="bg-white border border-slate-200/90 rounded-2xl overflow-hidden">
          <div className="px-6 py-4 border-b border-slate-200/80 flex items-center justify-between gap-4">
            <div className="flex items-center gap-3 min-w-0">
              <button
                type="button"
                onClick={() => setScreenMode('connect')}
                className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-600 transition-colors shrink-0"
                aria-label="返回连接页"
              >
                <ArrowLeft className="w-4 h-4" />
              </button>
              <div className="min-w-0">
                <h2 className="text-base sm:text-lg font-bold text-slate-900 tracking-tight truncate">
                  闲置后端手机扫码开启隧道
                </h2>
                <p className="text-xs text-slate-500 truncate">
                  已从管理端拿到专属域名与隧道 Token，并立即断开了管理端连接
                </p>
              </div>
            </div>
            <span className="hidden sm:inline text-xs font-mono text-teal-700 font-semibold shrink-0">
              TunnelOps 验证通过
            </span>
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-12 divide-y lg:divide-y-0 lg:divide-x divide-slate-200/80">
            {/* Left Stage: QR Code & Domain Binding */}
            <div className="lg:col-span-6 p-6 sm:p-8 flex flex-col items-center justify-center bg-slate-50/50 space-y-5">
              <div className="p-5 rounded-2xl bg-white border border-slate-200/90">
                <PairingQrSvg value={pendingHandoff.pairingBundle} size={204} />
              </div>
              <div className="w-full max-w-sm space-y-2 text-center">
                <div className="text-xs font-semibold text-slate-900">
                  HEARTH1 配对二维码（仅限家里闲置后端手机扫描）
                </div>
                <p className="text-xs text-slate-500 leading-relaxed">
                  内含专属隧道 Token，切勿转发给家庭成员。扫码后后端将自动拉起 HTTP/2 加密回源隧道。
                </p>
              </div>
            </div>

            {/* Right Stage: Details, Copy Controls & Next Step */}
            <div className="lg:col-span-6 p-6 sm:p-8 flex flex-col justify-between space-y-6">
              <div className="space-y-5">
                <div className="divide-y divide-slate-200/70 border border-slate-200/90 rounded-xl bg-white">
                  <div className="px-4 py-3 flex items-center justify-between gap-4 text-xs">
                    <span className="text-slate-500 shrink-0">专属公网域名</span>
                    <span className="font-mono font-semibold text-slate-900 truncate">
                      {pendingHandoff.targetDomain}
                    </span>
                  </div>
                  <div className="px-4 py-3 flex items-center justify-between gap-4 text-xs">
                    <span className="text-slate-500 shrink-0">授权管理员</span>
                    <span className="font-mono text-slate-800 truncate">
                      {pendingHandoff.authorizedAccount} · 永久有效
                    </span>
                  </div>
                  <div className="px-4 py-3 flex items-center justify-between gap-4 text-xs">
                    <span className="text-slate-500 shrink-0">家庭隔离编号</span>
                    <span className="font-mono text-slate-600 truncate">
                      {pendingHandoff.familyId}
                    </span>
                  </div>
                </div>

                <div className="space-y-2">
                  <div className="text-xs font-semibold text-slate-700">隧道 Token 凭据</div>
                  <div className="p-3 rounded-xl bg-slate-50 border border-slate-200/80 font-mono text-[11px] text-slate-600 break-all">
                    {pendingHandoff.tunnelToken}
                  </div>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                  <button
                    type="button"
                    onClick={() => void triggerCopy('bundle', pendingHandoff.pairingBundle)}
                    className="min-h-[44px] px-4 py-2 rounded-xl bg-slate-900 hover:bg-slate-800 text-white text-xs font-semibold flex items-center justify-center gap-1.5 transition-colors whitespace-nowrap"
                  >
                    {copiedType === 'bundle' ? (
                      <Check className="w-4 h-4" />
                    ) : (
                      <Copy className="w-4 h-4" />
                    )}
                    {copiedType === 'bundle' ? '已复制配对包' : '复制完整配对包'}
                  </button>
                  <button
                    type="button"
                    onClick={() => void triggerCopy('token', pendingHandoff.tunnelToken)}
                    className="min-h-[44px] px-4 py-2 rounded-xl border border-slate-200 bg-white hover:bg-slate-50 text-slate-700 text-xs font-semibold flex items-center justify-center gap-1.5 transition-colors whitespace-nowrap"
                  >
                    {copiedType === 'token' ? (
                      <Check className="w-4 h-4 text-sky-600" />
                    ) : (
                      <Copy className="w-4 h-4" />
                    )}
                    {copiedType === 'token' ? '已复制 Token' : '仅复制纯 Token'}
                  </button>
                </div>

                {handoffError && (
                  <div className="p-3.5 rounded-xl bg-amber-50 border border-amber-200 text-xs text-amber-800 leading-relaxed">
                    {handoffError}
                  </div>
                )}
              </div>

              <button
                type="button"
                onClick={handleProceedFromHandoff}
                className="w-full min-h-[48px] px-4 py-3 rounded-xl bg-sky-600 hover:bg-sky-700 text-white font-semibold text-sm flex items-center justify-center gap-2 transition-colors whitespace-nowrap shrink-0"
              >
                <Lock className="w-4 h-4" />
                后端已扫码开启隧道，验证并激活管理员
              </button>
            </div>
          </div>
        </div>
      </div>
    );
  }

  // =========================================================================
  // 3. AUTH / MEMBER JOIN & LOGIN SCREEN
  // =========================================================================
  if (screenMode === 'auth') {
    const isAdminClaim = Boolean(
      needsAdminActivation &&
        authTargetServer.authorizedAdminAccount &&
        normalizePhone(authPhone).toLowerCase() ===
          normalizePhone(authTargetServer.authorizedAdminAccount).toLowerCase()
    );
    const registrationBlocked = authTargetServer.registrationLocked && !isAdminClaim;
    const pendingAllowlistPhones = (authTargetServer.authorizedPhones ?? [])
      .filter((entry) => !entry.usedByMemberId)
      .map((entry) => `${entry.phone}${entry.note ? ` (${entry.note})` : ''}`);

    return (
      <div className="max-w-4xl mx-auto px-4 sm:px-6 py-6 sm:py-10">
        <div className="bg-white border border-slate-200/90 rounded-2xl overflow-hidden grid grid-cols-1 lg:grid-cols-12">
          {/* Left Context Column */}
          <div className="lg:col-span-5 bg-slate-50/70 border-b lg:border-b-0 lg:border-r border-slate-200/80 p-6 flex flex-col justify-between space-y-6">
            <div className="space-y-4">
              <button
                type="button"
                onClick={() => setScreenMode(pendingHandoff ? 'handoff' : 'connect')}
                className="min-h-[40px] px-3 py-1.5 -ml-2 rounded-xl hover:bg-slate-200/60 text-xs font-medium text-slate-600 inline-flex items-center gap-1.5 transition-colors whitespace-nowrap"
              >
                <ArrowLeft className="w-4 h-4" />
                返回连接页
              </button>

              <div>
                <div className="text-xs font-medium text-sky-700">目标家庭后端</div>
                <h2 className="text-xl font-bold text-slate-900 tracking-tight mt-1 text-balance">
                  {authTargetServer.familyName}
                </h2>
                <div className="text-xs font-mono text-slate-500 mt-1 break-all">
                  {serverAddress || authTargetServer.tunnelPublicUrl}
                </div>
                {authTargetServer.boundFamilyId && (
                  <div className="text-[11px] font-mono text-slate-400 mt-1 break-all">
                    家庭 ID: {authTargetServer.boundFamilyId}
                  </div>
                )}
              </div>

              {needsAdminActivation && (
                <div className="p-3.5 rounded-xl bg-teal-50 border border-teal-200 text-xs text-teal-800 leading-relaxed">
                  检测到 Bot 授权管理员（{authTargetServer.authorizedAdminAccount}
                  ）尚未设定昵称与 PIN 码，请完成管理员首次激活。
                </div>
              )}

              {registrationBlocked && (
                <div className="p-3.5 rounded-xl bg-amber-50 border border-amber-200 text-xs text-amber-800 leading-relaxed">
                  管理员已开启「新成员锁定」，暂不接受新成员注册；已注册家人可直接登录。
                </div>
              )}
            </div>

            {pendingAllowlistPhones.length > 0 && (
              <div className="pt-4 border-t border-slate-200/80 space-y-1.5">
                <div className="text-xs font-semibold text-slate-700">待注册白名单手机号</div>
                <div className="text-xs font-mono text-slate-500 leading-relaxed">
                  {pendingAllowlistPhones.join(' · ')}
                </div>
              </div>
            )}
          </div>

          {/* Right Form Column */}
          <form onSubmit={handleAuthSubmit} className="lg:col-span-7 p-6 sm:p-7 space-y-4">
            <div className="grid grid-cols-2 gap-1 p-1 bg-slate-100 rounded-xl">
              <button
                type="button"
                onClick={() => {
                  setAuthTab('login');
                  setAuthError(null);
                }}
                className={`min-h-[40px] py-2 text-xs font-semibold rounded-lg transition-colors whitespace-nowrap ${
                  authTab === 'login'
                    ? 'bg-white text-slate-900 shadow-xs'
                    : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                已有账号登录
              </button>
              <button
                type="button"
                onClick={() => {
                  setAuthTab('register');
                  setAuthError(null);
                }}
                className={`min-h-[40px] py-2 text-xs font-semibold rounded-lg transition-colors whitespace-nowrap ${
                  authTab === 'register'
                    ? 'bg-white text-slate-900 shadow-xs'
                    : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                {needsAdminActivation ? '管理员首次激活' : '授权手机号注册'}
              </button>
            </div>

            {authTab === 'register' ? (
              <div className="space-y-3.5">
                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                    管理员预授权手机号
                  </label>
                  <input
                    type="tel"
                    value={authPhone}
                    onChange={(e) => setAuthPhone(e.target.value)}
                    placeholder="输入管理员已添加的授权手机号"
                    className={`${INPUT_CLASS} font-mono`}
                  />
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div>
                    <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                      聊天昵称
                    </label>
                    <input
                      type="text"
                      value={authName}
                      onChange={(e) => setAuthName(e.target.value)}
                      placeholder="例如：姑姑、妈妈、小明"
                      className={INPUT_CLASS}
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                      家庭角色称呼
                    </label>
                    <input
                      type="text"
                      value={authRole}
                      onChange={(e) => setAuthRole(e.target.value)}
                      placeholder="例如：家长、姑姑、孩子"
                      className={INPUT_CLASS}
                    />
                  </div>
                </div>
              </div>
            ) : (
              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                  授权手机号 或 聊天昵称
                </label>
                <input
                  type="text"
                  value={authName}
                  onChange={(e) => setAuthName(e.target.value)}
                  placeholder="输入手机号（如 13800138000）或昵称（如 爸爸）"
                  className={INPUT_CLASS}
                />
              </div>
            )}

            <div className={authTab === 'register' ? 'grid grid-cols-1 sm:grid-cols-2 gap-3' : ''}>
              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                  {authTab === 'register' ? '设定登录 PIN（至少 4 位）' : '个人登录密码 / PIN'}
                </label>
                <input
                  type="password"
                  value={authPin}
                  onChange={(e) => setAuthPin(e.target.value)}
                  placeholder="输入登录密码或数字 PIN"
                  className={`${INPUT_CLASS} font-mono`}
                />
              </div>

              {authTab === 'register' && (
                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                    确认登录 PIN
                  </label>
                  <input
                    type="password"
                    value={authConfirmPin}
                    onChange={(e) => setAuthConfirmPin(e.target.value)}
                    placeholder="再次输入相同密码"
                    className={`${INPUT_CLASS} font-mono`}
                  />
                </div>
              )}
            </div>

            {passphrase.trim().length < 4 || showAuthPassphraseEdit ? (
              <div className="space-y-1.5">
                <div className="flex items-center justify-between">
                  <label className="block text-xs font-semibold text-slate-700">
                    家庭共享加密口令（E2EE 密钥，至少 4 位）
                  </label>
                  {passphrase.trim().length >= 4 && (
                    <button
                      type="button"
                      onClick={() => setShowAuthPassphraseEdit(false)}
                      className="text-xs font-medium text-sky-700 hover:underline"
                    >
                      收起
                    </button>
                  )}
                </div>
                <input
                  type="password"
                  value={passphrase}
                  onChange={(e) => setPassphrase(e.target.value)}
                  placeholder="请输入与该家庭一致的共享加密口令"
                  className={`${INPUT_CLASS} font-mono`}
                />
              </div>
            ) : (
              <div className="px-4 py-2.5 rounded-xl bg-slate-50 border border-slate-200/80 flex items-center justify-between gap-2">
                <div className="text-xs text-slate-600">
                  家庭共享加密口令：<span className="font-mono font-semibold text-slate-900">已填（••••••）</span>
                </div>
                <button
                  type="button"
                  onClick={() => setShowAuthPassphraseEdit(true)}
                  className="text-xs font-semibold text-sky-700 hover:underline shrink-0"
                >
                  修改口令
                </button>
              </div>
            )}

            {authError && (
              <div className="p-3.5 rounded-xl bg-red-50 border border-red-200 text-xs text-red-700">
                {authError}
              </div>
            )}

            <button
              type="submit"
              disabled={authTab === 'register' && registrationBlocked}
              className="w-full min-h-[48px] px-4 py-3 rounded-xl bg-sky-600 hover:bg-sky-700 disabled:bg-slate-200 disabled:text-slate-400 text-white font-semibold text-sm flex items-center justify-center gap-2 transition-colors whitespace-nowrap"
            >
              <KeyRound className="w-4 h-4" />
              {authTab === 'login'
                ? '进入家庭聊天室'
                : isAdminClaim
                ? '设定昵称与 PIN 并激活管理员'
                : registrationBlocked
                ? '新成员注册已锁定'
                : '验证授权手机号并加入'}
            </button>
          </form>
        </div>
      </div>
    );
  }

  // =========================================================================
  // 4. ADMIN CONSOLE SCREEN (ONLY FOR ADMIN)
  // =========================================================================
  if (screenMode === 'admin' && isCurrentUserAdmin) {
    const publicDomainDisplay = server.tunnelPublicUrl || serverAddress || '尚未分配专属域名';
    return (
      <div className="max-w-5xl mx-auto px-4 sm:px-6 py-6 space-y-6">
        {/* Top Bar + 4-Column Metric Strip */}
        <div className="bg-white border border-slate-200/90 rounded-2xl overflow-hidden">
          <div className="px-6 py-4 border-b border-slate-200/80 flex items-center justify-between gap-4">
            <div className="flex items-center gap-3 min-w-0">
              <button
                type="button"
                onClick={() => setScreenMode('chat')}
                className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-600 transition-colors shrink-0"
                aria-label="返回家庭聊天"
              >
                <ArrowLeft className="w-4 h-4" />
              </button>
              <div className="min-w-0">
                <h2 className="text-base sm:text-lg font-bold text-slate-900 tracking-tight truncate">
                  {server.familyName} · 家庭管理控制台
                </h2>
                <p className="text-xs text-slate-500 font-mono truncate">
                  {publicDomainDisplay}
                  {server.boundFamilyId ? ` · ID ${server.boundFamilyId}` : ''}
                </p>
              </div>
            </div>
            <button
              type="button"
              onClick={() => setScreenMode('chat')}
              className="min-h-[40px] px-4 py-2 rounded-xl border border-slate-200 hover:bg-slate-50 text-xs font-semibold text-slate-700 whitespace-nowrap shrink-0 transition-colors"
            >
              返回聊天
            </button>
          </div>

          <div className="grid grid-cols-2 sm:grid-cols-4 divide-y sm:divide-y-0 sm:divide-x divide-slate-200/80">
            <div className="px-6 py-4">
              <div className="text-xs text-slate-500">已授权手机号</div>
              <div className="text-xl font-bold font-mono tabular-nums text-slate-900 mt-1">
                {(server.authorizedPhones ?? []).length}
              </div>
            </div>
            <div className="px-6 py-4">
              <div className="text-xs text-slate-500">注册成员</div>
              <div className="text-xl font-bold font-mono tabular-nums text-slate-900 mt-1">
                {members.length}
              </div>
            </div>
            <div className="px-6 py-4">
              <div className="text-xs text-slate-500">私密频道</div>
              <div className="text-xl font-bold font-mono tabular-nums text-slate-900 mt-1">
                {rooms.length}
              </div>
            </div>
            <div className="px-6 py-4">
              <div className="text-xs text-slate-500">密文消息</div>
              <div className="text-xl font-bold font-mono tabular-nums text-slate-900 mt-1">
                {messages.length}
              </div>
            </div>
          </div>
        </div>

        {/* Two-Column Console Body */}
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
          {/* Left Column (7/12): Allowlist + Members + Registration Lock */}
          <div className="lg:col-span-7 space-y-6">
            <div className="bg-white border border-slate-200/90 rounded-2xl p-6 space-y-5">
              <div>
                <h3 className="text-sm font-bold text-slate-900">授权家人手机号白名单</h3>
                <p className="text-xs text-slate-500 mt-1 leading-relaxed">
                  先在此登记家人手机号，再将右侧 JOIN1 入家二维码发给对方。未在白名单内的手机号即使拿到二维码也无法注册。
                </p>
              </div>

              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  const err = onAuthorizePhone(adminPhoneInput, adminPhoneNote);
                  if (err) {
                    setAdminPhoneNotice({ ok: false, text: err });
                  } else {
                    setAdminPhoneNotice({
                      ok: true,
                      text: `已授权手机号 ${normalizePhone(adminPhoneInput)}，对方扫码后输入该手机号即可加入。`,
                    });
                    setAdminPhoneInput('');
                    setAdminPhoneNote('');
                  }
                }}
                className="grid grid-cols-1 sm:grid-cols-12 gap-2.5"
              >
                <input
                  type="tel"
                  value={adminPhoneInput}
                  onChange={(e) => setAdminPhoneInput(e.target.value)}
                  placeholder="授权手机号（如 13800138088）"
                  className="sm:col-span-5 min-h-[42px] px-3.5 py-2 text-xs bg-white border border-slate-200 rounded-xl font-mono focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-600"
                />
                <input
                  type="text"
                  value={adminPhoneNote}
                  onChange={(e) => setAdminPhoneNote(e.target.value)}
                  placeholder="备注（如 姑姑）"
                  className="sm:col-span-3 min-h-[42px] px-3.5 py-2 text-xs bg-white border border-slate-200 rounded-xl focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-600"
                />
                <button
                  type="submit"
                  className="sm:col-span-4 min-h-[42px] px-4 py-2 rounded-xl bg-slate-900 hover:bg-slate-800 text-white text-xs font-semibold inline-flex items-center justify-center gap-1.5 whitespace-nowrap shrink-0 transition-colors"
                >
                  <UserPlus className="w-3.5 h-3.5" />
                  添加授权手机号
                </button>
              </form>

              {adminPhoneNotice && (
                <div
                  className={`p-3 rounded-xl border text-xs ${
                    adminPhoneNotice.ok
                      ? 'bg-teal-50 border-teal-200 text-teal-800'
                      : 'bg-red-50 border-red-200 text-red-700'
                  }`}
                >
                  {adminPhoneNotice.text}
                </div>
              )}

              <div className="divide-y divide-slate-200/70 border-t border-slate-200/80">
                {(server.authorizedPhones ?? []).length === 0 ? (
                  <div className="py-4 text-xs text-slate-500">尚未添加授权手机号</div>
                ) : (
                  (server.authorizedPhones ?? []).map((entry) => {
                    const isAdminPhone =
                      Boolean(server.authorizedAdminAccount) &&
                      normalizePhone(entry.phone).toLowerCase() ===
                        normalizePhone(server.authorizedAdminAccount).toLowerCase();
                    return (
                      <div
                        key={entry.phone}
                        className="py-3 flex items-center justify-between gap-3"
                      >
                        <div className="min-w-0">
                          <div className="text-xs font-mono font-semibold text-slate-900 truncate">
                            {entry.phone}
                            {entry.note ? ` · ${entry.note}` : ''}
                          </div>
                          <div className="text-xs text-slate-500 mt-0.5">
                            {entry.usedByDisplayName
                              ? `已绑定昵称：${entry.usedByDisplayName}`
                              : '待家人扫码注册'}
                          </div>
                        </div>
                        {!isAdminPhone && (
                          <button
                            type="button"
                            onClick={() => onRevokeAuthorizedPhone(entry.phone)}
                            className="min-h-[36px] min-w-[36px] flex items-center justify-center rounded-lg hover:bg-red-50 text-slate-400 hover:text-red-600 transition-colors shrink-0"
                            title="撤销该手机号授权"
                            aria-label={`撤销 ${entry.phone} 的授权`}
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                          </button>
                        )}
                      </div>
                    );
                  })
                )}
              </div>
            </div>

            <div className="bg-white border border-slate-200/90 rounded-2xl overflow-hidden">
              <div className="px-6 py-4 border-b border-slate-200/80 flex items-center justify-between gap-4">
                <div>
                  <h3 className="text-sm font-bold text-slate-900">
                    家庭成员权限（<span className="font-mono tabular-nums">{members.length}</span>）
                  </h3>
                  <p className="text-xs text-slate-500 mt-0.5">
                    支持管理员一键重置成员登录 PIN 或移除账号
                  </p>
                </div>
                <label className="inline-flex items-center gap-2 text-xs font-semibold text-slate-700 cursor-pointer shrink-0">
                  <input
                    type="checkbox"
                    checked={server.registrationLocked}
                    onChange={(e) => onToggleRegistrationLock(e.target.checked)}
                    className="w-4 h-4 accent-sky-600"
                  />
                  锁定新成员注册
                </label>
              </div>

              <div className="divide-y divide-slate-200/70">
                {members.map((member) => {
                  const memberIsAdmin = isMemberAdmin(member, server);
                  const isSelf = member.id === currentUser?.id;
                  return (
                    <div
                      key={member.id}
                      className="px-6 py-3.5 flex items-center justify-between gap-3"
                    >
                      <div className="flex items-center gap-3 min-w-0">
                        <div className="w-9 h-9 rounded-xl bg-slate-100 text-slate-800 flex items-center justify-center text-sm font-bold shrink-0">
                          {member.displayName.slice(0, 1)}
                        </div>
                        <div className="min-w-0">
                          <div className="text-sm font-semibold text-slate-900 truncate">
                            {member.displayName}
                            {memberIsAdmin ? ' · 管理员' : ''}
                          </div>
                          <div className="text-xs text-slate-500 truncate">
                            {member.phone ? <span className="font-mono">{member.phone} · </span> : null}
                            {member.roleLabel} · {member.online ? '在线' : '离线'}
                          </div>
                        </div>
                      </div>
                      <div className="flex items-center gap-1.5 shrink-0">
                        <button
                          type="button"
                          onClick={() => {
                            setAdminResetTarget(member);
                            setAdminResetPinVal('');
                          }}
                          className="min-h-[36px] px-3 py-1.5 rounded-lg border border-slate-200 hover:bg-slate-50 text-xs font-medium text-slate-700 whitespace-nowrap"
                        >
                          重置 PIN
                        </button>
                        {!isSelf && !memberIsAdmin && (
                          <button
                            type="button"
                            onClick={() => setAdminDeleteTarget(member)}
                            className="min-h-[36px] min-w-[36px] flex items-center justify-center rounded-lg hover:bg-red-50 text-slate-400 hover:text-red-600 transition-colors"
                            title="移除成员"
                            aria-label={`移除成员 ${member.displayName}`}
                          >
                            <Trash2 className="w-4 h-4" />
                          </button>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          </div>

          {/* Right Column (5/12): JOIN1 Invite QR Code Card */}
          <div className="lg:col-span-5 bg-white border border-slate-200/90 rounded-2xl p-6 space-y-5">
            <div>
              <h3 className="text-sm font-bold text-slate-900">家人入家二维码（JOIN1）</h3>
              <p className="text-xs text-slate-500 mt-1 leading-relaxed">
                仅包含专属 HTTPS 域名与家庭编号，不包含隧道 Token，分享给家人扫码即可进入注册页。
              </p>
            </div>

            {latestFamilyInvitePayload ? (
              <div className="flex flex-col items-center justify-center p-5 rounded-2xl bg-slate-50/70 border border-slate-200/80 space-y-3">
                <div className="p-3 rounded-xl bg-white border border-slate-200">
                  <PairingQrSvg value={latestFamilyInvitePayload} size={196} />
                </div>
                <div className="text-xs text-slate-500 text-center">
                  {server.familyName} · 需白名单手机号验证
                </div>
              </div>
            ) : (
              <div className="p-4 rounded-xl bg-slate-50 border border-slate-200 text-xs text-slate-600 leading-relaxed">
                请先在「连接设置 → 建家管理员授权」生成隧道并在「后端界面」扫码激活专属域名后，即可生成 JOIN1 家人入家二维码。
              </div>
            )}

            <button
              type="button"
              disabled={!latestFamilyInvitePayload}
              onClick={() => void triggerCopy('join', latestFamilyInvitePayload)}
              className="w-full min-h-[44px] px-4 py-2.5 rounded-xl bg-sky-600 hover:bg-sky-700 disabled:bg-slate-200 disabled:text-slate-400 text-white text-xs font-semibold inline-flex items-center justify-center gap-2 whitespace-nowrap transition-colors"
            >
              {copiedType === 'join' ? <Check className="w-4 h-4" /> : <Copy className="w-4 h-4" />}
              {copiedType === 'join' ? '已复制 JOIN1 入家码文本' : '复制 JOIN1 入家码文本'}
            </button>
          </div>
        </div>

        {adminResetTarget && (
          <div className="fixed inset-0 z-50 bg-slate-900/45 backdrop-blur-xs flex items-center justify-center p-4">
            <div className="bg-white border border-slate-200 rounded-2xl w-full max-w-sm p-6 space-y-4">
              <div>
                <h3 className="text-base font-bold text-slate-900">
                  重置「{adminResetTarget.displayName}」的 PIN 码
                </h3>
                <p className="text-xs text-slate-500 mt-1">
                  重置后对方原登录凭证立即失效，需使用新 PIN 重新登录。
                </p>
              </div>
              <input
                type="password"
                value={adminResetPinVal}
                onChange={(e) => setAdminResetPinVal(e.target.value)}
                placeholder="输入至少 4 位新数字 PIN 码"
                className={`${INPUT_CLASS} font-mono`}
              />
              <div className="flex justify-end gap-2 pt-1">
                <button
                  type="button"
                  onClick={() => setAdminResetTarget(null)}
                  className="min-h-[40px] px-4 py-2 text-xs font-semibold text-slate-600 hover:bg-slate-100 rounded-xl"
                >
                  取消
                </button>
                <button
                  type="button"
                  disabled={adminResetPinVal.trim().length < 4}
                  onClick={() => {
                    onAdminResetMemberPin(adminResetTarget.id, adminResetPinVal.trim());
                    setAdminResetTarget(null);
                    setAdminResetPinVal('');
                  }}
                  className="min-h-[40px] px-4 py-2 text-xs font-semibold text-white bg-sky-600 hover:bg-sky-700 disabled:bg-slate-200 disabled:text-slate-400 rounded-xl"
                >
                  确认重置
                </button>
              </div>
            </div>
          </div>
        )}

        {adminDeleteTarget && (
          <div className="fixed inset-0 z-50 bg-slate-900/45 backdrop-blur-xs flex items-center justify-center p-4">
            <div className="bg-white border border-slate-200 rounded-2xl w-full max-w-sm p-6 space-y-4">
              <div>
                <h3 className="text-base font-bold text-slate-900">
                  移除家庭成员「{adminDeleteTarget.displayName}」？
                </h3>
                <p className="text-xs text-slate-500 mt-1">
                  移除后对方将立刻失去本家庭聊天室权限并撤销对应手机号白名单。
                </p>
              </div>
              <div className="flex justify-end gap-2 pt-1">
                <button
                  type="button"
                  onClick={() => setAdminDeleteTarget(null)}
                  className="min-h-[40px] px-4 py-2 text-xs font-semibold text-slate-600 hover:bg-slate-100 rounded-xl"
                >
                  取消
                </button>
                <button
                  type="button"
                  onClick={() => {
                    onAdminRemoveMember(adminDeleteTarget.id);
                    setAdminDeleteTarget(null);
                  }}
                  className="min-h-[40px] px-4 py-2 text-xs font-semibold text-white bg-red-600 hover:bg-red-700 rounded-xl"
                >
                  确认移除
                </button>
              </div>
            </div>
          </div>
        )}
      </div>
    );
  }

  // =========================================================================
  // 5. PRIMARY CHAT WORKSPACE (DEFAULT SCREEN)
  // =========================================================================
  return (
    <div className="max-w-[1380px] mx-auto px-3 sm:px-6 py-3 sm:py-5">
      <div className="bg-white border border-slate-200/90 rounded-2xl overflow-hidden flex h-[calc(100vh-100px)] min-h-[580px]">
        {/* Left Navigation & Channel Rail */}
        <aside
          className={`w-full md:w-[324px] lg:w-[352px] shrink-0 border-r border-slate-200/80 flex-col bg-slate-50/50 ${
            mobileShowChat ? 'hidden md:flex' : 'flex'
          }`}
        >
          {/* Family Identity Header */}
          <div className="px-4 py-3.5 bg-white border-b border-slate-200/80 flex items-center justify-between gap-2">
            <button
              type="button"
              onClick={() => setShowAccountSwitcher(true)}
              className="min-w-0 flex-1 text-left px-2 py-1.5 -ml-2 rounded-xl hover:bg-slate-50 transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-600"
              title="切换家庭与账号"
            >
              <div className="flex items-center gap-1.5">
                <span className="text-base font-bold text-slate-900 tracking-tight truncate">
                  {server.familyName}
                </span>
                <ChevronRight className="w-4 h-4 text-slate-400 shrink-0" />
              </div>
              <div className="text-xs text-slate-500 truncate mt-0.5 tabular-nums">
                {currentUser?.displayName ?? '未登录'}
                {' · '}
                {isCurrentUserAdmin ? '管理员' : '家庭成员'}
                {' · '}
                <span className={server.running ? 'text-teal-700 font-medium' : 'text-red-600 font-medium'}>
                  {server.running ? 'WSS 已连接' : '服务端离线'}
                </span>
              </div>
            </button>

            <div className="flex items-center gap-1 shrink-0">
              {isCurrentUserAdmin && (
                <button
                  type="button"
                  onClick={() => setScreenMode('admin')}
                  title="家庭管理控制台"
                  className="min-h-[38px] px-3 py-1.5 rounded-xl bg-slate-900 hover:bg-slate-800 text-white text-xs font-semibold inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 transition-colors"
                >
                  <ShieldCheck className="w-3.5 h-3.5" />
                  <span>管理</span>
                </button>
              )}
              <button
                type="button"
                onClick={startAddAccountFlow}
                title="加入或建立其他家庭"
                aria-label="加入或建立其他家庭"
                className="min-h-[38px] min-w-[38px] flex items-center justify-center rounded-xl border border-slate-200 bg-white hover:bg-slate-50 text-slate-700 transition-colors"
              >
                <ArrowLeftRight className="w-4 h-4" />
              </button>
            </div>
          </div>

          {/* Perspective & Presence Strip */}
          <div className="px-4 py-2.5 bg-white border-b border-slate-200/70 space-y-2">
            <div className="flex items-center justify-between gap-2">
              <span className="text-xs font-medium text-slate-500 flex items-center gap-1.5 shrink-0">
                <Users className="w-3.5 h-3.5 text-slate-400" />
                预览视角
              </span>
              <select
                value={currentUser?.id ?? ''}
                onChange={(e) => onSelectUser(e.target.value)}
                aria-label="切换当前成员视角"
                className="max-w-[205px] text-xs font-semibold text-slate-800 bg-slate-100/90 hover:bg-slate-100 border border-slate-200/80 rounded-lg px-2.5 py-1.5 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-600"
              >
                {members.map((m) => (
                  <option key={m.id} value={m.id}>
                    {m.displayName} ({m.roleLabel}
                    {isMemberAdmin(m, server) ? ' · 管理员' : ''})
                  </option>
                ))}
              </select>
            </div>
            <div className="text-xs text-slate-500 truncate">
              在线家人（<span className="font-mono tabular-nums">{onlineMembers.length}</span>）：
              {onlineMembers.map((m) => m.displayName).join('、') || '暂无'}
            </div>
          </div>

          {/* Channel Search Filter */}
          <div className="px-3.5 pt-3 pb-2">
            <div className="relative">
              <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
              <input
                type="text"
                value={roomQuery}
                onChange={(e) => setRoomQuery(e.target.value)}
                placeholder="筛选家庭频道..."
                aria-label="筛选家庭频道"
                className="w-full h-9 pl-8.5 pr-3 text-xs bg-white border border-slate-200/90 rounded-xl text-slate-800 placeholder:text-slate-400 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-600"
              />
            </div>
          </div>

          {/* Channel List */}
          <div className="flex-1 overflow-y-auto px-2.5 pb-3 space-y-1">
            {filteredRooms.length === 0 ? (
              <div className="py-8 px-4 text-center text-xs text-slate-400">
                没有匹配的家庭频道
              </div>
            ) : (
              filteredRooms.map((room) => {
                const selected = room.id === activeRoom?.id;
                const roomMsgs = messages.filter((m) => m.roomId === room.id);
                const lastMsg = roomMsgs[roomMsgs.length - 1];
                return (
                  <button
                    key={room.id}
                    type="button"
                    onClick={() => {
                      setActiveRoomId(room.id);
                      setMobileShowChat(true);
                    }}
                    className={`w-full text-left px-3 py-3 rounded-xl transition-colors flex items-center gap-3 ${
                      selected
                        ? 'bg-sky-50 text-slate-900 ring-1 ring-sky-200'
                        : 'hover:bg-white text-slate-700'
                    }`}
                  >
                    <div
                      className={`w-10 h-10 rounded-xl flex items-center justify-center font-bold text-sm shrink-0 transition-colors ${
                        selected
                          ? 'bg-sky-600 text-white'
                          : 'bg-white border border-slate-200/90 text-slate-700'
                      }`}
                    >
                      {room.name.slice(0, 1)}
                    </div>
                    <div className="min-w-0 flex-1">
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-sm font-semibold text-slate-900 truncate">
                          {room.name}
                        </span>
                        {lastMsg && (
                          <span className="text-[11px] font-mono tabular-nums text-slate-400 shrink-0">
                            {formatTime(lastMsg.createdAt, hydrated)}
                          </span>
                        )}
                      </div>
                      <p className="text-xs text-slate-500 truncate mt-0.5">
                        {lastMsg ? `${lastMsg.senderName}: ${lastMsg.plaintext}` : room.description}
                      </p>
                    </div>
                  </button>
                );
              })
            )}
          </div>

          {/* Sidebar Bottom Utility Bar */}
          <div className="p-3 border-t border-slate-200/80 bg-white flex items-center gap-2">
            <button
              type="button"
              onClick={() => setShowCreateRoom(true)}
              className="flex-1 min-h-[42px] px-3 py-2 rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-800 text-xs font-semibold flex items-center justify-center gap-1.5 whitespace-nowrap transition-colors"
            >
              <Plus className="w-4 h-4 text-sky-600" />
              新建频道
            </button>
            <button
              type="button"
              onClick={() => {
                setSecurityModalTab('pin');
                setPinModalMsg(null);
                setPassphraseDraft(passphrase);
                setPassphraseModalMsg(null);
                setShowSecurityModal(true);
              }}
              title="PIN 与加密口令设置"
              aria-label="PIN 与加密口令设置"
              className="min-h-[42px] min-w-[42px] flex items-center justify-center rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-600 transition-colors shrink-0"
            >
              <KeyRound className="w-4 h-4" />
            </button>
            <button
              type="button"
              onClick={() => {
                setPendingTarget({
                  familyKey,
                  server,
                  needsAdminActivation: false,
                });
                setServerAddress(server.tunnelPublicUrl ?? '');
                setAuthPhone('');
                setAuthName('');
                setAuthPin('');
                setAuthConfirmPin('');
                setShowAuthPassphraseEdit(false);
                setAuthError(null);
                setAuthTab('login');
                setScreenMode('auth');
              }}
              title="退出并切换成员登录"
              aria-label="退出并切换成员登录"
              className="min-h-[42px] min-w-[42px] flex items-center justify-center rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-600 transition-colors shrink-0"
            >
              <LogOut className="w-4 h-4" />
            </button>
          </div>
        </aside>

        {/* Right Conversation Canvas */}
        <section
          className={`flex-1 min-w-0 flex-col bg-white ${
            mobileShowChat ? 'flex' : 'hidden md:flex'
          }`}
        >
          {/* Conversation Top Bar */}
          <div className="px-4 sm:px-6 h-16 border-b border-slate-200/80 flex items-center justify-between gap-3 shrink-0 bg-white">
            <div className="flex items-center gap-2.5 min-w-0">
              <button
                type="button"
                onClick={() => setMobileShowChat(false)}
                className="md:hidden min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl hover:bg-slate-100 text-slate-600 shrink-0"
                aria-label="返回频道列表"
              >
                <ArrowLeft className="w-5 h-5" />
              </button>
              <div className="min-w-0">
                <h2 className="text-base font-bold text-slate-900 tracking-tight truncate">
                  {activeRoom?.name ?? '家庭频道'}
                </h2>
                <div className="flex items-center gap-1.5 text-xs text-slate-500 truncate">
                  <Lock className="w-3 h-3 text-sky-600 shrink-0" />
                  <span>AES-256-GCM 端到端加密</span>
                  <span aria-hidden="true">·</span>
                  <span className="truncate">{activeRoom?.description || '家庭私密会话'}</span>
                </div>
              </div>
            </div>

            <div className="flex items-center gap-2 shrink-0">
              <button
                type="button"
                onClick={() => setShowCipherInspector((v) => !v)}
                className={`min-h-[38px] px-3 py-1.5 rounded-xl border text-xs font-semibold inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 transition-colors ${
                  showCipherInspector
                    ? 'border-sky-200 bg-sky-50 text-sky-700'
                    : 'border-slate-200 bg-white hover:bg-slate-50 text-slate-700'
                }`}
              >
                {showCipherInspector ? (
                  <EyeOff className="w-3.5 h-3.5" />
                ) : (
                  <Eye className="w-3.5 h-3.5" />
                )}
                <span className="hidden sm:inline">
                  {showCipherInspector ? '隐藏密文' : '密文检视'}
                </span>
              </button>

              <button
                type="button"
                onClick={() => {
                  setSecurityModalTab('passphrase');
                  setPinModalMsg(null);
                  setPassphraseDraft(passphrase);
                  setPassphraseModalMsg(null);
                  setShowSecurityModal(true);
                }}
                className="min-h-[38px] px-3 py-1.5 rounded-xl border border-slate-200 bg-white hover:bg-slate-50 text-xs font-semibold text-slate-700 inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 transition-colors"
              >
                <KeyRound className="w-3.5 h-3.5 text-sky-600" />
                <span>加密口令</span>
              </button>
            </div>
          </div>

          {/* Message Feed */}
          <div className="flex-1 overflow-y-auto px-4 sm:px-6 py-5 space-y-4 bg-[#F8FAFC]">
            {roomMessages.length === 0 ? (
              <div className="h-full flex flex-col items-center justify-center text-center space-y-2 px-4">
                <div className="w-11 h-11 rounded-2xl bg-white border border-slate-200 flex items-center justify-center text-slate-400">
                  <MessageSquare className="w-5 h-5" />
                </div>
                <div className="text-sm font-semibold text-slate-700">当前频道暂无消息</div>
                <p className="text-xs text-slate-500 max-w-xs leading-relaxed">
                  输入文字后将在客户端本机使用家庭共享密钥加密，并通过 WSS 实时转发。
                </p>
              </div>
            ) : (
              roomMessages.map((msg) => {
                const isMine = msg.senderId === currentUser?.id;
                return (
                  <div
                    key={msg.id}
                    className={`flex items-end gap-2.5 ${isMine ? 'justify-end' : 'justify-start'}`}
                  >
                    {!isMine && (
                      <div className="w-8 h-8 rounded-xl bg-white border border-slate-200 text-slate-800 flex items-center justify-center text-xs font-bold shrink-0">
                        {msg.senderName.slice(0, 1)}
                      </div>
                    )}
                    <div
                      className={`max-w-[78%] sm:max-w-[68%] flex flex-col ${
                        isMine ? 'items-end' : 'items-start'
                      }`}
                    >
                      <span className="text-[11px] text-slate-500 mb-1 tabular-nums">
                        {msg.senderName} · {msg.senderRole} · {formatTime(msg.createdAt, hydrated)}
                      </span>
                      <div
                        className={`px-4 py-2.5 rounded-2xl text-sm leading-relaxed ${
                          isMine
                            ? 'bg-sky-600 text-white'
                            : 'bg-white border border-slate-200/90 text-slate-900'
                        }`}
                      >
                        {msg.plaintext}
                      </div>
                      {showCipherInspector && (
                        <div className="mt-1 px-2.5 py-1 rounded-lg bg-slate-100/90 border border-slate-200/70 text-[10px] font-mono text-slate-500 max-w-full break-all">
                          IV {msg.ivPreview} · ENC {msg.ciphertextPreview}
                        </div>
                      )}
                    </div>
                  </div>
                );
              })
            )}
            <div ref={listEndRef} />
          </div>

          {/* Bottom Message Composer */}
          <div className="px-4 sm:px-6 py-3.5 bg-white border-t border-slate-200/80 flex items-center gap-3 shrink-0">
            <input
              type="text"
              value={draft}
              onChange={(e) => setDraft(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !e.shiftKey) {
                  e.preventDefault();
                  handleSend();
                }
              }}
              placeholder={server.running ? '输入家庭端到端加密消息...' : '服务端离线，暂不可发送'}
              disabled={!server.running}
              className="flex-1 min-h-[44px] px-4 py-2.5 text-sm bg-slate-50 border border-slate-200 rounded-xl text-slate-900 placeholder:text-slate-400 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-sky-600 focus-visible:bg-white disabled:opacity-60 transition-colors"
            />
            <button
              type="button"
              onClick={handleSend}
              disabled={!server.running || !draft.trim()}
              className="min-h-[44px] min-w-[44px] px-5 py-2.5 rounded-xl bg-sky-600 hover:bg-sky-700 disabled:bg-slate-200 disabled:text-slate-400 text-white flex items-center justify-center gap-2 text-sm font-semibold transition-colors whitespace-nowrap shrink-0"
            >
              <Send className="w-4 h-4" />
              <span className="hidden sm:inline">发送</span>
            </button>
          </div>
        </section>
      </div>

      {/* Security Settings Modal: PIN + E2EE Passphrase */}
      {showSecurityModal && (
        <div className="fixed inset-0 z-50 bg-slate-900/45 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white border border-slate-200 rounded-2xl w-full max-w-md p-6 space-y-5">
            <div className="flex items-center justify-between gap-3">
              <h3 className="text-base font-bold text-slate-900 truncate">
                安全与口令设置（{currentUser?.displayName}）
              </h3>
              <button
                type="button"
                onClick={() => setShowSecurityModal(false)}
                className="min-h-[38px] min-w-[38px] flex items-center justify-center rounded-xl hover:bg-slate-100 text-slate-500 shrink-0"
                aria-label="关闭安全设置"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="grid grid-cols-2 gap-1 p-1 bg-slate-100 rounded-xl">
              <button
                type="button"
                onClick={() => setSecurityModalTab('pin')}
                className={`min-h-[38px] py-1.5 text-xs font-semibold rounded-lg transition-colors ${
                  securityModalTab === 'pin'
                    ? 'bg-white text-slate-900 shadow-xs'
                    : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                修改登录 PIN
              </button>
              <button
                type="button"
                onClick={() => setSecurityModalTab('passphrase')}
                className={`min-h-[38px] py-1.5 text-xs font-semibold rounded-lg transition-colors ${
                  securityModalTab === 'passphrase'
                    ? 'bg-white text-slate-900 shadow-xs'
                    : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                更新家庭加密口令
              </button>
            </div>

            {securityModalTab === 'pin' ? (
              <form onSubmit={handlePinChangeSubmit} className="space-y-3.5">
                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                    当前 PIN 码
                  </label>
                  <input
                    type="password"
                    value={pinCurrent}
                    onChange={(e) => setPinCurrent(e.target.value)}
                    className={`${INPUT_CLASS} font-mono`}
                  />
                </div>
                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                    新 PIN 码（至少 4 位）
                  </label>
                  <input
                    type="password"
                    value={pinNext}
                    onChange={(e) => setPinNext(e.target.value)}
                    className={`${INPUT_CLASS} font-mono`}
                  />
                </div>
                {pinModalMsg && (
                  <div className="p-3 rounded-xl bg-slate-50 border border-slate-200 text-xs text-slate-700">
                    {pinModalMsg}
                  </div>
                )}
                <div className="flex justify-end gap-2 pt-2">
                  <button
                    type="button"
                    onClick={() => setShowSecurityModal(false)}
                    className="min-h-[40px] px-4 py-2 text-xs font-semibold text-slate-600 hover:bg-slate-100 rounded-xl"
                  >
                    关闭
                  </button>
                  <button
                    type="submit"
                    className="min-h-[40px] px-4 py-2 text-xs font-semibold text-white bg-sky-600 hover:bg-sky-700 rounded-xl"
                  >
                    确认修改
                  </button>
                </div>
              </form>
            ) : (
              <form onSubmit={handlePassphraseSubmit} className="space-y-3.5">
                <p className="text-xs text-slate-500 leading-relaxed">
                  输入新的家庭共享口令后，将立即重算本机解密密钥并同步到当前已保存的家庭账号。
                </p>
                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                    家庭共享加密口令（至少 4 位）
                  </label>
                  <input
                    type="password"
                    value={passphraseDraft}
                    onChange={(e) => setPassphraseDraft(e.target.value)}
                    className={`${INPUT_CLASS} font-mono`}
                  />
                </div>
                {passphraseModalMsg && (
                  <div className="p-3 rounded-xl bg-teal-50 border border-teal-200 text-xs text-teal-800">
                    {passphraseModalMsg}
                  </div>
                )}
                <div className="flex justify-end gap-2 pt-2">
                  <button
                    type="button"
                    onClick={() => setShowSecurityModal(false)}
                    className="min-h-[40px] px-4 py-2 text-xs font-semibold text-slate-600 hover:bg-slate-100 rounded-xl"
                  >
                    关闭
                  </button>
                  <button
                    type="submit"
                    className="min-h-[40px] px-4 py-2 text-xs font-semibold text-white bg-sky-600 hover:bg-sky-700 rounded-xl"
                  >
                    更新口令
                  </button>
                </div>
              </form>
            )}
          </div>
        </div>
      )}

      {/* Create Room Modal */}
      {showCreateRoom && (
        <div className="fixed inset-0 z-50 bg-slate-900/45 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white border border-slate-200 rounded-2xl w-full max-w-md p-6 space-y-5">
            <div className="flex items-center justify-between gap-3">
              <h3 className="text-base font-bold text-slate-900">新建家庭私密频道</h3>
              <button
                type="button"
                onClick={() => setShowCreateRoom(false)}
                className="min-h-[38px] min-w-[38px] flex items-center justify-center rounded-xl hover:bg-slate-100 text-slate-500"
                aria-label="关闭新建频道"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <form onSubmit={handleCreateRoomSubmit} className="space-y-3.5">
              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                  频道名称
                </label>
                <input
                  type="text"
                  value={newRoomName}
                  onChange={(e) => setNewRoomName(e.target.value)}
                  placeholder="例如：周末买菜清单"
                  className={INPUT_CLASS}
                />
              </div>
              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1.5">
                  用途说明
                </label>
                <input
                  type="text"
                  value={newRoomDesc}
                  onChange={(e) => setNewRoomDesc(e.target.value)}
                  placeholder="可选"
                  className={INPUT_CLASS}
                />
              </div>
              <div className="flex justify-end gap-2 pt-2">
                <button
                  type="button"
                  onClick={() => setShowCreateRoom(false)}
                  className="min-h-[40px] px-4 py-2 text-xs font-semibold text-slate-600 hover:bg-slate-100 rounded-xl"
                >
                  取消
                </button>
                <button
                  type="submit"
                  className="min-h-[40px] px-4 py-2 text-xs font-semibold text-white bg-sky-600 hover:bg-sky-700 rounded-xl"
                >
                  创建频道
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Multi-Family Account Switcher Modal */}
      {showAccountSwitcher && (
        <div className="fixed inset-0 z-50 bg-slate-900/45 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white border border-slate-200 rounded-2xl w-full max-w-md p-6 space-y-5">
            <div className="flex items-start justify-between gap-3">
              <div>
                <h3 className="text-base font-bold text-slate-900">切换家庭与账号</h3>
                <p className="text-xs text-slate-500 mt-1">
                  点击已保存的家庭即可切换对应 HTTPS 域名与加密聊天室，不同家庭数据彼此完全隔离。
                </p>
              </div>
              <button
                type="button"
                onClick={() => setShowAccountSwitcher(false)}
                className="min-h-[38px] min-w-[38px] flex items-center justify-center rounded-xl hover:bg-slate-100 text-slate-500 shrink-0"
                aria-label="关闭切换窗口"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="divide-y divide-slate-200/70 border border-slate-200 rounded-xl max-h-72 overflow-y-auto">
              {savedAccounts.length === 0 ? (
                <div className="p-5 text-xs text-slate-500 text-center">
                  暂无已保存的家庭账号，请点击下方按钮扫码加入
                </div>
              ) : (
                savedAccounts.map((acc) => {
                  const isCurrent = acc.accountKey === activeAccountKey;
                  return (
                    <div
                      key={acc.accountKey}
                      className={`px-4 py-3 flex items-center justify-between gap-3 transition-colors ${
                        isCurrent ? 'bg-sky-50/60' : 'bg-white hover:bg-slate-50'
                      }`}
                    >
                      <button
                        type="button"
                        onClick={() => {
                          onSwitchSavedAccount(acc.accountKey);
                          setPassphrase(acc.passphrase || 'warm-home-2026');
                          setPendingTarget(null);
                          setShowAccountSwitcher(false);
                        }}
                        className="min-w-0 flex-1 text-left"
                      >
                        <div className="flex items-center gap-2">
                          <span className="text-sm font-semibold text-slate-900 truncate">
                            {acc.familyName}
                          </span>
                          {isCurrent && (
                            <span className="text-xs font-semibold text-sky-700 shrink-0">
                              当前
                            </span>
                          )}
                        </div>
                        <div className="text-xs text-slate-600 truncate mt-0.5">
                          {acc.displayName} · {acc.roleLabel}
                          {acc.isAdmin ? ' · 管理员' : ''}
                        </div>
                        <div className="text-[11px] font-mono text-slate-400 truncate mt-0.5">
                          {acc.serverUrl}
                        </div>
                      </button>
                      <div className="flex items-center gap-1 shrink-0">
                        {isCurrent && <CheckCircle2 className="w-4 h-4 text-sky-600" />}
                        <button
                          type="button"
                          onClick={() => onRemoveSavedAccount(acc.accountKey)}
                          className="min-h-[36px] min-w-[36px] flex items-center justify-center rounded-lg text-slate-400 hover:text-red-600 hover:bg-red-50 transition-colors"
                          title="移除此账号"
                          aria-label={`移除 ${acc.familyName}`}
                        >
                          <Trash2 className="w-4 h-4" />
                        </button>
                      </div>
                    </div>
                  );
                })
              )}
            </div>

            <div className="flex items-center justify-between gap-2.5 pt-1">
              <button
                type="button"
                onClick={() => setShowAccountSwitcher(false)}
                className="min-h-[42px] px-4 py-2 text-xs font-semibold text-slate-600 hover:bg-slate-100 rounded-xl whitespace-nowrap shrink-0"
              >
                关闭
              </button>
              <button
                type="button"
                onClick={startAddAccountFlow}
                className="flex-1 min-h-[42px] px-4 py-2 rounded-xl bg-sky-600 hover:bg-sky-700 text-white text-xs font-semibold flex items-center justify-center gap-1.5 transition-colors whitespace-nowrap shrink-0"
              >
                <UserPlus className="w-4 h-4" />
                添加家庭账号（扫码加入）
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
