# uni-app 环境与平台准备

## 1. 当前环境（已就绪）

- **Node** v22.23.4 / **npm** 10.9.9（Vue3/Vite 版 uni-app 要求 Node 18+）。
- 依赖已安装（`npm install`，约 961 包），`@dcloudio/*` 版本统一为 `3.0.0-5030920261208003`（Vue3 tag）。
- 已验证：
  - `npm run type-check` → 通过
  - `npm test` → 34 项全通过
  - `npm run build:h5` → 成功（产物 `dist/build/h5`）

## 2. 日常命令

```bash
cd F:/code/polaris/polaris-app
npm run dev:h5        # H5 本地调试
npm run type-check
npm test
npm run build:h5
```

## 3. App（Android / iOS）开发与云打包

uni-app App 端用 **HBuilderX** 打开本目录，运行到手机/模拟器；本机已安装到
`F:\HBuilderX\HBuilderX.exe`（正式版 5.39.2026120809）。首次导入若提示分配 AppID，
按 HBuilderX 指引生成并写回 `src/manifest.json` 即可。发布走云打包：

- 菜单「发行 → App-Android/iOS-云打包」，DCloud 云端编译并签名，**本地无需 Android Studio / SDK / Xcode**。
- 需 DCloud 账号（实名认证）；Android 可选公共测试证书或自有证书（正式发布用自有）。
- iOS 云打包由 DCloud 云端用 Xcode 编译，但签名证书/描述文件需苹果开发者账号。
- `src/manifest.json` 已配置：
  - Android 包名 `com.laimengchao.polaris`、自定义 scheme `polaris`
  - iOS `urltypes` 注册 `polaris` scheme
  - 业务深链靠该 scheme 唤起（`polaris://open/**`）；App 自有登录页不依赖 scheme，
    账号密码/邮箱验证码直连认证接口即可，无需做自定义基座即可验证登录

> 之前的 Flutter 方案需用 Gradle/NDK/CMake 本地构建；改用 uni-app 云打包后，
> 本机已卸载 Android Studio / Android SDK / Gradle 及安装包（2026-12-15），释放约 5GB。
> `F:\flutter`（Flutter SDK）暂保留，如需删除另行处理。

## 4. 环境变量覆盖（H5 调试 / 云打包）

配置集中在 `src/config/index.ts`，通过 `VITE_` 环境变量覆盖：

| 变量 | 默认 | 说明 |
|------|------|------|
| `VITE_API_BASE` | `https://polaris-sso.laimengchao.site` | 业务/认证网关 |
| `VITE_SSO_WEB` | 同上 | SSO 授权页所在 Web 站 |
| `VITE_CLIENT_ID` | `polaris-app` | 公开客户端编码 |
| `VITE_REDIRECT_URI` | `polaris://oauth/callback` | OAuth 回跳 |
| `VITE_CERT_PINS` | 空 | `host=fp1,fp2;host2=fp3` SPKI SHA-256 Base64 |
| `VITE_BIOMETRIC_ENABLED` | `false` | 生物锁开关 |
| `VITE_MAX_RETRIES` | `2` | GET 弱网重试次数 |
| `VITE_OFFLINE_TTL` | `300000` | 离线缓存 TTL（ms） |

## 5. 真机验证入口

启动首屏是登录页 `pages/login/index`；登录成功进入「应用」页 `pages/index/index`。
已登录时启动直接进入「应用」页。

底部 tabBar 四个页：`pages/index`（应用）/ `pages/todo`（消息+待办）/ `pages/approval`（审批）/
`pages/mine`（我的）。「应用」页直接展示一级菜单分组（EHR：请假、加班；财务：报销）与二级功能宫格，
图标在 `src/static/tabbar/`。「待办」页顶部切消息/待办两个 tab，「审批」页为审批列表，二者共用
`src/components/WorkListPanel.vue`（类型过滤+关键字搜索+分页+触底加载更多），分页逻辑在
`src/shared/use-paged-list.ts`，数据来自 `src/services/worklist.ts`（演示数据，接入真实接口只换 fetcher）。
「我的」页从 JWT claims 展示真实账号（`sub`）与来源（`ct`），功能列表含个人信息/消息通知/我的审批/
清除缓存/关于/退出登录。

验证要点：

- 登录：启动直达登录页，App 内账号密码/邮箱验证码直连认证接口，全程不跳浏览器，
  登录后切到「应用」页（tabBar 页面用 `switchTab`）。
- 审计：登录与业务请求的审计事件来源列为 `app`，应用列为 `ehr` / `settings` / `service`
  等目标应用，而不是 `polaris-app`。
- 安全：开启生物锁后后台恢复会校验，失败阻断并重试；证书锁定按 `VITE_CERT_PINS` 配置。
- 弱网/离线：GET 对 408/429/5xx/网络错误指数退避，网络不可达时可回退陈旧缓存。

> 验证期用于逐项观察令牌声明/静默换票/深链命中的自检页 `pages/debug/index` 已在验证通过后移除；
> 这些能力的逻辑由 `test/infrastructure.test.ts` 覆盖（34 项），深链解析与路由分发代码保留。

**权限预留**：`src/core/authz/app-access.ts` 只作用于「应用」tab 的菜单显示/隐藏，默认全放行；
`VITE_APP_ACCESS_ENABLED=false`（默认）时与未接入权限一致，待办/审批/我的不受影响。
后续开发完统一配置：打开开关从令牌 `apps` 声明生效，或服务端权限接口就绪后在登录后调
`setAppVisibility(fromAllowedCodes(codes))`；空/未下发列表按全放行处理，避免误隐藏。

## 6. 证书 SPKI 指纹生成（供证书锁定用）

```bash
openssl s_client -connect <host>:443 -servername <host> </dev/null 2>/dev/null \
  | openssl x509 -pubkey -noout \
  | openssl pkey -pubin -outform DER \
  | openssl dgst -sha256 -binary | openssl base64 -A
```

证书续期但密钥不变时指纹不变；留空 `VITE_CERT_PINS` 则不锁定（走系统信任链）。

## 7. 已知边界

- **证书锁定**：uni-app 的 `uni.request` 不暴露证书校验回调，SPKI Pinning 需原生插件
  （DCloud 插件市场 SSL 校验插件或自定义 UTS）；本期只提供配置解析与 `verifyPin()` 接入点，
  待引入插件时把实际证书指纹回调接入。H5 由浏览器信任链负责，无需也无法做 SPKI 锁定。
- **生物锁**：用 `uni.startSoterAuthentication`（App 端）；H5/模拟器无生物硬件时按配置放行。
- **令牌存储**：用 `uni.setStorageSync` 命名空间隔离；App 端系统级加密存储需原生插件，
  敏感场景后续可替换 `src/auth/token-store.ts` 实现（接口不变）。
- **推送/设备注册**待聚合厂商确定后再立契约；Web SSO 侧需透传 `client_type` 否则审计来源兜底为 web。
- iOS 签名主体与 Android 备案待确认后再打包发布，不影响本阶段开发。
