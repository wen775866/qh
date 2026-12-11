'use client';

import { useState, useEffect, useRef } from 'react';
import {
  Play,
  Square,
  Copy,
  Check,
  Database,
  Users,
  Trash2,
  Cloud,
  Sparkles,
  Settings,
  Download,
  Image as ImageIcon,
  FileSpreadsheet,
  MessageSquareText,
  KeyRound,
  ClipboardPaste,
  Lock,
  QrCode,
  Upload,
  UserPlus,
  X,
} from 'lucide-react';
import type { ChatMessage, ChatRoom, FamilyMember, ServerState } from './FrontendChatView';

export interface ConsoleAdminState {
  configured: boolean;
  unlocked: boolean;
  username: string;
  error: string | null;
}

type BackendTab = 'server' | 'tunnel' | 'ai';
type RamProfile = 4 | 8 | 12;
type FormType = 'BILL' | 'TODO' | 'CHAT_SUMMARY';

interface OfflineModelSpec {
  id: string;
  name: string;
  sizeMb: number;
  minRamGb: number;
  tier: 'low' | 'medium' | 'high';
  summary: string;
}

interface FormRowItem {
  item: string;
  category: string;
  amountOrValue: string;
  dateOrOwner: string;
  notes: string;
}

interface ExtractedForm {
  id: string;
  formType: FormType;
  title: string;
  rows: FormRowItem[];
  csvContent: string;
  modelUsed: string;
}

const OFFLINE_MODELS: OfflineModelSpec[] = [
  {
    id: 'gemma-3-1b-int4',
    name: 'Gemma-3 1B Int4（轻量版）',
    sizeMb: 554,
    minRamGb: 4,
    tier: 'low',
    summary: '内存占用低，适合 4GB 老旧安卓机日常整理聊天清单与基础账单',
  },
  {
    id: 'qwen2.5-1.5b-int4',
    name: 'Qwen2.5 1.5B Int4（中文均衡版）',
    sizeMb: 980,
    minRamGb: 6,
    tier: 'medium',
    summary: '中文小票、外卖账单和家庭对话归纳准确率高，推荐 6-8GB 手机',
  },
  {
    id: 'gemma-2-2b-int4',
    name: 'Gemma-2 2B Int4（增强版）',
    sizeMb: 1350,
    minRamGb: 8,
    tier: 'medium',
    summary: '长段聊天纪要与多笔复合账单整理能力更强，适合 8GB 内存设备',
  },
  {
    id: 'qwen2.5-3b-int4',
    name: 'Qwen2.5 3B Int4（旗舰中文版）',
    sizeMb: 2100,
    minRamGb: 12,
    tier: 'high',
    summary: '复杂多行账单、混合聊天上下文结构化提取最佳，适合 12GB+ 旗舰机',
  },
];

const SAMPLE_BILL_TEXT = `永辉超市(滨江店) 2026-12-10
精选猪肋排 58.60元
有机西兰花 9.80元
红颜草莓 2盒 45.00元
伊利纯牛奶 1箱 49.90元
家用燃气费代缴 120.00元`;

const SAMPLE_CHAT_TEXT = `妈妈: 今晚做糖醋排骨和清炒西兰花，还买了草莓
爸爸: 好的，我接小明顺便去药店买两盒维C 36元
小明: 周六郊游需要带防晒霜、野餐垫和两箱矿泉水`;

function parseStructuredRows(rawText: string, formType: FormType): FormRowItem[] {
  const lines = rawText
    .split('\n')
    .map((l) => l.trim())
    .filter(Boolean);
  const amountRegex = /(?:¥|￥|RMB)?\s*(\d+(?:\.\d{1,2})?)\s*元/;
  const dateRegex = /(\d{4}[-/.]\d{1,2}[-/.]\d{1,2}|今天|明天|今晚|周[一二三四五六日天])/;

  const rows: FormRowItem[] = [];
  for (const line of lines) {
    const amountMatch = line.match(amountRegex);
    const dateMatch = line.match(dateRegex);
    if (formType === 'BILL' && !amountMatch && line.length < 4) continue;

    let category = formType === 'BILL' ? '日常消费' : '家庭事项';
    if (/菜|水果|草莓|牛奶|排骨|餐|超市/.test(line)) category = '餐饮买菜';
    else if (/电费|水费|燃气|物业/.test(line)) category = '家庭缴费';
    else if (/药|医院|维C/.test(line)) category = '医疗健康';
    else if (/买|带|接|郊游|野餐/.test(line)) category = '待办采购';

    rows.push({
      item: line.slice(0, 28),
      category,
      amountOrValue: amountMatch ? `¥${amountMatch[1]}` : '-',
      dateOrOwner: dateMatch ? dateMatch[1] : line.includes(':') ? line.split(':')[0] : '待确认',
      notes: line.length > 28 ? line.slice(28, 60) : '离线识别',
    });
  }

  if (rows.length === 0) {
    rows.push({
      item: rawText.slice(0, 28) || '空记录',
      category: '待归档',
      amountOrValue: '-',
      dateOrOwner: '今天',
      notes: '已归档文本',
    });
  }
  return rows;
}

function buildCsv(rows: FormRowItem[]): string {
  const header = '项目/商户,分类,金额/数值,日期/负责人,备注';
  const body = rows
    .map((r) =>
      [r.item, r.category, r.amountOrValue, r.dateOrOwner, r.notes]
        .map((cell) => `"${cell.replace(/"/g, '""')}"`)
        .join(',')
    )
    .join('\n');
  return `${header}\n${body}`;
}

interface BackendServerViewProps {
  server: ServerState;
  members: FamilyMember[];
  rooms: ChatRoom[];
  messages: ChatMessage[];
  lastCopiedCredential: string;
  latestPairingPayload: string;
  consoleAdmin: ConsoleAdminState;
  onSetupConsoleAdmin: (username: string, password: string, confirmPassword: string) => void;
  onLoginConsoleAdmin: (username: string, password: string) => void;
  onLockConsole: () => void;
  onStartServer: (familyName: string, port: number) => void;
  onStopServer: () => void;
  onAuthorizePhone: (phone: string, note: string) => string | null;
  onRevokeAuthorizedPhone: (phone: string) => void;
  onToggleRegistrationLock: (locked: boolean) => void;
  onToggleMemberOnline: (memberId: string) => void;
  onResetMemberPin: (memberId: string, newPin: string) => void;
  onRemoveMember: (memberId: string) => void;
  onApplyTokenConfig: (
    rawTokenOrBundle: string,
    domain: string,
    familyId: string,
    adminAccount: string
  ) => void;
  onStartTunnel: (domain: string, token: string) => void;
  onStopTunnel: () => void;
  onResetPairing: () => void;
}

function decodePairingInput(raw: string): {
  tunnelToken?: string;
  tunnelDomain?: string;
  familyId?: string;
  authorizedAccount?: string;
} | null {
  const trimmed = raw.trim();
  if (!trimmed) return null;
  const mapObj = (obj: Record<string, unknown>) => ({
    tunnelToken:
      (typeof obj.tunnelToken === 'string' && obj.tunnelToken) ||
      (typeof obj.token === 'string' && obj.token) ||
      undefined,
    tunnelDomain:
      (typeof obj.tunnelDomain === 'string' && obj.tunnelDomain) ||
      (typeof obj.url === 'string' && obj.url) ||
      (typeof obj.domain === 'string' && obj.domain ? `https://${obj.domain}` : '') ||
      undefined,
    familyId:
      (typeof obj.familyId === 'string' && obj.familyId) ||
      (typeof obj.tunnelId === 'string' && obj.tunnelId) ||
      undefined,
    authorizedAccount:
      (typeof obj.authorizedAccount === 'string' && obj.authorizedAccount) ||
      (typeof obj.phone === 'string' && obj.phone) ||
      undefined,
  });

  if (trimmed.toUpperCase().startsWith('HEARTH1:')) {
    try {
      const b64url = trimmed.slice(8).trim();
      const b64 = b64url.replace(/-/g, '+').replace(/_/g, '/');
      const pad = b64.length % 4 === 0 ? '' : '='.repeat(4 - (b64.length % 4));
      const binary = atob(b64 + pad);
      const bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0));
      const jsonStr = new TextDecoder().decode(bytes);
      return mapObj(JSON.parse(jsonStr) as Record<string, unknown>);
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
  const cliMatch = trimmed.match(/--token\s+([^\s"']+)/);
  if (cliMatch) {
    return { tunnelToken: cliMatch[1].trim() };
  }
  return { tunnelToken: trimmed };
}

function normalizePhone(raw: string): string {
  return raw.trim().replace(/[\s-]+/g, '');
}

function isMemberMatchingAdmin(member: FamilyMember, authorizedAdminAccount: string): boolean {
  const adminAcc = authorizedAdminAccount.trim();
  if (!adminAcc) return false;
  const normAdmin = normalizePhone(adminAcc).toLowerCase();
  return Boolean(member.phone) && normalizePhone(member.phone ?? '').toLowerCase() === normAdmin;
}

export default function BackendServerView({
  server,
  members,
  rooms,
  messages,
  lastCopiedCredential,
  latestPairingPayload,
  consoleAdmin,
  onSetupConsoleAdmin,
  onLoginConsoleAdmin,
  onLockConsole,
  onStartServer,
  onStopServer,
  onAuthorizePhone,
  onRevokeAuthorizedPhone,
  onToggleRegistrationLock,
  onToggleMemberOnline,
  onResetMemberPin,
  onRemoveMember,
  onApplyTokenConfig,
  onStartTunnel,
  onStopTunnel,
  onResetPairing,
}: BackendServerViewProps) {
  const [activeTab, setActiveTab] = useState<BackendTab>('server');
  const [familyName, setFamilyName] = useState(server.familyName);
  const [portInput, setPortInput] = useState(String(server.port));
  const [copiedKey, setCopiedKey] = useState<string | null>(null);
  const [backendPhoneInput, setBackendPhoneInput] = useState('');
  const [backendPhoneNote, setBackendPhoneNote] = useState('');
  const [backendPhoneNotice, setBackendPhoneNotice] = useState<{ ok: boolean; text: string } | null>(
    null
  );

  // Console admin first-run setup & login form inputs
  const [gateUsername, setGateUsername] = useState(consoleAdmin.username);
  const [gatePassword, setGatePassword] = useState('');
  const [gateConfirmPassword, setGateConfirmPassword] = useState('');

  // QR Scanner modal state
  const [showQrScannerModal, setShowQrScannerModal] = useState(false);
  const [qrScanInput, setQrScanInput] = useState('');
  const [qrScanError, setQrScanError] = useState<string | null>(null);
  const qrImageInputRef = useRef<HTMLInputElement | null>(null);

  // Member PIN reset, delete & unbind confirmation modal state
  const [resettingMember, setResettingMember] = useState<FamilyMember | null>(null);
  const [deletingMember, setDeletingMember] = useState<FamilyMember | null>(null);
  const [resetPinInput, setResetPinInput] = useState('');
  const [showResetPairingConfirm, setShowResetPairingConfirm] = useState(false);

  // Paste-to-pair Tunnel state
  const [pasteInput, setPasteInput] = useState('');
  const [customDomain, setCustomDomain] = useState(server.tunnelPublicUrl ?? '');
  const [tunnelToken, setTunnelToken] = useState(server.tunnelToken);
  const [familyIdInput, setFamilyIdInput] = useState(server.boundFamilyId);
  const [adminAccountInput, setAdminAccountInput] = useState(server.authorizedAdminAccount);
  const [pasteNotice, setPasteNotice] = useState<string | null>(null);

  // Admin Offline AI state
  const [ramProfile, setRamProfile] = useState<RamProfile>(8);
  const [useCnMirror, setUseCnMirror] = useState(true);
  const [aiUnlockedAccount, setAiUnlockedAccount] = useState<string>('');
  const [adminVerifyInput, setAdminVerifyInput] = useState<string>(server.authorizedAdminAccount);
  const [adminPinVerifyInput, setAdminPinVerifyInput] = useState<string>('');
  const [adminVerifyError, setAdminVerifyError] = useState<string | null>(null);
  const [downloadedModelIds, setDownloadedModelIds] = useState<string[]>(['qwen2.5-1.5b-int4']);
  const [loadedModelId, setLoadedModelId] = useState<string | null>('qwen2.5-1.5b-int4');
  const [downloadingId, setDownloadingId] = useState<string | null>(null);
  const [downloadPct, setDownloadPct] = useState<number>(0);

  const [formType, setFormType] = useState<FormType>('BILL');
  const [aiInputText, setAiInputText] = useState(SAMPLE_BILL_TEXT);
  const [uploadedImageName, setUploadedImageName] = useState<string | null>(null);
  const [showRoomImportModal, setShowRoomImportModal] = useState(false);
  const [selectedImportRoomId, setSelectedImportRoomId] = useState<string>(rooms[0]?.id ?? 'living-room');
  const [importPassphrase, setImportPassphrase] = useState('warm-home-2026');
  const [importStatusNote, setImportStatusNote] = useState<string | null>(null);
  const [forms, setForms] = useState<ExtractedForm[]>(() => {
    const initialRows = parseStructuredRows(SAMPLE_BILL_TEXT, 'BILL');
    return [
      {
        id: 'form-initial',
        formType: 'BILL',
        title: '家庭账单支出明细表',
        rows: initialRows,
        csvContent: buildCsv(initialRows),
        modelUsed: 'Qwen2.5 1.5B Int4（中文均衡版）',
      },
    ];
  });

  const downloadTimerRef = useRef<ReturnType<typeof setInterval> | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const currentPairingSig = `${server.paired}:${server.boundFamilyId}:${server.authorizedAdminAccount}:${server.tunnelPublicUrl ?? ''}:${server.tunnelToken}`;
  const [prevPairingSig, setPrevPairingSig] = useState(currentPairingSig);

  if (currentPairingSig !== prevPairingSig) {
    setPrevPairingSig(currentPairingSig);
    setCustomDomain(server.tunnelPublicUrl ?? '');
    setTunnelToken(server.tunnelToken);
    setFamilyIdInput(server.boundFamilyId);
    setAdminAccountInput(server.authorizedAdminAccount);
    setAdminVerifyInput(server.authorizedAdminAccount);
    if (!server.paired || !server.authorizedAdminAccount) {
      setAiUnlockedAccount('');
      setAdminPinVerifyInput('');
      setPasteInput('');
      setPasteNotice(null);
    }
  }

  useEffect(() => {
    return () => {
      if (downloadTimerRef.current) clearInterval(downloadTimerRef.current);
    };
  }, []);

  const loopbackOrigin = `http://127.0.0.1:${server.port}`;
  const onlineCount = server.running ? members.filter((m) => m.online).length : 0;

  const recommendedTier: OfflineModelSpec['tier'] =
    ramProfile >= 12 ? 'high' : ramProfile >= 6 ? 'medium' : 'low';

  const activeModelName =
    OFFLINE_MODELS.find((m) => m.id === loadedModelId)?.name ?? '离线 OCR + 本地结构化解析';

  const isAiAuthorized =
    Boolean(server.authorizedAdminAccount) &&
    aiUnlockedAccount.trim().toLowerCase() === server.authorizedAdminAccount.trim().toLowerCase();

  const handleUnlockAi = (e: React.FormEvent) => {
    e.preventDefault();
    if (!server.authorizedAdminAccount) {
      setAdminVerifyError('尚未收到管理端下发的授权账号，请先完成前端/管理端配对');
      return;
    }
    const adminMember =
      members.find((m) => isMemberMatchingAdmin(m, server.authorizedAdminAccount)) ??
      members.find((m) => Boolean(m.isAdmin));
    const entered = adminVerifyInput.trim().toLowerCase();
    const enteredPhone = normalizePhone(adminVerifyInput).toLowerCase();
    const adminPhoneNorm = normalizePhone(server.authorizedAdminAccount).toLowerCase();
    const matchesAdminAccount =
      entered === server.authorizedAdminAccount.trim().toLowerCase() ||
      enteredPhone === adminPhoneNorm ||
      (Boolean(adminMember) && entered === adminMember!.displayName.trim().toLowerCase());
    if (!matchesAdminAccount) {
      setAdminVerifyError(
        `账号与管理端指定管理员（${server.authorizedAdminAccount}）不匹配，拒绝开启离线 AI`
      );
      return;
    }
    if (!adminMember) {
      setAdminVerifyError(
        `管理员（${server.authorizedAdminAccount}）尚未在前端激活账号并设定 PIN 码，请先前往「前端界面」完成管理员首次激活`
      );
      return;
    }
    if (!adminPinVerifyInput || adminMember.pin !== adminPinVerifyInput) {
      setAdminVerifyError('管理员个人 PIN 码错误，拒绝开启离线 AI');
      return;
    }
    setAdminVerifyError(null);
    setAdminPinVerifyInput('');
    setAiUnlockedAccount(server.authorizedAdminAccount);
  };

  const applyPastedValue = (raw: string) => {
    setPasteInput(raw);
    const parsed = decodePairingInput(raw);
    if (!parsed) return;
    if (parsed.tunnelToken) setTunnelToken(parsed.tunnelToken);
    if (parsed.tunnelDomain) setCustomDomain(parsed.tunnelDomain);
    if (parsed.familyId) setFamilyIdInput(parsed.familyId);
    if (parsed.authorizedAccount) {
      setAdminAccountInput(parsed.authorizedAccount);
      setAdminVerifyInput(parsed.authorizedAccount);
    }
    setPasteNotice(
      parsed.tunnelDomain || parsed.authorizedAccount
        ? '已自动识别配对包（域名、Token、家庭 ID 与 AI 管理员已填入）'
        : '已填入纯隧道 Token，请核对专属域名与 AI 管理员账号'
    );
  };

  const handlePasteFromClipboard = async () => {
    let text = '';
    try {
      text = await navigator.clipboard.readText();
    } catch {
      // Fallback to in-app copied credential when browser blocks iframe clipboard read
    }
    const resolved = text.trim() || lastCopiedCredential.trim();
    if (!resolved) {
      setPasteNotice('剪贴板暂无内容，请先在「前端界面」连接管理端后复制配对包或 Token');
      return;
    }
    applyPastedValue(resolved);
  };

  const handleCopy = async (key: string, value: string) => {
    try {
      await navigator.clipboard.writeText(value);
      setCopiedKey(key);
      setTimeout(() => setCopiedKey((prev) => (prev === key ? null : prev)), 1500);
    } catch {
      // Ignore clipboard permission denial
    }
  };

  const handleStartDownload = (modelId: string) => {
    if (downloadingId) return;
    setDownloadingId(modelId);
    setDownloadPct(5);
    if (downloadTimerRef.current) clearInterval(downloadTimerRef.current);
    downloadTimerRef.current = setInterval(() => {
      setDownloadPct((prev) => {
        if (prev >= 100) {
          if (downloadTimerRef.current) clearInterval(downloadTimerRef.current);
          setDownloadingId(null);
          setDownloadedModelIds((ids) => (ids.includes(modelId) ? ids : [...ids, modelId]));
          setLoadedModelId(modelId);
          return 100;
        }
        return Math.min(100, prev + 19);
      });
    }, 180);
  };

  const handleCancelDownload = () => {
    if (downloadTimerRef.current) clearInterval(downloadTimerRef.current);
    setDownloadingId(null);
    setDownloadPct(0);
  };

  const handleImageUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setUploadedImageName(file.name);
    setFormType('BILL');
    setAiInputText(
      `[离线 ML Kit OCR 识别自图片: ${file.name}]\n` + SAMPLE_BILL_TEXT
    );
  };

  const handleImportRoomMessages = () => {
    if (importPassphrase.trim().length < 4) return;
    const room = rooms.find((r) => r.id === selectedImportRoomId) ?? rooms[0];
    const roomMsgs = messages.filter((m) => m.roomId === (room?.id ?? 'living-room'));
    const text = roomMsgs.map((m) => `${m.senderName}: ${m.plaintext}`).join('\n');
    setFormType('CHAT_SUMMARY');
    setUploadedImageName(null);
    setAiInputText(text || SAMPLE_CHAT_TEXT);
    setImportStatusNote(
      `已使用口令在服务端本机内存中解密「${room?.name ?? '家庭频道'}」${roomMsgs.length} 条记录（原文不落盘）`
    );
    setShowRoomImportModal(false);
  };

  const handleDownloadCsv = (form: ExtractedForm) => {
    const bom = '\uFEFF';
    const blob = new Blob([bom + form.csvContent], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `${form.title}.csv`;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    URL.revokeObjectURL(url);
  };

  const handleRunExtraction = () => {
    if (!aiInputText.trim()) return;
    const rows = parseStructuredRows(aiInputText, formType);
    const title =
      formType === 'BILL'
        ? '家庭账单支出明细表'
        : formType === 'TODO'
        ? '家庭采购与待办表单'
        : '家庭聊天事项整理表';
    const created: ExtractedForm = {
      id: `form-${Date.now()}`,
      formType,
      title,
      rows,
      csvContent: buildCsv(rows),
      modelUsed: activeModelName,
    };
    setForms((prev) => [created, ...prev]);
  };

  const applyQrPayloadAndStart = (rawPayload: string): boolean => {
    const parsed = decodePairingInput(rawPayload);
    if (!parsed || !parsed.tunnelToken) {
      setQrScanError('未能从二维码内容中识别到有效的隧道 Token，请核对后重试。');
      return false;
    }
    setQrScanError(null);
    setPasteInput(rawPayload.trim());
    setTunnelToken(parsed.tunnelToken);
    if (parsed.tunnelDomain) setCustomDomain(parsed.tunnelDomain);
    if (parsed.familyId) setFamilyIdInput(parsed.familyId);
    if (parsed.authorizedAccount) {
      setAdminAccountInput(parsed.authorizedAccount);
      setAdminVerifyInput(parsed.authorizedAccount);
    }
    setPasteNotice(
      parsed.tunnelDomain
        ? `扫码成功！已自动填入域名 ${parsed.tunnelDomain} 与隧道 Token，并启动本地服务与隧道。`
        : '扫码成功！已填入隧道 Token，并启动本地服务与隧道。'
    );
    onApplyTokenConfig(
      parsed.tunnelToken,
      parsed.tunnelDomain ?? '',
      parsed.familyId ?? '',
      parsed.authorizedAccount ?? ''
    );
    setShowQrScannerModal(false);
    setActiveTab('tunnel');
    return true;
  };

  const handleQrImageUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    type BarcodeDetectorCtor = new (opts: { formats: string[] }) => {
      detect: (source: ImageBitmap) => Promise<Array<{ rawValue?: string }>>;
    };
    const detectorCtor = (
      window as unknown as { BarcodeDetector?: BarcodeDetectorCtor }
    ).BarcodeDetector;
    if (!detectorCtor) {
      setQrScanError('当前浏览器不支持图片离线扫码识别，请点击上方「直接识别前端刚生成的二维码」或粘贴内容。');
      return;
    }
    try {
      const bitmap = await createImageBitmap(file);
      const detector = new detectorCtor({ formats: ['qr_code'] });
      const results = await detector.detect(bitmap);
      bitmap.close();
      const raw = results[0]?.rawValue?.trim() ?? '';
      if (!raw) {
        setQrScanError('未在该图片中检测到二维码，请确保二维码清晰完整。');
        return;
      }
      applyQrPayloadAndStart(raw);
    } catch {
      setQrScanError('识别图片二维码失败，请改用「直接识别前端刚生成的二维码」或粘贴文本。');
    }
  };

  if (!consoleAdmin.unlocked) {
    const resolvedUsername = consoleAdmin.configured && !gateUsername ? consoleAdmin.username : gateUsername;
    return (
      <div className="max-w-md mx-auto px-4 py-10">
        <div className="bg-white border border-slate-200 rounded-2xl p-6 space-y-5 shadow-xs">
          <div className="flex items-center gap-3">
            <div className="w-11 h-11 rounded-xl bg-teal-50 text-teal-700 flex items-center justify-center shrink-0">
              <Lock className="w-5 h-5" />
            </div>
            <div>
              <h2 className="text-base font-bold text-slate-900">
                {consoleAdmin.configured ? '服务端管理员登录' : '首次安装 · 设置管理员用户名与密码'}
              </h2>
              <p className="text-xs text-slate-500 mt-0.5">
                {consoleAdmin.configured
                  ? '请输入本机设定的服务端控制台管理员账号'
                  : '设置完成后即可进入服务端界面并扫描前端二维码'}
              </p>
            </div>
          </div>

          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (consoleAdmin.configured) {
                onLoginConsoleAdmin(resolvedUsername, gatePassword);
              } else {
                onSetupConsoleAdmin(resolvedUsername, gatePassword, gateConfirmPassword);
              }
              setGatePassword('');
              setGateConfirmPassword('');
            }}
            className="space-y-3.5"
          >
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">管理员用户名</label>
              <input
                type="text"
                value={resolvedUsername}
                onChange={(e) => setGateUsername(e.target.value)}
                placeholder="例如：admin 或 爸爸"
                className="w-full px-3.5 py-2.5 text-sm bg-white border border-slate-200 rounded-xl focus:outline-none focus:ring-2 focus:ring-teal-600"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                {consoleAdmin.configured ? '管理员密码' : '设置管理员密码（至少 4 位）'}
              </label>
              <input
                type="password"
                value={gatePassword}
                onChange={(e) => setGatePassword(e.target.value)}
                placeholder="输入管理密码"
                className="w-full px-3.5 py-2.5 text-sm bg-white border border-slate-200 rounded-xl focus:outline-none focus:ring-2 focus:ring-teal-600"
              />
            </div>

            {!consoleAdmin.configured && (
              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">确认管理员密码</label>
                <input
                  type="password"
                  value={gateConfirmPassword}
                  onChange={(e) => setGateConfirmPassword(e.target.value)}
                  placeholder="再次输入管理密码"
                  className="w-full px-3.5 py-2.5 text-sm bg-white border border-slate-200 rounded-xl focus:outline-none focus:ring-2 focus:ring-teal-600"
                />
              </div>
            )}

            {consoleAdmin.error && (
              <div className="p-3 rounded-xl bg-red-50 border border-red-200 text-xs text-red-700">
                {consoleAdmin.error}
              </div>
            )}

            <button
              type="submit"
              className="w-full h-11 rounded-xl bg-teal-700 hover:bg-teal-800 text-white text-sm font-medium transition-colors"
            >
              {consoleAdmin.configured ? '登录进入后端界面' : '保存设置并进入后端界面'}
            </button>
          </form>

          <p className="text-[11px] text-slate-500 leading-relaxed">
            Android 服务端实际采用随机盐 PBKDF2-HMAC-SHA256 保存管理员密码于本机 Room 私有库中，防止未授权修改家庭通道配置。
          </p>
        </div>
      </div>
    );
  }

  return (
    <div className="max-w-6xl mx-auto px-4 py-4 md:py-6 space-y-5">
      {/* Console Operator Bar */}
      <div className="flex flex-wrap items-center justify-between gap-3 px-1">
        <div className="text-xs text-slate-600">
          控制台管理员：<span className="font-semibold text-slate-900">{consoleAdmin.username}</span>
          {server.tunnelRunning && server.tunnelPublicUrl
            ? ` · 隧道已连通 ${server.tunnelPublicUrl}`
            : ' · 等待扫描前端二维码配对隧道'}
        </div>
        <div className="flex items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={() => {
              setQrScanError(null);
              setShowQrScannerModal(true);
            }}
            className="px-3 py-1.5 rounded-lg bg-teal-700 hover:bg-teal-800 text-white text-xs font-medium inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 transition-colors"
          >
            <QrCode className="w-3.5 h-3.5" />
            扫描前端二维码
          </button>
          <button
            type="button"
            onClick={onLockConsole}
            className="px-3 py-1.5 rounded-lg border border-slate-200 bg-white hover:bg-slate-50 text-slate-700 text-xs font-medium inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 transition-colors"
          >
            <Lock className="w-3.5 h-3.5" />
            锁定控制台
          </button>
        </div>
      </div>

      {/* Backend Admin Console Internal Navigation Tabs */}
      <div className="bg-white border border-slate-200 rounded-2xl p-1.5 grid grid-cols-3 gap-1.5">
        <button
          type="button"
          onClick={() => setActiveTab('server')}
          className={`min-h-[44px] px-3 py-2 rounded-xl text-xs sm:text-sm font-medium flex items-center justify-center gap-2 transition-colors ${
            activeTab === 'server'
              ? 'bg-teal-700 text-white'
              : 'text-slate-600 hover:bg-slate-50 hover:text-slate-900'
          }`}
        >
          <Settings className="w-4 h-4 shrink-0" />
          <span className="truncate">服务与成员</span>
        </button>

        <button
          type="button"
          onClick={() => setActiveTab('tunnel')}
          className={`min-h-[44px] px-3 py-2 rounded-xl text-xs sm:text-sm font-medium flex items-center justify-center gap-2 transition-colors ${
            activeTab === 'tunnel'
              ? 'bg-teal-700 text-white'
              : 'text-slate-600 hover:bg-slate-50 hover:text-slate-900'
          }`}
        >
          <Cloud className="w-4 h-4 shrink-0" />
          <span className="truncate">隧道与配对</span>
        </button>

        <button
          type="button"
          onClick={() => setActiveTab('ai')}
          className={`min-h-[44px] px-3 py-2 rounded-xl text-xs sm:text-sm font-medium flex items-center justify-center gap-2 transition-colors ${
            activeTab === 'ai'
              ? 'bg-teal-700 text-white'
              : 'text-slate-600 hover:bg-slate-50 hover:text-slate-900'
          }`}
        >
          <Sparkles className="w-4 h-4 shrink-0" />
          <span className="truncate">离线 AI 表单</span>
        </button>
      </div>

      {activeTab === 'server' && (
        <div className="space-y-6">
          {/* Runtime Status & Connection Endpoint Card */}
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-stretch">
            <div
              className={`lg:col-span-7 rounded-2xl p-6 flex flex-col justify-between space-y-6 border ${
                server.running
                  ? 'bg-slate-900 text-white border-slate-800'
                  : 'bg-white text-slate-900 border-slate-200'
              }`}
            >
              <div className="space-y-4">
                <div className="flex items-center justify-between gap-4">
                  <div>
                    <div className="text-lg font-bold">HearthChat 家庭服务端控制台</div>
                    <div
                      className={`text-xs mt-0.5 ${
                        server.running ? 'text-teal-300' : 'text-slate-500'
                      }`}
                    >
                      {server.running
                        ? `Ktor Netty :${server.port} 运行中 · ${
                            server.paired
                              ? `已绑定 ${server.boundFamilyId} · AI 管理员: ${server.authorizedAdminAccount || '待指定'}`
                              : '等待粘贴前端复制的隧道 Token'
                          }`
                        : '服务端已停止 · 点击右侧启动服务'}
                    </div>
                  </div>
                  <span
                    className={`text-xs font-mono px-2.5 py-1 rounded-md ${
                      server.running
                        ? 'bg-teal-950 text-teal-300 border border-teal-800'
                        : 'bg-slate-100 text-slate-600 border border-slate-200'
                    }`}
                  >
                    {server.running ? 'RUNNING' : 'STOPPED'}
                  </span>
                </div>

                {server.running && (
                  <div className="space-y-3 pt-2">
                    <div className="p-3.5 rounded-xl bg-slate-950/70 border border-slate-800 flex items-center justify-between gap-3">
                      <div className="min-w-0">
                        <div className="text-[11px] text-slate-400">
                          {server.tunnelRunning && server.tunnelPublicUrl
                            ? '专属公网 HTTPS 域名（已禁用局域网明文连接）'
                            : '回环本地回源端口（仅限本机 Cloudflare HTTP/2 隧道回源）'}
                        </div>
                        <div className="text-sm font-mono text-teal-300 truncate mt-0.5">
                          {server.tunnelRunning && server.tunnelPublicUrl
                            ? server.tunnelPublicUrl
                            : loopbackOrigin}
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={() =>
                          void handleCopy(
                            'endpoint',
                            server.tunnelRunning && server.tunnelPublicUrl
                              ? server.tunnelPublicUrl
                              : loopbackOrigin
                          )
                        }
                        className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-lg hover:bg-slate-800 text-slate-300 transition-colors shrink-0"
                        title="复制地址"
                      >
                        {copiedKey === 'endpoint' ? (
                          <Check className="w-4 h-4 text-teal-400" />
                        ) : (
                          <Copy className="w-4 h-4" />
                        )}
                      </button>
                    </div>

                    <div className="p-3.5 rounded-xl bg-slate-950/70 border border-slate-800 space-y-1">
                      <div className="text-[11px] text-slate-400">
                        入家准入校验机制（防入家二维码泄露）
                      </div>
                      <div className="text-sm font-semibold text-white">
                        仅允许授权手机号白名单注册（当前 {(server.authorizedPhones ?? []).length} 个授权号）
                      </div>
                      <div className="text-[11px] text-slate-400">
                        JOIN1 二维码仅含域名与家庭编号；未加入白名单的手机号扫码也无法注册
                      </div>
                    </div>
                  </div>
                )}
              </div>

              <div
                className={`grid grid-cols-4 gap-3 pt-4 border-t ${
                  server.running ? 'border-slate-800' : 'border-slate-100'
                }`}
              >
                <div>
                  <div className={`text-xs ${server.running ? 'text-slate-400' : 'text-slate-500'}`}>
                    注册家人
                  </div>
                  <div className="text-lg font-bold font-mono tabular-nums mt-0.5">
                    {members.length}
                  </div>
                </div>
                <div>
                  <div className={`text-xs ${server.running ? 'text-slate-400' : 'text-slate-500'}`}>
                    当前在线
                  </div>
                  <div className="text-lg font-bold font-mono tabular-nums mt-0.5">
                    {onlineCount}
                  </div>
                </div>
                <div>
                  <div className={`text-xs ${server.running ? 'text-slate-400' : 'text-slate-500'}`}>
                    家庭频道
                  </div>
                  <div className="text-lg font-bold font-mono tabular-nums mt-0.5">
                    {rooms.length}
                  </div>
                </div>
                <div>
                  <div className={`text-xs ${server.running ? 'text-slate-400' : 'text-slate-500'}`}>
                    密文消息
                  </div>
                  <div className="text-lg font-bold font-mono tabular-nums mt-0.5">
                    {messages.length}
                  </div>
                </div>
              </div>
            </div>

            {/* Service Control Form */}
            <div className="lg:col-span-5 bg-white border border-slate-200 rounded-2xl p-6 flex flex-col justify-between space-y-5">
              <div className="space-y-4">
                <h2 className="text-base font-bold text-slate-900">服务配置与控制</h2>

                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">家庭名称</label>
                  <input
                    type="text"
                    value={familyName}
                    onChange={(e) => setFamilyName(e.target.value)}
                    disabled={server.running}
                    className="w-full px-3.5 py-2.5 text-sm bg-white border border-slate-200 rounded-xl focus:outline-none focus:ring-2 focus:ring-teal-600 disabled:bg-slate-50 disabled:text-slate-500"
                  />
                </div>

                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">
                    监听端口（默认 3000）
                  </label>
                  <input
                    type="text"
                    value={portInput}
                    onChange={(e) => setPortInput(e.target.value.replace(/\D/g, ''))}
                    disabled={server.running}
                    className="w-full px-3.5 py-2.5 text-sm bg-white border border-slate-200 rounded-xl font-mono focus:outline-none focus:ring-2 focus:ring-teal-600 disabled:bg-slate-50 disabled:text-slate-500"
                  />
                </div>

                <label className="flex items-center justify-between p-3 rounded-xl bg-slate-50 border border-slate-200 cursor-pointer">
                  <div>
                    <div className="text-xs font-semibold text-slate-800">锁定新成员注册</div>
                    <div className="text-[11px] text-slate-500">
                      全家人入群后可开启锁定（前端管理员亦可同步开关）
                    </div>
                  </div>
                  <input
                    type="checkbox"
                    checked={server.registrationLocked}
                    onChange={(e) => onToggleRegistrationLock(e.target.checked)}
                    className="w-4 h-4 accent-teal-700"
                  />
                </label>

                <div className="p-3 rounded-xl bg-slate-50 border border-slate-200 text-[11px] text-slate-600 leading-relaxed">
                  推荐将后端安装在家里常连电源与 Wi-Fi 的闲置安卓手机上，关闭代理/VPN 并使用 Cloudflare HTTP/2 隧道直连，保障长期稳定性。
                </div>
              </div>

              <div className="grid grid-cols-2 gap-3 pt-2">
                <button
                  type="button"
                  disabled={server.running}
                  onClick={() => {
                    const parsed = Number.parseInt(portInput, 10);
                    const port = Number.isFinite(parsed) && parsed >= 1024 && parsed <= 65535 ? parsed : 3000;
                    onStartServer(familyName.trim() || '温暖一家', port);
                  }}
                  className="h-11 rounded-xl bg-teal-700 hover:bg-teal-800 disabled:bg-slate-200 disabled:text-slate-400 text-white text-sm font-medium flex items-center justify-center gap-2 transition-colors whitespace-nowrap shrink-0"
                >
                  <Play className="w-4 h-4" />
                  启动服务
                </button>
                <button
                  type="button"
                  disabled={!server.running}
                  onClick={onStopServer}
                  className="h-11 rounded-xl border border-red-200 text-red-700 hover:bg-red-50 disabled:border-slate-200 disabled:text-slate-400 disabled:hover:bg-transparent text-sm font-medium flex items-center justify-center gap-2 transition-colors whitespace-nowrap shrink-0"
                >
                  <Square className="w-4 h-4" />
                  停止服务
                </button>
              </div>
            </div>
          </div>

          {/* Phone Allowlist Management (Synced with Frontend Admin) */}
          <div className="bg-white border border-slate-200 rounded-2xl p-5 space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 pb-3">
              <div>
                <h2 className="text-sm font-bold text-slate-900">
                  入家授权手机号白名单（与前端管理控制台实时同步）
                </h2>
                <p className="text-xs text-slate-500 mt-0.5">
                  成员扫描 JOIN1 二维码后，服务端仅放行此处已预授权的手机号，并绑定对方设置的聊天昵称
                </p>
              </div>
              <span className="text-xs font-mono text-slate-500 tabular-nums">
                白名单 {(server.authorizedPhones ?? []).length} 个
              </span>
            </div>

            <form
              onSubmit={(e) => {
                e.preventDefault();
                const err = onAuthorizePhone(backendPhoneInput, backendPhoneNote);
                if (err) {
                  setBackendPhoneNotice({ ok: false, text: err });
                } else {
                  setBackendPhoneNotice({
                    ok: true,
                    text: `已将 ${normalizePhone(backendPhoneInput)} 加入本家庭授权白名单`,
                  });
                  setBackendPhoneInput('');
                  setBackendPhoneNote('');
                }
              }}
              className="grid grid-cols-1 sm:grid-cols-12 gap-2.5"
            >
              <input
                type="tel"
                value={backendPhoneInput}
                onChange={(e) => setBackendPhoneInput(e.target.value)}
                placeholder="输入待授权家人手机号（如 13800138088）"
                className="sm:col-span-5 px-3.5 py-2 text-xs bg-white border border-slate-200 rounded-xl font-mono focus:outline-none focus:ring-2 focus:ring-teal-600"
              />
              <input
                type="text"
                value={backendPhoneNote}
                onChange={(e) => setBackendPhoneNote(e.target.value)}
                placeholder="成员备注（可选，如 姑姑）"
                className="sm:col-span-4 px-3.5 py-2 text-xs bg-white border border-slate-200 rounded-xl focus:outline-none focus:ring-2 focus:ring-teal-600"
              />
              <button
                type="submit"
                className="sm:col-span-3 h-10 px-4 rounded-xl bg-teal-700 hover:bg-teal-800 text-white text-xs font-medium inline-flex items-center justify-center gap-1.5 whitespace-nowrap shrink-0 transition-colors"
              >
                <UserPlus className="w-3.5 h-3.5" />
                添加授权手机号
              </button>
            </form>

            {backendPhoneNotice && (
              <div
                className={`p-3 rounded-xl border text-xs ${
                  backendPhoneNotice.ok
                    ? 'bg-teal-50 border-teal-200 text-teal-800'
                    : 'bg-red-50 border-red-200 text-red-700'
                }`}
              >
                {backendPhoneNotice.text}
              </div>
            )}

            {(server.authorizedPhones ?? []).length > 0 && (
              <div className="grid grid-cols-1 md:grid-cols-2 gap-2.5">
                {(server.authorizedPhones ?? []).map((entry) => {
                  const isAdminPhone =
                    Boolean(server.authorizedAdminAccount) &&
                    normalizePhone(entry.phone).toLowerCase() ===
                      normalizePhone(server.authorizedAdminAccount).toLowerCase();
                  return (
                    <div
                      key={entry.phone}
                      className="px-3.5 py-2.5 rounded-xl border border-slate-200 bg-slate-50/70 flex items-center justify-between gap-2"
                    >
                      <div className="min-w-0">
                        <div className="text-xs font-mono font-semibold text-slate-900 truncate">
                          {entry.phone}
                          {entry.note ? ` · ${entry.note}` : ''}
                        </div>
                        <div className="text-[11px] text-slate-500">
                          {entry.usedByDisplayName
                            ? `已注册绑定昵称：${entry.usedByDisplayName}`
                            : '待家人扫码输入手机号加入'}
                        </div>
                      </div>
                      {!isAdminPhone && (
                        <button
                          type="button"
                          onClick={() => onRevokeAuthorizedPhone(entry.phone)}
                          className="p-1.5 rounded-lg text-slate-400 hover:text-red-600 hover:bg-red-50 transition-colors shrink-0"
                          title="撤销授权"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      )}
                    </div>
                  );
                })}
              </div>
            )}
          </div>

          {/* Bottom Half: Family Members & Encrypted Room Storage */}
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-stretch">
            <div className="lg:col-span-5 bg-white border border-slate-200 rounded-2xl p-5 flex flex-col space-y-4">
              <div className="flex items-center justify-between border-b border-slate-100 pb-3">
                <div className="flex items-center gap-2 font-bold text-sm text-slate-900">
                  <Users className="w-4 h-4 text-teal-700" />
                  <span>已注册家庭成员 ({members.length})</span>
                </div>
                <span className="text-xs text-slate-500">PBKDF2 PIN 鉴权</span>
              </div>

              <div className="space-y-2.5 flex-1">
                {members.map((member) => {
                  const isAdminMember = Boolean(
                    member.isAdmin || isMemberMatchingAdmin(member, server.authorizedAdminAccount)
                  );
                  return (
                    <div
                      key={member.id}
                      className="p-3 rounded-xl border border-slate-200 flex items-center justify-between gap-3"
                    >
                      <div className="flex items-center gap-3 min-w-0">
                        <div className="w-9 h-9 rounded-full bg-teal-50 text-teal-800 flex items-center justify-center text-sm font-bold shrink-0">
                          {member.displayName.slice(0, 1)}
                        </div>
                        <div className="min-w-0">
                          <div className="text-sm font-semibold text-slate-900 truncate">
                            {member.displayName}
                          </div>
                          <div className="text-xs text-slate-500 truncate">
                            {member.phone ? `${member.phone} · ` : ''}
                            {member.roleLabel}
                            {isAdminMember ? ' · AI 管理员' : ''}
                            {' · '}
                            {server.running && member.online ? '在线' : '离线'}
                          </div>
                        </div>
                      </div>
                      <div className="flex items-center gap-1 shrink-0">
                        <button
                          type="button"
                          onClick={() => onToggleMemberOnline(member.id)}
                          className="px-2.5 py-1.5 text-xs font-medium rounded-lg border border-slate-200 hover:bg-slate-50 text-slate-700"
                        >
                          {member.online ? '设为离线' : '设为在线'}
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            setResettingMember(member);
                            setResetPinInput('');
                          }}
                          className="min-h-[34px] min-w-[34px] flex items-center justify-center rounded-lg hover:bg-teal-50 text-slate-400 hover:text-teal-700 transition-colors"
                          title="重置家人 PIN 码"
                        >
                          <KeyRound className="w-4 h-4" />
                        </button>
                        {!isAdminMember && (
                          <button
                            type="button"
                            onClick={() => setDeletingMember(member)}
                            className="min-h-[34px] min-w-[34px] flex items-center justify-center rounded-lg hover:bg-red-50 text-slate-400 hover:text-red-600 transition-colors"
                            title="移除成员"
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

            <div className="lg:col-span-7 bg-white border border-slate-200 rounded-2xl p-5 flex flex-col space-y-4">
              <div className="flex items-center justify-between border-b border-slate-100 pb-3">
                <div className="flex items-center gap-2 font-bold text-sm text-slate-900">
                  <Database className="w-4 h-4 text-teal-700" />
                  <span>Room SQLite 密文落库记录</span>
                </div>
                <span className="text-xs text-slate-500">服务端仅存储 AES-GCM 密文与 IV</span>
              </div>

              <div className="overflow-x-auto flex-1">
                <table className="w-full text-left border-collapse">
                  <thead>
                    <tr className="border-b border-slate-200 text-xs text-slate-500">
                      <th className="py-2 pr-3 font-medium">发送人</th>
                      <th className="py-2 pr-3 font-medium">频道</th>
                      <th className="py-2 pr-3 font-medium">存储密文 (ciphertext)</th>
                      <th className="py-2 font-medium text-right">随机 IV</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 text-xs">
                    {messages.slice(-6).reverse().map((msg) => {
                      const roomName = rooms.find((r) => r.id === msg.roomId)?.name ?? msg.roomId;
                      return (
                        <tr key={msg.id} className="hover:bg-slate-50">
                          <td className="py-2.5 pr-3 font-medium text-slate-800 whitespace-nowrap">
                            {msg.senderName}
                          </td>
                          <td className="py-2.5 pr-3 text-slate-600 whitespace-nowrap">
                            {roomName}
                          </td>
                          <td className="py-2.5 pr-3 font-mono text-slate-500 max-w-[220px] truncate">
                            {msg.ciphertextPreview}
                          </td>
                          <td className="py-2.5 font-mono text-slate-500 text-right whitespace-nowrap tabular-nums">
                            {msg.ivPreview}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        </div>
      )}

      {activeTab === 'tunnel' && (
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-stretch">
          <div
            className={`lg:col-span-6 rounded-2xl p-6 flex flex-col justify-between space-y-6 border ${
              server.tunnelRunning
                ? 'bg-slate-900 text-white border-slate-800'
                : 'bg-white text-slate-900 border-slate-200'
            }`}
          >
            <div className="space-y-4">
              <div className="flex items-center justify-between gap-4">
                <div>
                  <div className="text-lg font-bold">
                    {server.tunnelRunning
                      ? '家庭专属 Cloudflare 隧道（HTTP/2 已就绪）'
                      : 'Cloudflare Tunnel (HTTP/2) 内网穿透'}
                  </div>
                  <div
                    className={`text-xs mt-0.5 ${
                      server.tunnelRunning ? 'text-teal-300' : 'text-slate-500'
                    }`}
                  >
                    {server.tunnelRunning
                      ? '完全家庭自治运行 · 默认 HTTP/2 协议直连 Cloudflare Edge'
                      : '未配置隧道 Token · 仅监听 127.0.0.1 回环地址，待扫前端二维码激活'}
                  </div>
                </div>
                <span
                  className={`text-xs font-mono px-2.5 py-1 rounded-md shrink-0 ${
                    server.tunnelRunning
                      ? 'bg-teal-950 text-teal-300 border border-teal-800'
                      : 'bg-slate-100 text-slate-600 border border-slate-200'
                  }`}
                >
                  {server.tunnelRunning ? 'HTTP2 ACTIVE' : 'STANDBY'}
                </span>
              </div>

              {server.paired && (
                <div className="p-3.5 rounded-xl bg-teal-950/60 border border-teal-800 text-xs text-teal-200 space-y-1">
                  <div>绑定家庭编号：{server.boundFamilyId || '默认家庭'}（已隔离其他家庭请求）</div>
                  <div>唯一离线 AI 管理员：{server.authorizedAdminAccount || '待指定'}</div>
                </div>
              )}

              {server.tunnelRunning && server.tunnelPublicUrl ? (
                <div className="p-4 rounded-xl bg-slate-950/70 border border-slate-800 flex items-center justify-between gap-3">
                  <div className="min-w-0">
                    <div className="text-[11px] text-slate-400">
                      家庭专属 HTTPS/WSS 隧道域名
                    </div>
                    <div className="text-sm font-mono text-teal-300 truncate mt-1">
                      {server.tunnelPublicUrl}
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => void handleCopy('tunnel-url', server.tunnelPublicUrl ?? '')}
                    className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-lg hover:bg-slate-800 text-slate-300 transition-colors shrink-0"
                  >
                    {copiedKey === 'tunnel-url' ? (
                      <Check className="w-4 h-4 text-teal-400" />
                    ) : (
                      <Copy className="w-4 h-4" />
                    )}
                  </button>
                </div>
              ) : (
                <div className="p-4 rounded-xl bg-slate-50 border border-slate-200 text-xs text-slate-600 leading-relaxed">
                  开启后将本地 <span className="font-mono">127.0.0.1:{server.port}</span> 通过内置{' '}
                  <span className="font-mono">libcloudflared.so</span>（<span className="font-mono">--protocol http2</span>）映射出去。
                </div>
              )}

              <div className="p-3.5 rounded-xl border border-slate-800/40 bg-slate-950 text-slate-300 font-mono text-xs space-y-1">
                <div className="text-slate-500">cloudflared 运行状态</div>
                {server.tunnelRunning ? (
                  <>
                    <div>
                      INF Tunnel protocol=http2 mode=DEDICATED origin=http://127.0.0.1:{server.port}
                    </div>
                    <div>
                      INF FamilyId={server.boundFamilyId || 'LOCAL'} Admin={server.authorizedAdminAccount || 'UNSET'}
                    </div>
                  </>
                ) : (
                  <div className="text-slate-500">等待扫描或粘贴前端 HEARTH1 配对包...</div>
                )}
              </div>
            </div>

            <div className="text-xs text-slate-400 pt-3 border-t border-slate-800/30">
              架构说明：仓库无隧道 Token 变量，后端仅绑定 127.0.0.1 且不连管理端；请确保闲置手机未开启系统代理/VPN。
            </div>
          </div>

          <div className="lg:col-span-6 bg-white border border-slate-200 rounded-2xl p-6 flex flex-col justify-between space-y-5">
            <div className="space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h2 className="text-base font-bold text-slate-900">扫码或粘贴前端隧道 Token</h2>
                <div className="flex items-center gap-2 shrink-0">
                  <button
                    type="button"
                    onClick={() => {
                      setQrScanError(null);
                      setShowQrScannerModal(true);
                    }}
                    className="px-3 py-1.5 text-xs font-medium rounded-lg bg-teal-700 text-white hover:bg-teal-800 inline-flex items-center gap-1.5 whitespace-nowrap shrink-0"
                  >
                    <QrCode className="w-3.5 h-3.5" />
                    扫前端二维码
                  </button>
                  <button
                    type="button"
                    onClick={() => void handlePasteFromClipboard()}
                    className="px-3 py-1.5 text-xs font-medium rounded-lg bg-teal-50 text-teal-800 border border-teal-200 hover:bg-teal-100 inline-flex items-center gap-1.5 whitespace-nowrap shrink-0"
                  >
                    <ClipboardPaste className="w-3.5 h-3.5" />
                    粘贴凭证
                  </button>
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">
                  快速导入（粘贴 HEARTH1:... 配对包或纯隧道 Token）
                </label>
                <textarea
                  rows={2}
                  value={pasteInput}
                  onChange={(e) => applyPastedValue(e.target.value)}
                  placeholder="在此粘贴从前端复制的 HEARTH1:... 或纯 eyJ... Tunnel Token"
                  className="w-full px-3.5 py-2 text-xs bg-slate-50 border border-slate-200 rounded-xl font-mono focus:outline-none focus:ring-2 focus:ring-teal-600"
                />
                {pasteNotice && (
                  <div className="text-xs text-teal-700 mt-1">{pasteNotice}</div>
                )}
              </div>

              <div className="space-y-3">
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">
                    专属公网域名（端口 {server.port} 映射）
                  </label>
                  <input
                    type="text"
                    value={customDomain}
                    onChange={(e) => setCustomDomain(e.target.value)}
                    placeholder="例如：https://zhang-home.example.com"
                    className="w-full px-3.5 py-2 text-sm bg-white border border-slate-200 rounded-xl font-mono focus:outline-none focus:ring-2 focus:ring-teal-600"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">
                    Cloudflare Zero Trust Tunnel Token
                  </label>
                  <input
                    type="password"
                    value={tunnelToken}
                    onChange={(e) => setTunnelToken(e.target.value)}
                    placeholder="粘贴隧道 Token"
                    className="w-full px-3.5 py-2 text-sm bg-white border border-slate-200 rounded-xl font-mono focus:outline-none focus:ring-2 focus:ring-teal-600"
                  />
                </div>
                <div className="grid grid-cols-2 gap-3">
                  <div>
                    <label className="block text-xs font-medium text-slate-700 mb-1">
                      家庭编号 (防串连)
                    </label>
                    <input
                      type="text"
                      value={familyIdInput}
                      onChange={(e) => setFamilyIdInput(e.target.value)}
                      placeholder="例如：FAM-HOME-01"
                      className="w-full px-3 py-2 text-xs bg-white border border-slate-200 rounded-xl font-mono focus:outline-none focus:ring-2 focus:ring-teal-600"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-medium text-slate-700 mb-1">
                      AI 管理员账号
                    </label>
                    <input
                      type="text"
                      value={adminAccountInput}
                      onChange={(e) => setAdminAccountInput(e.target.value)}
                      placeholder="例如：爸爸"
                      className="w-full px-3 py-2 text-xs bg-white border border-slate-200 rounded-xl focus:outline-none focus:ring-2 focus:ring-teal-600"
                    />
                  </div>
                </div>
              </div>

              {!server.running && (
                <div className="p-3 rounded-xl bg-amber-50 border border-amber-200 text-xs text-amber-800">
                  本地服务当前待机：点击下方按钮将自动拉起 Ktor 本地服务（端口 {server.port}）并开启专属隧道。
                </div>
              )}
            </div>

            <div className="space-y-2.5">
              <button
                type="button"
                disabled={!tunnelToken.trim()}
                onClick={() => {
                  const trimmedAdmin = adminAccountInput.trim();
                  if (trimmedAdmin) setAdminVerifyInput(trimmedAdmin);
                  onApplyTokenConfig(tunnelToken, customDomain, familyIdInput, adminAccountInput);
                }}
                className="w-full h-11 rounded-xl bg-teal-700 hover:bg-teal-800 disabled:bg-slate-200 disabled:text-slate-400 text-white text-sm font-medium flex items-center justify-center gap-2 transition-colors"
              >
                <Play className="w-4 h-4" />
                {server.running ? '保存配置并立即开启专属隧道' : '一键启动本地服务并开启专属隧道'}
              </button>
              <div className="grid grid-cols-2 gap-3">
                <button
                  type="button"
                  disabled={!server.running || server.tunnelRunning || !tunnelToken.trim()}
                  onClick={() => onStartTunnel(customDomain, tunnelToken)}
                  className="h-10 rounded-xl border border-slate-300 text-slate-700 hover:bg-slate-50 disabled:opacity-40 text-xs font-medium"
                >
                  仅启动隧道
                </button>
                <button
                  type="button"
                  disabled={!server.tunnelRunning}
                  onClick={onStopTunnel}
                  className="h-10 rounded-xl border border-red-200 text-red-700 hover:bg-red-50 disabled:border-slate-200 disabled:text-slate-400 text-xs font-medium flex items-center justify-center gap-1.5"
                >
                  <Square className="w-3.5 h-3.5" />
                  关闭隧道
                </button>
              </div>
              {server.paired && (
                <button
                  type="button"
                  onClick={() => setShowResetPairingConfirm(true)}
                  className="w-full py-2 rounded-xl border border-amber-300 bg-amber-50 text-amber-800 hover:bg-amber-100 text-xs font-medium"
                >
                  解绑当前家庭并清空隧道 Token
                </button>
              )}
            </div>
          </div>
        </div>
      )}

      {activeTab === 'ai' && !isAiAuthorized && (
        <div className="max-w-xl mx-auto bg-white border border-slate-200 rounded-2xl p-6 space-y-4">
          <div>
            <h2 className="text-base font-bold text-slate-900">
              离线 AI 权限锁（仅绑定授权管理员可用）
            </h2>
            <p className="text-xs text-slate-500 mt-1 leading-relaxed">
              {server.authorizedAdminAccount
                ? `已将「${server.authorizedAdminAccount}」授权为本家庭唯一离线 AI 管理员，验证身份后即可下载模型并整理账单与聊天表单。`
                : '当前尚未绑定授权管理员账号，请先在「前端界面」登录管理端复制凭证，然后粘贴到「隧道与配对」开启隧道。'}
            </p>
          </div>
          <form onSubmit={handleUnlockAi} className="space-y-3">
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                授权管理员手机号 / 账号
              </label>
              <input
                type="text"
                value={adminVerifyInput}
                onChange={(e) => setAdminVerifyInput(e.target.value)}
                placeholder="输入授权手机号（如：13800138000）"
                className="w-full px-3.5 py-2.5 text-sm border border-slate-200 rounded-xl font-mono focus:outline-none focus:ring-2 focus:ring-teal-600"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                管理员个人 PIN 码（需先在前端首次激活设定）
              </label>
              <input
                type="password"
                value={adminPinVerifyInput}
                onChange={(e) => setAdminPinVerifyInput(e.target.value)}
                placeholder="输入管理员个人 PIN 码"
                className="w-full px-3.5 py-2.5 text-sm border border-slate-200 rounded-xl font-mono focus:outline-none focus:ring-2 focus:ring-teal-600"
              />
            </div>
            {adminVerifyError && (
              <div className="p-3 rounded-xl bg-red-50 border border-red-200 text-xs text-red-700">
                {adminVerifyError}
              </div>
            )}
            <button
              type="submit"
              disabled={!server.authorizedAdminAccount}
              className="px-4 py-2.5 rounded-xl bg-teal-700 hover:bg-teal-800 disabled:bg-slate-200 disabled:text-slate-400 text-white text-sm font-medium"
            >
              验证账号与 PIN 并解锁离线 AI
            </button>
          </form>
        </div>
      )}

      {activeTab === 'ai' && isAiAuthorized && (
        <div className="space-y-6">
          {/* Top: Host RAM Detection + Selectable Model Downloader */}
          <div className="bg-white border border-slate-200 rounded-2xl p-6 space-y-5">
            <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-4 border-b border-slate-100 pb-4">
              <div>
                <h2 className="text-base font-bold text-slate-900">
                  管理员专属离线 AI 模型中心（已授权：{server.authorizedAdminAccount}）
                </h2>
                <p className="text-xs text-slate-500 mt-1">
                  当前推理引擎：{activeModelName} ·{' '}
                  <button
                    type="button"
                    onClick={() => setAiUnlockedAccount('')}
                    className="text-teal-700 hover:underline font-medium"
                  >
                    锁定 AI 控制台
                  </button>
                </p>
              </div>
              <div className="flex items-center gap-1 p-1 bg-slate-100 rounded-xl self-start">
                {([4, 8, 12] as RamProfile[]).map((gb) => (
                  <button
                    key={gb}
                    type="button"
                    onClick={() => setRamProfile(gb)}
                    className={`px-3 py-1.5 text-xs font-medium rounded-lg transition-colors whitespace-nowrap ${
                      ramProfile === gb
                        ? 'bg-slate-900 text-white'
                        : 'text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    模拟 {gb}GB 内存手机
                  </button>
                ))}
              </div>
            </div>

            <label className="flex items-center justify-between p-3 rounded-xl bg-slate-50 border border-slate-200 cursor-pointer">
              <div>
                <div className="text-xs font-semibold text-slate-800">
                  国内镜像加速 (hf-mirror.com)
                </div>
                <div className="text-[11px] text-slate-500">
                  开启后下载端侧模型自动切换国内镜像线路（当前：{useCnMirror ? 'hf-mirror.com' : 'huggingface.co'}）
                </div>
              </div>
              <input
                type="checkbox"
                checked={useCnMirror}
                onChange={(e) => setUseCnMirror(e.target.checked)}
                className="w-4 h-4 accent-teal-700"
              />
            </label>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              {OFFLINE_MODELS.map((spec) => {
                const isRecommended = spec.tier === recommendedTier;
                const isDownloaded = downloadedModelIds.includes(spec.id);
                const isLoaded = loadedModelId === spec.id;
                const isDownloading = downloadingId === spec.id;
                const overRam = spec.minRamGb > ramProfile;

                return (
                  <div
                    key={spec.id}
                    className={`p-4 rounded-xl border flex flex-col justify-between space-y-3 ${
                      isRecommended
                        ? 'bg-teal-50/50 border-teal-300'
                        : 'bg-slate-50/60 border-slate-200'
                    }`}
                  >
                    <div className="space-y-1.5">
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-sm font-semibold text-slate-900">{spec.name}</span>
                        <span className="text-xs font-mono tabular-nums text-slate-500 shrink-0">
                          {spec.sizeMb}MB · ≥{spec.minRamGb}GB RAM
                        </span>
                      </div>
                      <p className="text-xs text-slate-600 leading-relaxed">{spec.summary}</p>
                      {isRecommended && (
                        <div className="text-[11px] font-medium text-teal-800">
                          适配当前 {ramProfile}GB 内存档位（推荐）
                        </div>
                      )}
                      {overRam && (
                        <div className="text-[11px] font-medium text-amber-700">
                          当前设备 {ramProfile}GB 内存偏紧，建议选用更轻量模型
                        </div>
                      )}
                    </div>

                    {isDownloading ? (
                      <div className="space-y-2">
                        <div className="w-full h-2 bg-slate-200 rounded-full overflow-hidden">
                          <div
                            className="h-full bg-teal-700 transition-all"
                            style={{ width: `${downloadPct}%` }}
                          />
                        </div>
                        <div className="flex items-center justify-between text-xs text-slate-600">
                          <span className="font-mono tabular-nums">下载中 {downloadPct}%</span>
                          <button
                            type="button"
                            onClick={handleCancelDownload}
                            className="text-red-600 hover:underline font-medium"
                          >
                            取消下载
                          </button>
                        </div>
                      </div>
                    ) : (
                      <div className="flex items-center gap-2">
                        {!isDownloaded ? (
                          <button
                            type="button"
                            disabled={Boolean(downloadingId)}
                            onClick={() => handleStartDownload(spec.id)}
                            className="px-3.5 py-2 rounded-lg bg-teal-700 hover:bg-teal-800 disabled:bg-slate-200 disabled:text-slate-400 text-white text-xs font-medium inline-flex items-center gap-1.5 transition-colors"
                          >
                            <Download className="w-3.5 h-3.5" />
                            下载模型
                          </button>
                        ) : (
                          <>
                            <button
                              type="button"
                              onClick={() =>
                                setLoadedModelId(isLoaded ? null : spec.id)
                              }
                              className={`px-3.5 py-2 rounded-lg text-xs font-medium transition-colors ${
                                isLoaded
                                  ? 'bg-slate-900 text-white hover:bg-slate-800'
                                  : 'bg-white border border-slate-300 text-slate-800 hover:bg-slate-100'
                              }`}
                            >
                              {isLoaded ? '已加载 · 点击卸载' : '加载到内存'}
                            </button>
                            <button
                              type="button"
                              onClick={() => {
                                if (isLoaded) setLoadedModelId(null);
                                setDownloadedModelIds((ids) => ids.filter((id) => id !== spec.id));
                              }}
                              className="p-2 rounded-lg text-slate-400 hover:text-red-600 hover:bg-red-50 transition-colors"
                              title="删除本地模型"
                            >
                              <Trash2 className="w-4 h-4" />
                            </button>
                          </>
                        )}
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          </div>

          {/* Bottom: Input (Chat Text / Bill Image OCR) + Structured Form Output */}
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-stretch">
            <div className="lg:col-span-5 bg-white border border-slate-200 rounded-2xl p-5 flex flex-col justify-between space-y-4">
              <div className="space-y-4">
                <h3 className="text-sm font-bold text-slate-900">
                  识别聊天文本 / 图片 / 账单
                </h3>

                <div className="grid grid-cols-3 gap-1 p-1 bg-slate-100 rounded-xl">
                  {(
                    [
                      { key: 'BILL', label: '账单明细' },
                      { key: 'TODO', label: '采购待办' },
                      { key: 'CHAT_SUMMARY', label: '聊天纪要' },
                    ] as const
                  ).map((tab) => (
                    <button
                      key={tab.key}
                      type="button"
                      onClick={() => setFormType(tab.key)}
                      className={`py-1.5 text-xs font-medium rounded-lg transition-colors ${
                        formType === tab.key
                          ? 'bg-white text-slate-900 shadow-xs'
                          : 'text-slate-600'
                      }`}
                    >
                      {tab.label}
                    </button>
                  ))}
                </div>

                <div className="grid grid-cols-2 gap-2">
                  <input
                    ref={fileInputRef}
                    type="file"
                    accept="image/*"
                    onChange={handleImageUpload}
                    className="hidden"
                  />
                  <button
                    type="button"
                    onClick={() => fileInputRef.current?.click()}
                    className="px-3 py-2 rounded-xl border border-slate-200 hover:bg-slate-50 text-xs font-medium text-slate-700 flex items-center justify-center gap-1.5"
                  >
                    <ImageIcon className="w-4 h-4 text-teal-700" />
                    上传账单/图片
                  </button>
                  <button
                    type="button"
                    onClick={() => setShowRoomImportModal(true)}
                    className="px-3 py-2 rounded-xl border border-slate-200 hover:bg-slate-50 text-xs font-medium text-slate-700 flex items-center justify-center gap-1.5"
                  >
                    <MessageSquareText className="w-4 h-4 text-teal-700" />
                    导入房间聊天
                  </button>
                </div>

                {uploadedImageName && (
                  <div className="text-xs text-teal-700 bg-teal-50 border border-teal-200 rounded-lg px-3 py-2">
                    已完成离线 ML Kit OCR 提取：{uploadedImageName}
                  </div>
                )}

                {importStatusNote && (
                  <div className="text-xs text-teal-700 bg-teal-50 border border-teal-200 rounded-lg px-3 py-2">
                    {importStatusNote}
                  </div>
                )}

                <textarea
                  rows={7}
                  value={aiInputText}
                  onChange={(e) => setAiInputText(e.target.value)}
                  placeholder="粘贴聊天文本、小票文字或上传图片..."
                  className="w-full p-3 text-xs font-mono bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:ring-2 focus:ring-teal-600 leading-relaxed"
                />
              </div>

              <button
                type="button"
                disabled={!aiInputText.trim()}
                onClick={handleRunExtraction}
                className="w-full h-11 rounded-xl bg-teal-700 hover:bg-teal-800 disabled:bg-slate-200 text-white text-sm font-medium flex items-center justify-center gap-2 transition-colors"
              >
                <Sparkles className="w-4 h-4" />
                整理成结构化表单
              </button>
            </div>

            <div className="lg:col-span-7 bg-white border border-slate-200 rounded-2xl p-5 flex flex-col space-y-4">
              <div className="flex items-center justify-between border-b border-slate-100 pb-3">
                <div className="flex items-center gap-2 text-sm font-bold text-slate-900">
                  <FileSpreadsheet className="w-4 h-4 text-teal-700" />
                  <span>结构化表单结果 ({forms.length})</span>
                </div>
                <span className="text-xs text-slate-500">支持导出 CSV 表格</span>
              </div>

              <div className="space-y-4 overflow-y-auto max-h-[460px]">
                {forms.map((form) => (
                  <div key={form.id} className="border border-slate-200 rounded-xl overflow-hidden">
                    <div className="px-4 py-2.5 bg-slate-50 border-b border-slate-200 flex items-center justify-between gap-2">
                      <div>
                        <div className="text-sm font-semibold text-slate-900">{form.title}</div>
                        <div className="text-[11px] text-slate-500">引擎：{form.modelUsed}</div>
                      </div>
                      <div className="flex items-center gap-1.5 shrink-0">
                        <button
                          type="button"
                          onClick={() => handleDownloadCsv(form)}
                          className="px-2.5 py-1.5 text-xs font-medium bg-white border border-slate-200 hover:bg-slate-100 rounded-lg inline-flex items-center gap-1.5"
                        >
                          <Download className="w-3.5 h-3.5" />
                          导出 CSV
                        </button>
                        <button
                          type="button"
                          onClick={() => void handleCopy(form.id, form.csvContent)}
                          className="px-2.5 py-1.5 text-xs font-medium bg-white border border-slate-200 hover:bg-slate-100 rounded-lg inline-flex items-center gap-1.5"
                        >
                          {copiedKey === form.id ? (
                            <>
                              <Check className="w-3.5 h-3.5 text-teal-600" />
                              已复制
                            </>
                          ) : (
                            <>
                              <Copy className="w-3.5 h-3.5" />
                              复制
                            </>
                          )}
                        </button>
                      </div>
                    </div>
                    <div className="overflow-x-auto">
                      <table className="w-full text-left border-collapse text-xs">
                        <thead>
                          <tr className="border-b border-slate-200 text-slate-500 bg-white">
                            <th className="py-2 px-3 font-medium">项目/商户</th>
                            <th className="py-2 px-3 font-medium">分类</th>
                            <th className="py-2 px-3 font-medium">金额/数值</th>
                            <th className="py-2 px-3 font-medium">日期/负责人</th>
                            <th className="py-2 px-3 font-medium">备注</th>
                          </tr>
                        </thead>
                        <tbody className="divide-y divide-slate-100">
                          {form.rows.map((row, idx) => (
                            <tr key={`${form.id}-${idx}`} className="hover:bg-slate-50">
                              <td className="py-2 px-3 font-medium text-slate-900">{row.item}</td>
                              <td className="py-2 px-3 text-slate-600">{row.category}</td>
                              <td className="py-2 px-3 font-mono tabular-nums text-slate-900">
                                {row.amountOrValue}
                              </td>
                              <td className="py-2 px-3 text-slate-600">{row.dateOrOwner}</td>
                              <td className="py-2 px-3 text-slate-500">{row.notes}</td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          </div>
        </div>
      )}

      {showRoomImportModal && (
        <div className="fixed inset-0 z-50 bg-slate-900/40 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white border border-slate-200 rounded-2xl w-full max-w-md p-5 space-y-4">
            <div>
              <h3 className="text-base font-bold text-slate-900">从加密房间导入消息</h3>
              <p className="text-xs text-slate-500 mt-1">
                管理员输入家庭共享口令后，仅在本机内存中临时解密供离线 AI 整理，不会把明文写回服务端数据库。
              </p>
            </div>
            <div className="space-y-3">
              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">选择家庭频道</label>
                <select
                  value={selectedImportRoomId}
                  onChange={(e) => setSelectedImportRoomId(e.target.value)}
                  className="w-full px-3 py-2 text-sm bg-white border border-slate-200 rounded-xl focus:outline-none focus:ring-2 focus:ring-teal-600"
                >
                  {rooms.map((r) => (
                    <option key={r.id} value={r.id}>
                      {r.name}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">家庭共享加密口令</label>
                <input
                  type="password"
                  value={importPassphrase}
                  onChange={(e) => setImportPassphrase(e.target.value)}
                  className="w-full px-3 py-2 text-sm bg-white border border-slate-200 rounded-xl font-mono focus:outline-none focus:ring-2 focus:ring-teal-600"
                />
              </div>
            </div>
            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setShowRoomImportModal(false)}
                className="px-4 py-2 text-sm font-medium text-slate-600 hover:bg-slate-100 rounded-xl"
              >
                取消
              </button>
              <button
                type="button"
                disabled={importPassphrase.trim().length < 4}
                onClick={handleImportRoomMessages}
                className="px-4 py-2 text-sm font-medium text-white bg-teal-700 hover:bg-teal-800 disabled:bg-slate-200 rounded-xl"
              >
                解密并导入
              </button>
            </div>
          </div>
        </div>
      )}
      {resettingMember && (
        <div className="fixed inset-0 z-50 bg-slate-900/40 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white border border-slate-200 rounded-2xl w-full max-w-sm p-5 space-y-4">
            <div>
              <h3 className="text-base font-bold text-slate-900">
                重置「{resettingMember.displayName}」的登录 PIN 码
              </h3>
              <p className="text-xs text-slate-500 mt-1">
                设置新 PIN 码后，该家人之前设备上的旧登录凭证会立即失效。
              </p>
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                新 PIN 码（至少 4 位）
              </label>
              <input
                type="password"
                value={resetPinInput}
                onChange={(e) => setResetPinInput(e.target.value)}
                placeholder="输入新数字 PIN 码"
                className="w-full px-3.5 py-2 text-sm bg-white border border-slate-200 rounded-xl font-mono focus:outline-none focus:ring-2 focus:ring-teal-600"
              />
            </div>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setResettingMember(null)}
                className="px-4 py-2 text-sm font-medium text-slate-600 hover:bg-slate-100 rounded-xl"
              >
                取消
              </button>
              <button
                type="button"
                disabled={resetPinInput.trim().length < 4}
                onClick={() => {
                  onResetMemberPin(resettingMember.id, resetPinInput.trim());
                  setResettingMember(null);
                  setResetPinInput('');
                }}
                className="px-4 py-2 text-sm font-medium text-white bg-teal-700 hover:bg-teal-800 disabled:bg-slate-200 rounded-xl"
              >
                确认重置
              </button>
            </div>
          </div>
        </div>
      )}
      {deletingMember && (
        <div className="fixed inset-0 z-50 bg-slate-900/40 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white border border-slate-200 rounded-2xl w-full max-w-sm p-5 space-y-4">
            <div>
              <h3 className="text-base font-bold text-slate-900">
                确认移除「{deletingMember.displayName}」？
              </h3>
              <p className="text-xs text-slate-500 mt-1">
                移除后该成员会话立即失效且其授权手机号将被撤销，需重新加入白名单后才能再度注册。
              </p>
            </div>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setDeletingMember(null)}
                className="px-4 py-2 text-sm font-medium text-slate-600 hover:bg-slate-100 rounded-xl"
              >
                取消
              </button>
              <button
                type="button"
                onClick={() => {
                  onRemoveMember(deletingMember.id);
                  setDeletingMember(null);
                }}
                className="px-4 py-2 text-sm font-medium text-white bg-red-600 hover:bg-red-700 rounded-xl"
              >
                确认移除
              </button>
            </div>
          </div>
        </div>
      )}

      {showResetPairingConfirm && (
        <div className="fixed inset-0 z-50 bg-slate-900/45 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white border border-slate-200 rounded-2xl w-full max-w-sm p-5 space-y-4">
            <div>
              <h3 className="text-base font-bold text-slate-900">确认解绑当前家庭？</h3>
              <p className="text-xs text-slate-500 mt-1.5 leading-relaxed">
                解绑后将断开所有客户端会话、清空隧道 Token 与绑定域名，并重置成员列表、授权手机号白名单、家庭频道与加密消息库（防止新旧家庭数据混杂）。
              </p>
            </div>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setShowResetPairingConfirm(false)}
                className="px-4 py-2 text-sm font-medium text-slate-600 hover:bg-slate-100 rounded-xl"
              >
                取消
              </button>
              <button
                type="button"
                onClick={() => {
                  setAiUnlockedAccount('');
                  setAdminVerifyInput('');
                  setAdminPinVerifyInput('');
                  setCustomDomain('');
                  setTunnelToken('');
                  setFamilyIdInput('');
                  setAdminAccountInput('');
                  setPasteInput('');
                  setPasteNotice(null);
                  setShowResetPairingConfirm(false);
                  onResetPairing();
                }}
                className="px-4 py-2 text-sm font-medium text-white bg-amber-600 hover:bg-amber-700 rounded-xl"
              >
                确认解绑并清空
              </button>
            </div>
          </div>
        </div>
      )}

      {showQrScannerModal && (
        <div className="fixed inset-0 z-50 bg-slate-900/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white border border-slate-200 rounded-2xl w-full max-w-md p-5 space-y-4">
            <div className="flex items-start justify-between gap-3">
              <div>
                <h3 className="text-base font-bold text-slate-900">扫描前端配对二维码</h3>
                <p className="text-xs text-slate-500 mt-1">
                  识别后自动填入域名、隧道 Token 与家庭编号，并立即启动本地服务与 Cloudflare 隧道。
                </p>
              </div>
              <button
                type="button"
                onClick={() => setShowQrScannerModal(false)}
                className="p-1.5 rounded-lg text-slate-400 hover:text-slate-700 hover:bg-slate-100"
                aria-label="关闭扫码弹窗"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            {latestPairingPayload ? (
              <div className="p-3.5 rounded-xl bg-teal-50 border border-teal-200 space-y-2.5">
                <div className="text-xs font-semibold text-teal-900">
                  已检测到「前端界面」生成的实时配对二维码
                </div>
                <div className="text-[11px] font-mono text-teal-800 break-all line-clamp-2">
                  {latestPairingPayload}
                </div>
                <button
                  type="button"
                  onClick={() => applyQrPayloadAndStart(latestPairingPayload)}
                  className="w-full h-10 rounded-xl bg-teal-700 hover:bg-teal-800 text-white text-xs font-medium flex items-center justify-center gap-1.5 transition-colors"
                >
                  <QrCode className="w-4 h-4" />
                  扫码识别并立即启动隧道
                </button>
              </div>
            ) : (
              <div className="p-3.5 rounded-xl bg-slate-50 border border-slate-200 text-xs text-slate-600 leading-relaxed">
                尚未在「前端界面」生成配对二维码。请先在前端点击「建家管理员授权」生成 HEARTH1 二维码后再点此扫描，或在下方上传二维码截图 / 粘贴内容。
              </div>
            )}

            <div className="space-y-2">
              <input
                ref={qrImageInputRef}
                type="file"
                accept="image/*"
                onChange={(e) => void handleQrImageUpload(e)}
                className="hidden"
              />
              <button
                type="button"
                onClick={() => qrImageInputRef.current?.click()}
                className="w-full h-10 rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-700 text-xs font-medium flex items-center justify-center gap-1.5"
              >
                <Upload className="w-4 h-4" />
                上传二维码图片识别（支持 Chrome/Android BarcodeDetector）
              </button>
            </div>

            <div className="space-y-2 pt-1 border-t border-slate-100">
              <label className="block text-xs font-medium text-slate-700">
                或粘贴二维码解码文本（HEARTH1:... / JSON / 纯 Token）
              </label>
              <textarea
                rows={2}
                value={qrScanInput}
                onChange={(e) => setQrScanInput(e.target.value)}
                placeholder="粘贴 HEARTH1:... 内容"
                className="w-full px-3 py-2 text-xs bg-slate-50 border border-slate-200 rounded-xl font-mono focus:outline-none focus:ring-2 focus:ring-teal-600"
              />
              {qrScanError && (
                <div className="text-xs text-red-600">{qrScanError}</div>
              )}
              <button
                type="button"
                disabled={!qrScanInput.trim()}
                onClick={() => applyQrPayloadAndStart(qrScanInput)}
                className="w-full h-10 rounded-xl bg-slate-900 hover:bg-slate-800 disabled:bg-slate-200 disabled:text-slate-400 text-white text-xs font-medium"
              >
                识别文本并启动隧道
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
