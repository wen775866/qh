# HearthChat — 前后端分离 Kotlin 家庭私密聊天（双 APK + TunnelOps 对接架构）

HearthChat 是一个纯 Kotlin 编写的多家庭隔离端到端加密聊天工程，拆分为三个 Gradle 模块并通过 GitHub Actions 自动打包出 **两个独立 APK**：

- **`:server-app`（后端服务端 APK，建议装于家里常连电源与 Wi-Fi 的闲置手机）**：Android `ForegroundService`（含电池优化白名单引导）+ **Ktor Netty（仅监听回环端口 `127.0.0.1:3000`）** + **Room SQLite** + **内置 Cloudflare Tunnel (`libcloudflared.so`, 默认 `--protocol http2` 断线指数退避重连)** + **管理员专属离线 AI 整理中心（ML Kit 中文 OCR + MediaPipe 本地模型）**。**仓库构建不注入任何隧道 Token，后端也不主动连接管理端。**
- **`:client-app`（前端客户端 APK，家庭成员与管理员手机均安装此 APK）**：**Jetpack Compose (Material 3)** + **Ktor OkHttp WebSocket（20s 心跳保活，401 自动退回登录）** + **AES-256-GCM 端到端加密** + **Multi-Family AccountVault（多家庭账号切换）** + **TunnelOps 授权手机号建家 / 防泄露 `JOIN1:` 二维码入家**。
- **`:shared`（共享协议与加密模块）**：统一 DTO、WebSocket 帧、TunnelOps 协议、`PairingBundleCodec`（支持 `HEARTH1:` 后端配对包、`JOIN1:` 家人入家二维码、TunnelOps JSON、`cloudflared --token` 命令及纯 Token 解析）与 `CryptoBox`。

---

## 一、 家庭隔离与防泄露入家流程

1. **后端闲置手机独立控制台初始化**：
   - 安装 `:server-app` 后首次打开先设置服务端控制台管理员用户名与密码（随机盐 PBKDF2-HMAC-SHA256 保存于本地 Room 数据库），解锁后可申请忽略电池优化以保证后台隧道稳定。
2. **管理员建家获取专属域名与隧道 Token**：
   - 管理员在前端 APK 选择 **「建家管理员授权」**，输入管理端（默认 `https://v0v0.cc.cd`）已授权的手机号登录 `POST /api/external/login`。
   - 管理端下发永不回收复用的专属 HTTPS 域名（如 `https://1.v0v0.cc.cd`）、`tunnelId` 与 `token`。前端自动切换至该专属域名并立即断开管理端，随后生成 **`HEARTH1:` 配对二维码**。
3. **闲置手机扫码启动 HTTP/2 隧道**：
   - 在 `:server-app` 点击 **「扫描前端二维码」** 识别 `HEARTH1:` 二维码（或手动粘贴），自动绑定 `familyId`、指定管理员手机号、拉起 `127.0.0.1:3000` 服务并用 `--protocol http2` 启动 `libcloudflared.so`。
   - 若后续更换绑定其他家庭或点击 **「解绑当前家庭并清空隧道 Token」**，后端会自动踢出旧会话并清空本地成员、白名单、频道、消息及重置 JWT 密钥，确保家庭间严格隔离。
4. **管理员首次激活与防泄露 `JOIN1:` 邀请家人**：
   - 管理员返回前端 APK 激活管理员身份（设定聊天昵称、个人 PIN 与家庭共享加密口令）。只有管理员的前端会显示 **「家庭管理控制台」** 入口。
   - **防二维码泄露机制**：管理员必须在管理控制台先输入家人手机号加入 **授权手机号白名单**，再展示 **`JOIN1:` 入家二维码**（仅包含 HTTPS 域名与 `familyId`，不含任何隧道 Token 或免密凭证）。
   - 其他家庭成员用前端 APK 直接扫码（支持先扫码再到注册页填写口令），输入管理员已授权的手机号并设定个人聊天昵称与 PIN 即可注册进入，聊天室直接显示该成员昵称。
5. **多家庭账号切换**：
   - 客户端内置加密的 Multi-Family `AccountVault`（Android Keystore AES-GCM 加固），支持保存并一键切换多个不同家庭的账号（例如家庭 1、外婆小院家庭 2），自动切换对应域名、JWT 凭证与 E2EE 加密口令。

---

## 二、 管理端接口契约与仓库配置

- **前端鉴权接口**：`POST https://v0v0.cc.cd/api/external/login`
  - 请求体：`{ "phone": "13800138000" }`
  - 成功响应：`{ "ok": true, "phone": "...", "domain": "1.v0v0.cc.cd", "url": "https://1.v0v0.cc.cd", "tunnelId": "...", "token": "eyJhIjoi...", "expiresAt": null }`
- **健康检查接口**：`GET https://v0v0.cc.cd/api/health`
- **可选仓库变量**：`:client-app` 可选配置 `MANAGEMENT_PORTAL_URL`（默认即为 `https://v0v0.cc.cd`），**无需任何 API Key 或隧道 Token 变量**。

---

## 三、 推送到 GitHub 并自动生成双 APK

工程已在 **两个位置** 同步配置了 GitHub Actions 自动打包工作流，无论采用哪种推送方式都会在 **任意分支 / 标签推送、PR 或手动触发** 时自动启动构建：

1. **直接推送整个工作区仓库**（使用仓库根目录 `/.github/workflows/build-apks.yml`，自动进入 `kotlin-family-chat` 目录打包）；
2. **下载 `hearthchat-kotlin-dual-apk.zip` 后单独建仓推送**（使用压缩包内的 `.github/workflows/build-apks.yml`）。

```bash
git init
git add .
git commit -m "feat: dual-apk family chat with HTTP/2 tunnel, phone allowlist & multi-family vault"
git branch -M main
git remote add origin https://github.com/<你的用户名>/<你的仓库名>.git
git push -u origin main
```

- 推送后前往 GitHub **Actions** 标签页，等待 `Build HearthChat Dual APKs (Frontend + Backend)` 运行完成。每次分支推送或手动触发都会自动叠加版本号（`v1.3.1` → `v1.3.2`…，并同步递增 Android `versionCode` 与 APK 文件名），自动完成 `zipalign` 与 **V1+V2+V3 签名校验**（未配置专属签名 Secrets 时会自动生成并缓存 CI 签名证书，不再输出无法安装的未签名包），并直接发布到仓库 **Releases** 页面与构建摘要（可不解压 `.zip` 直接点击下载并安装 `.apk`）。
- 也可在 **Actions → Build HearthChat Dual APKs → Run workflow** 手动触发，并可选择 `patch` / `minor` / `major` 自动递增方式或手动指定 `custom_version`；推送 `v*` 标签（如 `git tag v2.0.0 && git push origin v2.0.0`）也会按该标签版本直接打包发布。
- 若仓库首次导入或 Fork 后未见工作流运行，请确认 GitHub 仓库的 **Settings → Actions → General** 已启用 *Allow all actions and reusable workflows* 与 *Read and write permissions*，并且仓库根目录确实包含 `.github/workflows/build-apks.yml`。

---

## 四、 本地构建与真机运行注意事项

- **架构要求**：`:server-app` 仅打包 `arm64-v8a`（适配主流 64 位 Android 真机，内置 `libcloudflared.so` 与 MediaPipe 端侧推理库）。
- **本地 Gradle 构建**：仓库通过 `gradle/actions/setup-gradle@v5`（Gradle `8.10.2`）在 CI 中自动构建，未提交 `gradlew` 脚本；如需命令行本地编译，请安装 Gradle `8.10.2` 后执行 `gradle :client-app:assembleDebug :server-app:assembleDebug`。
- **端到端加密与本机密钥保护**：消息采用 `AES-256-GCM`（结合 `familyId` 的家庭作用域 PBKDF2 派生盐，兼容旧版密文读取）；客户端会话 Token、家庭共享口令与管理员凭证均经 Android Keystore AES-GCM 加密持久化。支持在聊天页与安全设置中随时更新家庭加密口令。
- **WebSocket 与局域网禁用**：已全面取消明文 `http://` 局域网直连及 URL Query `?token=` 鉴权，仅允许通过 `Authorization: Bearer <JWT>` 连接专属 HTTPS/WSS 隧道域名。
- **Android 非 Root 隧道 DNS 自动适配**：CI 构建时会自动从源码交叉编译带 Android DNS 补丁的静态 `libcloudflared.so`（优先读取服务端注入的手机 Wi-Fi/5G/VPN 系统 DNS 及 `223.5.5.5`、`119.29.29.29`、`1.1.1.1`、`8.8.8.8` 备用节点），无需 Root 或 `/etc/resolv.conf` 即可在真机上直连 Cloudflare 边缘节点。如遇极端网络阻断导致长期无法注册边缘节点，可尝试切换网络或暂时关闭系统代理后等待指数退避重连。
