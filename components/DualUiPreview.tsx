'use client';

import { useState } from 'react';
import { Smartphone, Server, Code2 } from 'lucide-react';
import FrontendChatView, {
  type AvailableFamilyInvite,
  type ChatMessage,
  type ChatRoom,
  type FamilyMember,
  type SavedFrontendAccount,
  type ServerState,
} from './FrontendChatView';
import BackendServerView, { type ConsoleAdminState } from './BackendServerView';
import ProjectSourceExplorer from './ProjectSourceExplorer';

type ActiveInterface = 'frontend' | 'backend' | 'source';

const BOT_AUTHORIZED_ACCOUNTS = ['13800138000', '13900139000'];

interface FamilyBackendInstance {
  key: string;
  server: ServerState;
  members: FamilyMember[];
  rooms: ChatRoom[];
  messages: ChatMessage[];
}

const BASE_TIME = 1733853000000;

const INITIAL_FAMILIES: FamilyBackendInstance[] = [
  {
    key: 'fam-1',
    server: {
      running: true,
      familyName: '温暖一家',
      port: 3000,
      tunnelKind: 'dedicated',
      tunnelProtocol: 'http2',
      tunnelRunning: true,
      tunnelPublicUrl: 'https://1.v0v0.cc.cd',
      tunnelToken: 'eyJhIjoiOGY4ZDE2IiwicyI6ImhlYXJ0aC0zMDAwIiwidCI6IjRhOWYyYzEwLThlM2ItNGQ3YS05YjEyLTEwMDAwMDAwMDAwMSJ9.demoFamilyOneToken',
      managerUrl: 'https://v0v0.cc.cd',
      paired: true,
      boundFamilyId: '4a9f2c10-8e3b-4d7a-9b12-100000000001',
      authorizedAdminAccount: '13800138000',
      registrationLocked: false,
      authorizedPhones: [
        {
          phone: '13800138000',
          note: '管理员（爸爸）',
          usedByMemberId: 'u-dad',
          usedByDisplayName: '爸爸',
          createdAt: BASE_TIME - 30 * 60_000,
        },
        {
          phone: '13800138001',
          note: '妈妈',
          usedByMemberId: 'u-mom',
          usedByDisplayName: '妈妈',
          createdAt: BASE_TIME - 25 * 60_000,
        },
        {
          phone: '13800138002',
          note: '小明',
          usedByMemberId: 'u-kid',
          usedByDisplayName: '小明',
          createdAt: BASE_TIME - 20 * 60_000,
        },
        {
          phone: '13800138009',
          note: '姑姑（待扫码加入）',
          usedByMemberId: null,
          usedByDisplayName: null,
          createdAt: BASE_TIME - 5 * 60_000,
        },
      ],
    },
    members: [
      { id: 'u-dad', phone: '13800138000', displayName: '爸爸', roleLabel: '家长', online: true, pin: '1234', isAdmin: true },
      { id: 'u-mom', phone: '13800138001', displayName: '妈妈', roleLabel: '家长', online: true, pin: '1234', isAdmin: false },
      { id: 'u-kid', phone: '13800138002', displayName: '小明', roleLabel: '孩子', online: false, pin: '1234', isAdmin: false },
    ],
    rooms: [
      { id: 'living-room', name: '客厅大厅', description: '全家人日常聊天与报平安', createdAt: 1700000000000 },
      { id: 'dinner-menu', name: '今晚吃什么', description: '买菜清单与晚餐点菜', createdAt: 1700000001000 },
      { id: 'weekend-trip', name: '周末出游计划', description: '时间安排与携带物品', createdAt: 1700000002000 },
    ],
    messages: [
      {
        id: 'm-1',
        roomId: 'living-room',
        senderId: 'u-mom',
        senderName: '妈妈',
        senderRole: '家长',
        plaintext: '我下班路过菜市场买好菜了，大概六点半到家。',
        ciphertextPreview: 'k9xP2mQ8+vL4R9nT7wZ1aB6cD3eF5gH0==',
        ivPreview: '7fA29cB1e4D0',
        createdAt: BASE_TIME - 18 * 60_000,
      },
      {
        id: 'm-2',
        roomId: 'living-room',
        senderId: 'u-dad',
        senderName: '爸爸',
        senderRole: '家长',
        plaintext: '好的，我先把米饭焖上，顺便接小明放学回来。',
        ciphertextPreview: 'm3N8pQ1rS5tU9vW2xY4zA7bC0dE6fG8h==',
        ivPreview: '91cE04aF28b7',
        createdAt: BASE_TIME - 12 * 60_000,
      },
      {
        id: 'm-3',
        roomId: 'dinner-menu',
        senderId: 'u-mom',
        senderName: '妈妈',
        senderRole: '家长',
        plaintext: '今晚做糖醋排骨和清炒西兰花，还买了两盒草莓 45元。',
        ciphertextPreview: 'q7W2eR4tY6uI8oP0aS3dF5gH9jK1lZ2x==',
        ivPreview: '3eB810cD52a9',
        createdAt: BASE_TIME - 6 * 60_000,
      },
    ],
  },
  {
    key: 'fam-2',
    server: {
      running: true,
      familyName: '外婆小院',
      port: 3000,
      tunnelKind: 'dedicated',
      tunnelProtocol: 'http2',
      tunnelRunning: true,
      tunnelPublicUrl: 'https://2.v0v0.cc.cd',
      tunnelToken: 'eyJhIjoiOGY4ZDE2IiwicyI6ImhlYXJ0aC0zMDAwIiwidCI6IjRhOWYyYzEwLThlM2ItNGQ3YS05YjEyLTEwMDAwMDAwMDAwMiJ9.demoFamilyTwoToken',
      managerUrl: 'https://v0v0.cc.cd',
      paired: true,
      boundFamilyId: '4a9f2c10-8e3b-4d7a-9b12-100000000002',
      authorizedAdminAccount: '13900139000',
      registrationLocked: false,
      authorizedPhones: [
        {
          phone: '13900139000',
          note: '管理员（外婆）',
          usedByMemberId: 'u2-grandma',
          usedByDisplayName: '外婆',
          createdAt: BASE_TIME - 30 * 60_000,
        },
        {
          phone: '13900139001',
          note: '舅舅',
          usedByMemberId: 'u2-uncle',
          usedByDisplayName: '舅舅',
          createdAt: BASE_TIME - 20 * 60_000,
        },
        {
          phone: '13612345678',
          note: '外甥（待扫码加入）',
          usedByMemberId: null,
          usedByDisplayName: null,
          createdAt: BASE_TIME - 4 * 60_000,
        },
      ],
    },
    members: [
      { id: 'u2-grandma', phone: '13900139000', displayName: '外婆', roleLabel: '外婆', online: true, pin: '1234', isAdmin: true },
      { id: 'u2-uncle', phone: '13900139001', displayName: '舅舅', roleLabel: '舅舅', online: true, pin: '1234', isAdmin: false },
    ],
    rooms: [
      { id: 'grandma-yard', name: '外婆家客厅', description: '外公外婆与晚辈日常问候', createdAt: 1700000010000 },
      { id: 'weekend-visit', name: '周末回老家', description: '带什么特产与到达时间', createdAt: 1700000011000 },
    ],
    messages: [
      {
        id: 'm2-1',
        roomId: 'grandma-yard',
        senderId: 'u2-grandma',
        senderName: '外婆',
        senderRole: '外婆',
        plaintext: '这周末回来吃饭吗？我提前把腊肉和排骨炖上。',
        ciphertextPreview: 'r4K9tW2xY6uI8oP0aS3dF5gH9jK1lZ7p==',
        ivPreview: '4bD920eF61c3',
        createdAt: BASE_TIME - 24 * 60_000,
      },
      {
        id: 'm2-2',
        roomId: 'grandma-yard',
        senderId: 'u2-uncle',
        senderName: '舅舅',
        senderRole: '舅舅',
        plaintext: '周六上午十点我开车顺路带外甥一起过去，还带两箱牛奶。',
        ciphertextPreview: 't8M1pQ3rS5tU9vW2xY4zA7bC0dE6fJ4k==',
        ivPreview: '82aC15fB39d4',
        createdAt: BASE_TIME - 9 * 60_000,
      },
    ],
  },
];

const INITIAL_SAVED_ACCOUNTS: SavedFrontendAccount[] = [
  {
    accountKey: 'https://1.v0v0.cc.cd::u-dad',
    familyKey: 'fam-1',
    familyId: '4a9f2c10-8e3b-4d7a-9b12-100000000001',
    familyName: '温暖一家',
    serverUrl: 'https://1.v0v0.cc.cd',
    userId: 'u-dad',
    phone: '13800138000',
    displayName: '爸爸',
    roleLabel: '家长',
    isAdmin: true,
    passphrase: 'warm-home-2026',
  },
];

function normalizePhone(raw: string): string {
  return raw.trim().replace(/[\s-]+/g, '');
}

function isMemberMatchingAdmin(member: FamilyMember, authorizedAdminAccount: string): boolean {
  const adminAcc = authorizedAdminAccount.trim();
  if (!adminAcc) return false;
  const normAdmin = normalizePhone(adminAcc).toLowerCase();
  return Boolean(member.phone) && normalizePhone(member.phone ?? '').toLowerCase() === normAdmin;
}

function pseudoBase64(seedText: string, len: number): string {
  const alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';
  let result = '';
  let acc = 17;
  for (let i = 0; i < len; i += 1) {
    const ch = seedText.charCodeAt(i % seedText.length) || 42;
    acc = (acc * 31 + ch + i * 13) % 65535;
    result += alphabet[acc % alphabet.length];
  }
  return result;
}

function normalizeUrl(raw: string): string {
  return raw.trim().replace(/\/+$/, '').toLowerCase();
}

function encodePairingBundle(payload: {
  familyId: string;
  authorizedAccount: string;
  tunnelDomain: string;
  tunnelToken: string;
}): string {
  const jsonStr = JSON.stringify(payload);
  const bytes = new TextEncoder().encode(jsonStr);
  let binary = '';
  bytes.forEach((b) => {
    binary += String.fromCharCode(b);
  });
  const b64 = btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `HEARTH1:${b64}`;
}

function encodeFamilyInvitePayload(payload: {
  serverUrl: string;
  familyId: string;
  familyName: string;
}): string {
  const jsonStr = JSON.stringify(payload);
  const bytes = new TextEncoder().encode(jsonStr);
  let binary = '';
  bytes.forEach((b) => {
    binary += String.fromCharCode(b);
  });
  const b64 = btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `JOIN1:${b64}`;
}

function decodePairingBundle(raw: string): {
  familyId?: string;
  authorizedAccount?: string;
  tunnelDomain?: string;
  tunnelToken?: string;
} {
  const trimmed = raw.trim();
  const mapJson = (obj: Record<string, unknown>) => {
    const domainStr =
      (typeof obj.tunnelDomain === 'string' && obj.tunnelDomain) ||
      (typeof obj.url === 'string' && obj.url) ||
      (typeof obj.domain === 'string' && obj.domain ? `https://${obj.domain}` : '') ||
      undefined;
    return {
      familyId:
        (typeof obj.familyId === 'string' && obj.familyId) ||
        (typeof obj.tunnelId === 'string' && obj.tunnelId) ||
        undefined,
      authorizedAccount:
        (typeof obj.authorizedAccount === 'string' && obj.authorizedAccount) ||
        (typeof obj.phone === 'string' && obj.phone) ||
        undefined,
      tunnelDomain: domainStr,
      tunnelToken:
        (typeof obj.tunnelToken === 'string' && obj.tunnelToken) ||
        (typeof obj.token === 'string' && obj.token) ||
        undefined,
    };
  };

  if (trimmed.toUpperCase().startsWith('HEARTH1:')) {
    try {
      const b64 = trimmed.slice(8).trim().replace(/-/g, '+').replace(/_/g, '/');
      const pad = b64.length % 4 === 0 ? '' : '='.repeat(4 - (b64.length % 4));
      const binary = atob(b64 + pad);
      const bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0));
      return mapJson(JSON.parse(new TextDecoder().decode(bytes)) as Record<string, unknown>);
    } catch {
      return { tunnelToken: trimmed };
    }
  }
  if (trimmed.startsWith('{')) {
    try {
      return mapJson(JSON.parse(trimmed) as Record<string, unknown>);
    } catch {
      return { tunnelToken: trimmed };
    }
  }
  const cliMatch = trimmed.match(/--token\s+([^\s"']+)/);
  if (cliMatch) {
    return { tunnelToken: cliMatch[1].trim() };
  }
  return { tunnelToken: trimmed };
}

export default function DualUiPreview() {
  const [activeInterface, setActiveInterface] = useState<ActiveInterface>('frontend');
  const [families, setFamilies] = useState<FamilyBackendInstance[]>(INITIAL_FAMILIES);
  const [activeBackendKey, setActiveBackendKey] = useState<string>('fam-1');

  // Multi-account state for Frontend
  const [savedAccounts, setSavedAccounts] = useState<SavedFrontendAccount[]>(INITIAL_SAVED_ACCOUNTS);
  const [activeAccountKey, setActiveAccountKey] = useState<string>(INITIAL_SAVED_ACCOUNTS[0].accountKey);

  const [lastCopiedCredential, setLastCopiedCredential] = useState<string>('');
  const [latestPairingPayload, setLatestPairingPayload] = useState<string>('');
  const [consoleAdmin, setConsoleAdmin] = useState<ConsoleAdminState>({
    configured: false,
    unlocked: false,
    username: '',
    error: null,
  });
  const [consoleAdminSecret, setConsoleAdminSecret] = useState<string>('');

  const activeAccount =
    savedAccounts.find((a) => a.accountKey === activeAccountKey) ?? savedAccounts[0] ?? null;
  const activeFrontendFamily =
    families.find((f) => f.key === activeAccount?.familyKey) ?? families[0];
  const activeBackendFamily =
    families.find((f) => f.key === activeBackendKey) ?? families[0];

  const updateFamily = (
    familyKey: string,
    updater: (fam: FamilyBackendInstance) => FamilyBackendInstance
  ) => {
    setFamilies((prev) => prev.map((fam) => (fam.key === familyKey ? updater(fam) : fam)));
  };

  const upsertSavedAccount = (entry: SavedFrontendAccount) => {
    setSavedAccounts((prev) => [
      entry,
      ...prev.filter((a) => a.accountKey !== entry.accountKey),
    ]);
    setActiveAccountKey(entry.accountKey);
  };

  const availableFamilyInvites: AvailableFamilyInvite[] = families
    .filter((f) => f.server.running && f.server.paired && f.server.tunnelRunning && f.server.tunnelPublicUrl)
    .map((f) => ({
      familyKey: f.key,
      familyId: f.server.boundFamilyId,
      familyName: f.server.familyName,
      serverUrl: f.server.tunnelPublicUrl!,
      authorizedCount: (f.server.authorizedPhones ?? []).length,
      payload: encodeFamilyInvitePayload({
        serverUrl: f.server.tunnelPublicUrl!,
        familyId: f.server.boundFamilyId,
        familyName: f.server.familyName,
      }),
    }));

  const handleManagerAuth = (managerUrl: string, phone: string) => {
    const cleanPhone = phone.trim();
    if (!cleanPhone || cleanPhone.length < 5) {
      return {
        ok: false as const,
        error: '请输入有效的授权手机号',
      };
    }
    const idx = BOT_AUTHORIZED_ACCOUNTS.findIndex(
      (allowed) => allowed.toLowerCase() === cleanPhone.toLowerCase()
    );
    if (idx === -1) {
      return {
        ok: false as const,
        error: `该手机号未获管理员授权，请联系管理员添加（可试用：${BOT_AUTHORIZED_ACCOUNTS.join(' / ')}）`,
      };
    }

    const seq = idx + 1;
    const familyId = `4a9f2c10-8e3b-4d7a-9b12-10000000000${seq}`;
    const targetDomain = `https://${seq}.v0v0.cc.cd`;
    const tokenHeader = btoa(
      JSON.stringify({ a: '8f8d16', s: 'hearth-3000', t: familyId })
    )
      .replace(/\+/g, '-')
      .replace(/\//g, '_')
      .replace(/=+$/, '');
    const tunnelToken = `${tokenHeader}.${pseudoBase64(cleanPhone, 18)}`;
    const pairingBundle = encodePairingBundle({
      familyId,
      authorizedAccount: cleanPhone,
      tunnelDomain: targetDomain,
      tunnelToken,
    });

    setLatestPairingPayload(pairingBundle);
    updateFamily(activeBackendFamily.key, (fam) => ({
      ...fam,
      server: {
        ...fam.server,
        managerUrl: managerUrl.trim() || fam.server.managerUrl,
      },
    }));

    return {
      ok: true as const,
      familyId,
      authorizedAccount: cleanPhone,
      targetDomain,
      tunnelToken,
      pairingBundle,
      expiresAt: null as number | null,
    };
  };

  const handleSetupConsoleAdmin = (username: string, password: string, confirmPassword: string) => {
    const cleanUser = username.trim();
    if (consoleAdmin.configured) {
      setConsoleAdmin((prev) => ({
        ...prev,
        error: `本机已设置管理员「${prev.username}」，请直接登录`,
      }));
      return;
    }
    if (cleanUser.length < 2) {
      setConsoleAdmin((prev) => ({ ...prev, error: '管理员用户名至少需要 2 个字符' }));
      return;
    }
    if (password.length < 4) {
      setConsoleAdmin((prev) => ({ ...prev, error: '管理员密码至少需要 4 位' }));
      return;
    }
    if (password !== confirmPassword) {
      setConsoleAdmin((prev) => ({ ...prev, error: '两次输入的密码不一致' }));
      return;
    }
    setConsoleAdminSecret(password);
    setConsoleAdmin({
      configured: true,
      unlocked: true,
      username: cleanUser,
      error: null,
    });
  };

  const handleLoginConsoleAdmin = (username: string, password: string) => {
    const cleanUser = username.trim();
    if (!cleanUser || !password) {
      setConsoleAdmin((prev) => ({ ...prev, error: '请输入管理员用户名与密码' }));
      return;
    }
    if (
      cleanUser.toLowerCase() !== consoleAdmin.username.toLowerCase() ||
      password !== consoleAdminSecret
    ) {
      setConsoleAdmin((prev) => ({ ...prev, error: '管理员用户名或密码错误' }));
      return;
    }
    setConsoleAdmin((prev) => ({ ...prev, unlocked: true, error: null }));
  };

  const handleLockConsole = () => {
    setConsoleAdmin((prev) => ({ ...prev, unlocked: false, error: null }));
  };

  const handleApplyTokenConfig = (
    rawTokenOrBundle: string,
    domain: string,
    familyId: string,
    adminAccount: string
  ) => {
    const decoded = decodePairingBundle(rawTokenOrBundle);
    const resolvedToken = (decoded.tunnelToken || rawTokenOrBundle).trim();
    const resolvedDomain = (domain.trim() || decoded.tunnelDomain || 'https://1.v0v0.cc.cd').trim();
    const publicUrl = resolvedDomain.startsWith('http')
      ? resolvedDomain
      : `https://${resolvedDomain}`;
    const resolvedFamilyId = (familyId.trim() || decoded.familyId || activeBackendFamily.server.boundFamilyId).trim();
    const resolvedAdmin = (adminAccount.trim() || decoded.authorizedAccount || '').trim();

    const targetFamily =
      families.find(
        (f) =>
          (resolvedFamilyId && f.server.boundFamilyId === resolvedFamilyId) ||
          normalizeUrl(f.server.tunnelPublicUrl ?? '') === normalizeUrl(publicUrl)
      ) ?? activeBackendFamily;

    const prevFamId = targetFamily.server.boundFamilyId;
    const prevAdmin = targetFamily.server.authorizedAdminAccount;
    const familyChanged =
      (Boolean(prevFamId) &&
        Boolean(resolvedFamilyId) &&
        prevFamId.toLowerCase() !== resolvedFamilyId.toLowerCase()) ||
      (Boolean(prevAdmin) &&
        Boolean(resolvedAdmin) &&
        normalizePhone(prevAdmin).toLowerCase() !== normalizePhone(resolvedAdmin).toLowerCase());

    setActiveBackendKey(targetFamily.key);
    updateFamily(targetFamily.key, (fam) => {
      const basePhones = familyChanged ? [] : (fam.server.authorizedPhones ?? []);
      const baseMembers = familyChanged ? [] : fam.members;
      const adminPhoneNorm = normalizePhone(resolvedAdmin);
      const hasAdminPhone =
        adminPhoneNorm.length >= 5 &&
        basePhones.some((p) => normalizePhone(p.phone).toLowerCase() === adminPhoneNorm.toLowerCase());
      const existingAdminMember = baseMembers.find((m) => isMemberMatchingAdmin(m, resolvedAdmin));
      const nextPhones =
        adminPhoneNorm.length >= 5 && !hasAdminPhone
          ? [
              {
                phone: adminPhoneNorm,
                note: '管理员（家庭创建者）',
                usedByMemberId: existingAdminMember?.id ?? null,
                usedByDisplayName: existingAdminMember?.displayName ?? null,
                createdAt: Date.now(),
              },
              ...basePhones,
            ]
          : basePhones;

      return {
        ...fam,
        server: {
          ...fam.server,
          running: true,
          paired: true,
          registrationLocked: familyChanged ? false : fam.server.registrationLocked,
          tunnelKind: 'dedicated',
          tunnelRunning: Boolean(resolvedToken),
          tunnelPublicUrl: publicUrl,
          tunnelToken: resolvedToken,
          boundFamilyId: resolvedFamilyId,
          authorizedAdminAccount: resolvedAdmin,
          authorizedPhones: nextPhones,
        },
        members: baseMembers.map((m) => ({
          ...m,
          isAdmin: isMemberMatchingAdmin(m, resolvedAdmin),
        })),
        rooms: familyChanged
          ? [
              {
                id: 'living-room',
                name: '客厅大厅',
                description: '全家人日常聊天与报平安',
                createdAt: Date.now(),
              },
            ]
          : fam.rooms,
        messages: familyChanged ? [] : fam.messages,
      };
    });

    if (familyChanged) {
      const nextAccounts = savedAccounts.filter((a) => a.familyKey !== targetFamily.key);
      setSavedAccounts(nextAccounts);
      if (activeAccount && activeAccount.familyKey === targetFamily.key) {
        setActiveAccountKey(nextAccounts[0]?.accountKey ?? '');
      }
    }
  };

  const handleConnectTargetFamily = (params: {
    serverUrl: string;
    expectedFamilyId?: string;
  }):
    | { ok: true; familyKey: string; server: ServerState; needsAdminActivation: boolean }
    | { ok: false; error: string } => {
    const targetNorm = normalizeUrl(params.serverUrl);
    const matched = families.find(
      (f) => normalizeUrl(f.server.tunnelPublicUrl ?? '') === targetNorm
    );
    if (!matched) {
      return {
        ok: false,
        error: `未找到域名 ${params.serverUrl} 对应的家庭后端（可试试扫描家庭 2：https://2.v0v0.cc.cd 或先在「后端界面」开启隧道）`,
      };
    }
    if (!matched.server.running) {
      return {
        ok: false,
        error: `家庭「${matched.server.familyName}」服务端已停止，请先在「后端界面」启动`,
      };
    }
    if (!matched.server.paired || !matched.server.tunnelRunning) {
      return {
        ok: false,
        error: `家庭「${matched.server.familyName}」的后端隧道尚未开启，请先在「后端界面」扫码启动隧道`,
      };
    }
    if (
      params.expectedFamilyId &&
      matched.server.boundFamilyId &&
      params.expectedFamilyId.toLowerCase() !== matched.server.boundFamilyId.toLowerCase()
    ) {
      return {
        ok: false,
        error: `二维码家庭编号 (${params.expectedFamilyId}) 与目标域名服务端 (${matched.server.boundFamilyId}) 不匹配，已阻止误连`,
      };
    }
    const needsAdminActivation =
      Boolean(matched.server.authorizedAdminAccount) &&
      !matched.members.some((m) => isMemberMatchingAdmin(m, matched.server.authorizedAdminAccount));
    return {
      ok: true,
      familyKey: matched.key,
      server: matched.server,
      needsAdminActivation,
    };
  };

  const handleAuthorizePhone = (
    targetFamilyKey: string,
    rawPhone: string,
    rawNote: string
  ): string | null => {
    const cleanPhone = normalizePhone(rawPhone);
    if (cleanPhone.length < 5) {
      return '请输入有效的待授权手机号（至少 5 位数字）';
    }
    const targetFamily = families.find((f) => f.key === targetFamilyKey);
    if (!targetFamily) return '目标家庭服务端不存在';
    const existingMember = targetFamily.members.find(
      (m) => m.phone && normalizePhone(m.phone).toLowerCase() === cleanPhone.toLowerCase()
    );
    if (existingMember) {
      return `手机号 ${cleanPhone} 已绑定成员「${existingMember.displayName}」，无需重复授权`;
    }
    updateFamily(targetFamily.key, (fam) => {
      const currentList = fam.server.authorizedPhones ?? [];
      const entry = {
        phone: cleanPhone,
        note: rawNote.trim(),
        usedByMemberId: null,
        usedByDisplayName: null,
        createdAt: Date.now(),
      };
      const filtered = currentList.filter(
        (item) => normalizePhone(item.phone).toLowerCase() !== cleanPhone.toLowerCase()
      );
      return {
        ...fam,
        server: {
          ...fam.server,
          authorizedPhones: [entry, ...filtered],
        },
      };
    });
    return null;
  };

  const handleRevokeAuthorizedPhone = (targetFamilyKey: string, rawPhone: string) => {
    const cleanPhone = normalizePhone(rawPhone).toLowerCase();
    const targetFamily = families.find((f) => f.key === targetFamilyKey);
    if (!targetFamily) return;
    const adminNorm = normalizePhone(targetFamily.server.authorizedAdminAccount).toLowerCase();
    if (cleanPhone === adminNorm) return;

    const removedMemberIds = targetFamily.members
      .filter(
        (m) =>
          Boolean(m.phone) &&
          normalizePhone(m.phone ?? '').toLowerCase() === cleanPhone &&
          !m.isAdmin
      )
      .map((m) => m.id);

    updateFamily(targetFamilyKey, (fam) => ({
      ...fam,
      server: {
        ...fam.server,
        authorizedPhones: (fam.server.authorizedPhones ?? []).filter(
          (item) => normalizePhone(item.phone).toLowerCase() !== cleanPhone
        ),
      },
      members: fam.members.filter((m) => !removedMemberIds.includes(m.id)),
    }));

    if (removedMemberIds.length > 0) {
      const nextAccounts = savedAccounts.filter(
        (a) => !(a.familyKey === targetFamilyKey && removedMemberIds.includes(a.userId))
      );
      setSavedAccounts(nextAccounts);
      if (
        activeAccount &&
        activeAccount.familyKey === targetFamilyKey &&
        removedMemberIds.includes(activeAccount.userId)
      ) {
        setActiveAccountKey(nextAccounts[0]?.accountKey ?? '');
      }
    }
  };

  const handleRemoveMember = (targetFamilyKey: string, memberId: string) => {
    const targetFamily = families.find((f) => f.key === targetFamilyKey);
    if (!targetFamily) return;
    const removing = targetFamily.members.find((m) => m.id === memberId);
    if (
      !removing ||
      removing.isAdmin ||
      isMemberMatchingAdmin(removing, targetFamily.server.authorizedAdminAccount)
    ) {
      return;
    }
    const removingPhone = removing.phone ? normalizePhone(removing.phone).toLowerCase() : '';
    updateFamily(targetFamilyKey, (fam) => ({
      ...fam,
      server: {
        ...fam.server,
        authorizedPhones: removingPhone
          ? (fam.server.authorizedPhones ?? []).filter(
              (entry) => normalizePhone(entry.phone).toLowerCase() !== removingPhone
            )
          : fam.server.authorizedPhones,
      },
      members: fam.members.filter((m) => m.id !== memberId),
    }));
    const nextAccounts = savedAccounts.filter(
      (a) => !(a.familyKey === targetFamilyKey && a.userId === memberId)
    );
    setSavedAccounts(nextAccounts);
    if (
      activeAccount &&
      activeAccount.familyKey === targetFamilyKey &&
      activeAccount.userId === memberId
    ) {
      setActiveAccountKey(nextAccounts[0]?.accountKey ?? '');
    }
  };

  const handleRegisterMember = (
    targetFamilyKey: string,
    rawPhone: string,
    displayName: string,
    roleLabel: string,
    pin: string,
    passphrase: string
  ): string | null => {
    const targetFamily = families.find((f) => f.key === targetFamilyKey);
    if (!targetFamily) return '目标家庭服务端不存在';
    const cleanPhone = normalizePhone(rawPhone);
    const name = displayName.trim();
    if (cleanPhone.length < 5) {
      return '请输入管理员预授权的手机号';
    }
    if (name.length < 2 || pin.length < 4) {
      return '聊天昵称至少 2 字，密码/PIN 至少 4 位';
    }
    if (
      targetFamily.members.some(
        (m) => m.phone && normalizePhone(m.phone).toLowerCase() === cleanPhone.toLowerCase()
      )
    ) {
      return '该手机号已在当前家庭注册，请切换至「已有账号登录」';
    }
    if (targetFamily.members.some((m) => m.displayName.toLowerCase() === name.toLowerCase())) {
      return '该聊天昵称已被其他家人使用，请换一个便于辨识的昵称';
    }
    const adminNorm = normalizePhone(targetFamily.server.authorizedAdminAccount).toLowerCase();
    const isAdmin = Boolean(adminNorm) && cleanPhone.toLowerCase() === adminNorm;

    if (isAdmin && targetFamily.members.some((m) => m.isAdmin)) {
      return '管理员账号已激活，请直接登录或联系管理员添加新成员';
    }
    if (
      !isAdmin &&
      targetFamily.server.authorizedAdminAccount &&
      name.toLowerCase() === targetFamily.server.authorizedAdminAccount.trim().toLowerCase()
    ) {
      return '该昵称与管理员账号保留字冲突，请换一个昵称';
    }

    if (!isAdmin && targetFamily.server.registrationLocked) {
      return '管理员已开启「新成员锁定」，暂不接受新成员加入';
    }

    const allowEntry = (targetFamily.server.authorizedPhones ?? []).find(
      (entry) => normalizePhone(entry.phone).toLowerCase() === cleanPhone.toLowerCase()
    );
    if (!isAdmin) {
      if (!allowEntry) {
        return `手机号 ${cleanPhone} 未在管理员授权白名单内，请先联系管理员添加授权手机号`;
      }
      if (allowEntry.usedByMemberId) {
        return `手机号 ${cleanPhone} 已被成员「${allowEntry.usedByDisplayName || '家人'}」绑定使用`;
      }
    }

    const created: FamilyMember = {
      id: `u-${Date.now()}`,
      phone: cleanPhone,
      displayName: name,
      roleLabel: roleLabel.trim() || (isAdmin ? '管理员' : allowEntry?.note || '家人'),
      online: true,
      pin,
      isAdmin,
    };
    updateFamily(targetFamily.key, (fam) => {
      const existingPhones = fam.server.authorizedPhones ?? [];
      const hasEntry = existingPhones.some(
        (item) => normalizePhone(item.phone).toLowerCase() === cleanPhone.toLowerCase()
      );
      const updatedPhones = hasEntry
        ? existingPhones.map((item) =>
            normalizePhone(item.phone).toLowerCase() === cleanPhone.toLowerCase()
              ? { ...item, usedByMemberId: created.id, usedByDisplayName: created.displayName }
              : item
          )
        : [
            {
              phone: cleanPhone,
              note: isAdmin ? '管理员' : created.roleLabel,
              usedByMemberId: created.id,
              usedByDisplayName: created.displayName,
              createdAt: Date.now(),
            },
            ...existingPhones,
          ];
      return {
        ...fam,
        server: {
          ...fam.server,
          authorizedPhones: updatedPhones,
        },
        members: [...fam.members, created],
      };
    });

    const serverUrl = targetFamily.server.tunnelPublicUrl ?? `https://${targetFamily.key}.v0v0.cc.cd`;
    upsertSavedAccount({
      accountKey: `${normalizeUrl(serverUrl)}::${created.id}`,
      familyKey: targetFamily.key,
      familyId: targetFamily.server.boundFamilyId,
      familyName: targetFamily.server.familyName,
      serverUrl,
      userId: created.id,
      phone: created.phone,
      displayName: created.displayName,
      roleLabel: created.roleLabel,
      isAdmin: Boolean(created.isAdmin),
      passphrase,
    });
    return null;
  };

  const handleLoginMember = (
    targetFamilyKey: string,
    rawAccount: string,
    pin: string,
    passphrase: string
  ): string | null => {
    const targetFamily = families.find((f) => f.key === targetFamilyKey);
    if (!targetFamily) return '目标家庭服务端不存在';
    const cleanAcc = rawAccount.trim();
    const normAccPhone = normalizePhone(cleanAcc).toLowerCase();
    const found = targetFamily.members.find(
      (m) =>
        m.pin === pin &&
        (m.displayName.trim().toLowerCase() === cleanAcc.toLowerCase() ||
          (Boolean(m.phone) && normalizePhone(m.phone ?? '').toLowerCase() === normAccPhone))
    );
    if (!found) {
      const hints = targetFamily.members
        .map((m) => (m.phone ? `${m.displayName}(${m.phone})` : m.displayName))
        .join(' / ');
      return `手机号、昵称或密码错误（该家庭可登录成员：${hints}，测试密码：1234）`;
    }
    updateFamily(targetFamily.key, (fam) => ({
      ...fam,
      members: fam.members.map((m) => (m.id === found.id ? { ...m, online: true } : m)),
    }));
    const serverUrl = targetFamily.server.tunnelPublicUrl ?? `https://${targetFamily.key}.v0v0.cc.cd`;
    const isAdmin = Boolean(
      found.isAdmin || isMemberMatchingAdmin(found, targetFamily.server.authorizedAdminAccount)
    );
    upsertSavedAccount({
      accountKey: `${normalizeUrl(serverUrl)}::${found.id}`,
      familyKey: targetFamily.key,
      familyId: targetFamily.server.boundFamilyId,
      familyName: targetFamily.server.familyName,
      serverUrl,
      userId: found.id,
      phone: found.phone,
      displayName: found.displayName,
      roleLabel: found.roleLabel,
      isAdmin,
      passphrase,
    });
    return null;
  };

  const handleSwitchSavedAccount = (accountKey: string) => {
    const target = savedAccounts.find((a) => a.accountKey === accountKey);
    if (!target) return;
    setActiveAccountKey(target.accountKey);
  };

  const handleRemoveSavedAccount = (accountKey: string) => {
    const next = savedAccounts.filter((a) => a.accountKey !== accountKey);
    setSavedAccounts(next);
    if (accountKey === activeAccountKey) {
      setActiveAccountKey(next[0]?.accountKey ?? '');
    }
  };

  const handleSelectSameFamilyMember = (memberId: string) => {
    const targetMember = activeFrontendFamily.members.find((m) => m.id === memberId);
    if (!targetMember) return;
    const serverUrl =
      activeFrontendFamily.server.tunnelPublicUrl ?? `https://${activeFrontendFamily.key}.v0v0.cc.cd`;
    const isAdmin = Boolean(
      targetMember.isAdmin ||
        isMemberMatchingAdmin(targetMember, activeFrontendFamily.server.authorizedAdminAccount)
    );
    upsertSavedAccount({
      accountKey: `${normalizeUrl(serverUrl)}::${targetMember.id}`,
      familyKey: activeFrontendFamily.key,
      familyId: activeFrontendFamily.server.boundFamilyId,
      familyName: activeFrontendFamily.server.familyName,
      serverUrl,
      userId: targetMember.id,
      phone: targetMember.phone,
      displayName: targetMember.displayName,
      roleLabel: targetMember.roleLabel,
      isAdmin,
      passphrase: activeAccount?.passphrase || 'warm-home-2026',
    });
  };

  const handleUpdatePassphrase = (newPassphrase: string) => {
    const trimmed = newPassphrase.trim();
    if (trimmed.length < 4 || !activeAccount) return;
    setSavedAccounts((prev) =>
      prev.map((a) =>
        a.accountKey === activeAccount.accountKey ? { ...a, passphrase: trimmed } : a
      )
    );
  };

  const handleChangePin = (userId: string, currentPin: string, newPin: string): string | null => {
    const target = activeFrontendFamily.members.find((m) => m.id === userId);
    if (!target) return '账号不存在';
    if (target.pin !== currentPin) return '当前 PIN 码不正确';
    if (newPin.trim().length < 4) return '新 PIN 码至少 4 位';
    updateFamily(activeFrontendFamily.key, (fam) => ({
      ...fam,
      members: fam.members.map((m) => (m.id === userId ? { ...m, pin: newPin.trim() } : m)),
    }));
    return null;
  };

  const handleResetMemberPin = (familyKey: string, memberId: string, newPin: string) => {
    updateFamily(familyKey, (fam) => ({
      ...fam,
      members: fam.members.map((m) => (m.id === memberId ? { ...m, pin: newPin, online: false } : m)),
    }));
  };

  const handleCreateRoom = (name: string, description: string) => {
    const created: ChatRoom = {
      id: `room-${Date.now()}`,
      name,
      description: description || '家庭私密频道',
      createdAt: Date.now(),
    };
    updateFamily(activeFrontendFamily.key, (fam) => ({
      ...fam,
      rooms: [...fam.rooms, created],
    }));
  };

  const handleSendMessage = (roomId: string, text: string, passphrase: string) => {
    const sender =
      activeFrontendFamily.members.find((m) => m.id === activeAccount?.userId) ??
      activeFrontendFamily.members[0];
    if (!sender) return;
    const now = Date.now();
    const newMessage: ChatMessage = {
      id: `m-${now}`,
      roomId,
      senderId: sender.id,
      senderName: sender.displayName,
      senderRole: sender.roleLabel,
      plaintext: text,
      ciphertextPreview: `${pseudoBase64(`${passphrase}:${text}:${now}`, 28)}==`,
      ivPreview: pseudoBase64(`${now}:${roomId}`, 12),
      createdAt: now,
    };
    updateFamily(activeFrontendFamily.key, (fam) => ({
      ...fam,
      messages: [...fam.messages, newMessage],
    }));
  };

  return (
    <div className="min-h-screen bg-[#F4F5F7] text-slate-900 flex flex-col">
      {/* Minimal Switcher Bar Only */}
      <div className="sticky top-0 z-40 bg-white/95 backdrop-blur border-b border-slate-200/80 h-14 px-4 flex items-center justify-center">
        <div
          role="tablist"
          aria-label="前后端界面切换"
          className="inline-flex items-center gap-1 p-1 bg-slate-100 border border-slate-200/80 rounded-xl"
        >
          <button
            type="button"
            role="tab"
            aria-selected={activeInterface === 'frontend'}
            onClick={() => setActiveInterface('frontend')}
            className={`inline-flex items-center gap-2 px-4 py-1.5 text-sm font-medium rounded-lg transition-colors whitespace-nowrap shrink-0 ${
              activeInterface === 'frontend'
                ? 'bg-sky-600 text-white shadow-xs'
                : 'text-slate-600 hover:text-slate-900'
            }`}
          >
            <Smartphone className="w-4 h-4" />
            前端界面
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={activeInterface === 'backend'}
            onClick={() => setActiveInterface('backend')}
            className={`inline-flex items-center gap-2 px-4 py-1.5 text-sm font-medium rounded-lg transition-colors whitespace-nowrap shrink-0 ${
              activeInterface === 'backend'
                ? 'bg-teal-700 text-white shadow-xs'
                : 'text-slate-600 hover:text-slate-900'
            }`}
          >
            <Server className="w-4 h-4" />
            后端界面
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={activeInterface === 'source'}
            onClick={() => setActiveInterface('source')}
            className={`inline-flex items-center gap-2 px-4 py-1.5 text-sm font-medium rounded-lg transition-colors whitespace-nowrap shrink-0 ${
              activeInterface === 'source'
                ? 'bg-slate-900 text-white shadow-xs'
                : 'text-slate-600 hover:text-slate-900'
            }`}
          >
            <Code2 className="w-4 h-4" />
            工程源码
          </button>
        </div>
      </div>

      <main className="flex-1">
        {activeInterface === 'frontend' && (
          <FrontendChatView
            familyKey={activeFrontendFamily.key}
            server={activeFrontendFamily.server}
            members={activeFrontendFamily.members}
            rooms={activeFrontendFamily.rooms}
            messages={activeFrontendFamily.messages}
            currentUserId={activeAccount?.userId ?? activeFrontendFamily.members[0]?.id ?? ''}
            authorizedAccounts={BOT_AUTHORIZED_ACCOUNTS}
            savedAccounts={savedAccounts}
            activeAccountKey={activeAccount?.accountKey ?? ''}
            activePassphrase={activeAccount?.passphrase ?? 'warm-home-2026'}
            availableFamilyInvites={availableFamilyInvites}
            latestFamilyInvitePayload={
              activeFrontendFamily.server.paired && activeFrontendFamily.server.tunnelPublicUrl
                ? encodeFamilyInvitePayload({
                    serverUrl: activeFrontendFamily.server.tunnelPublicUrl,
                    familyId: activeFrontendFamily.server.boundFamilyId,
                    familyName: activeFrontendFamily.server.familyName,
                  })
                : ''
            }
            onSelectUser={handleSelectSameFamilyMember}
            onSwitchSavedAccount={handleSwitchSavedAccount}
            onRemoveSavedAccount={handleRemoveSavedAccount}
            onUpdatePassphrase={handleUpdatePassphrase}
            onConnectTargetFamily={handleConnectTargetFamily}
            onManagerAuth={handleManagerAuth}
            onCopyToClipboard={setLastCopiedCredential}
            onRegisterMember={handleRegisterMember}
            onLoginMember={handleLoginMember}
            onChangePin={handleChangePin}
            onCreateRoom={handleCreateRoom}
            onSendMessage={handleSendMessage}
            onAuthorizePhone={(phone, note) =>
              handleAuthorizePhone(activeFrontendFamily.key, phone, note)
            }
            onRevokeAuthorizedPhone={(phone) =>
              handleRevokeAuthorizedPhone(activeFrontendFamily.key, phone)
            }
            onToggleRegistrationLock={(locked) =>
              updateFamily(activeFrontendFamily.key, (fam) => ({
                ...fam,
                server: { ...fam.server, registrationLocked: locked },
              }))
            }
            onAdminResetMemberPin={(memberId, newPin) =>
              handleResetMemberPin(activeFrontendFamily.key, memberId, newPin)
            }
            onAdminRemoveMember={(memberId) =>
              handleRemoveMember(activeFrontendFamily.key, memberId)
            }
          />
        )}
        {activeInterface === 'backend' && (
          <div className="space-y-2">
            <div className="max-w-6xl mx-auto px-4 pt-4 flex flex-wrap items-center justify-between gap-3">
              <div className="text-xs text-slate-500">
                模拟多台闲置手机后端实例（每个家庭独立专属域名与 SQLite 加密库，互不串群）
              </div>
              <div className="inline-flex items-center gap-1 p-1 bg-white border border-slate-200 rounded-xl">
                {families.map((fam) => (
                  <button
                    key={fam.key}
                    type="button"
                    onClick={() => setActiveBackendKey(fam.key)}
                    className={`px-3 py-1.5 text-xs font-medium rounded-lg transition-colors whitespace-nowrap shrink-0 ${
                      fam.key === activeBackendFamily.key
                        ? 'bg-teal-700 text-white'
                        : 'text-slate-600 hover:bg-slate-50 hover:text-slate-900'
                    }`}
                  >
                    {fam.server.familyName} · {fam.server.tunnelPublicUrl?.replace('https://', '') ?? '未绑定'}
                  </button>
                ))}
              </div>
            </div>
            <BackendServerView
              key={activeBackendFamily.key}
              server={activeBackendFamily.server}
              members={activeBackendFamily.members}
              rooms={activeBackendFamily.rooms}
              messages={activeBackendFamily.messages}
              lastCopiedCredential={lastCopiedCredential}
              latestPairingPayload={latestPairingPayload}
              consoleAdmin={consoleAdmin}
              onSetupConsoleAdmin={handleSetupConsoleAdmin}
              onLoginConsoleAdmin={handleLoginConsoleAdmin}
              onLockConsole={handleLockConsole}
              onStartServer={(familyName, port) =>
                updateFamily(activeBackendFamily.key, (fam) => ({
                  ...fam,
                  server: {
                    ...fam.server,
                    running: true,
                    familyName,
                    port,
                    tunnelKind: fam.server.tunnelToken ? 'dedicated' : 'none',
                    tunnelRunning: Boolean(fam.server.tunnelToken),
                  },
                }))
              }
              onStopServer={() =>
                updateFamily(activeBackendFamily.key, (fam) => ({
                  ...fam,
                  server: {
                    ...fam.server,
                    running: false,
                    tunnelKind: 'none',
                    tunnelRunning: false,
                  },
                }))
              }
              onAuthorizePhone={(phone, note) =>
                handleAuthorizePhone(activeBackendFamily.key, phone, note)
              }
              onRevokeAuthorizedPhone={(phone) =>
                handleRevokeAuthorizedPhone(activeBackendFamily.key, phone)
              }
              onToggleRegistrationLock={(locked) =>
                updateFamily(activeBackendFamily.key, (fam) => ({
                  ...fam,
                  server: { ...fam.server, registrationLocked: locked },
                }))
              }
              onToggleMemberOnline={(memberId) =>
                updateFamily(activeBackendFamily.key, (fam) => ({
                  ...fam,
                  members: fam.members.map((m) =>
                    m.id === memberId ? { ...m, online: !m.online } : m
                  ),
                }))
              }
              onResetMemberPin={(memberId, newPin) =>
                handleResetMemberPin(activeBackendFamily.key, memberId, newPin)
              }
              onRemoveMember={(memberId) =>
                handleRemoveMember(activeBackendFamily.key, memberId)
              }
              onApplyTokenConfig={handleApplyTokenConfig}
              onStartTunnel={(domain, token) => {
                const trimmed = domain.trim();
                const publicUrl = trimmed
                  ? trimmed.startsWith('http')
                    ? trimmed
                    : `https://${trimmed}`
                  : 'https://1.v0v0.cc.cd';
                updateFamily(activeBackendFamily.key, (fam) => ({
                  ...fam,
                  server: {
                    ...fam.server,
                    tunnelKind: 'dedicated',
                    tunnelRunning: true,
                    tunnelPublicUrl: publicUrl,
                    tunnelToken: token.trim(),
                  },
                }));
              }}
              onStopTunnel={() =>
                updateFamily(activeBackendFamily.key, (fam) => ({
                  ...fam,
                  server: {
                    ...fam.server,
                    tunnelKind: 'none',
                    tunnelRunning: false,
                  },
                }))
              }
              onResetPairing={() => {
                const targetKey = activeBackendFamily.key;
                updateFamily(targetKey, (fam) => ({
                  ...fam,
                  server: {
                    ...fam.server,
                    paired: false,
                    boundFamilyId: '',
                    authorizedAdminAccount: '',
                    registrationLocked: false,
                    authorizedPhones: [],
                    tunnelKind: 'none',
                    tunnelRunning: false,
                    tunnelPublicUrl: null,
                    tunnelToken: '',
                  },
                  members: [],
                  rooms: [
                    {
                      id: 'living-room',
                      name: '客厅大厅',
                      description: '全家人日常聊天与报平安',
                      createdAt: Date.now(),
                    },
                  ],
                  messages: [],
                }));
                const nextAccounts = savedAccounts.filter((a) => a.familyKey !== targetKey);
                setSavedAccounts(nextAccounts);
                if (activeAccount && activeAccount.familyKey === targetKey) {
                  setActiveAccountKey(nextAccounts[0]?.accountKey ?? '');
                }
              }}
            />
          </div>
        )}
        {activeInterface === 'source' && <ProjectSourceExplorer />}
      </main>
    </div>
  );
}
