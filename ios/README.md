# NovelDrama iOS — 纯净短剧白包工程说明

- **分支**：`white-label/pure-drama-ios`
- **产品定位**：纯短剧流媒体 iOS 白包（**无广告 SDK、无激励/网赚/提现、无 Firebase、无 AppsFlyer、无 IDFA 追踪**）
- **Bundle ID**：`com.rocketfire.novdrama`
- **版本**：`1.0.0`（Build `1`）
- **最低系统**：`iOS 16.0+`（仅竖屏 Portrait，深色主题 Dark Mode）
- **开发主体**：`Joyelle Asia Limited` · 客服邮箱 `contact@joyelleasia.com`

---

## 一、目录结构

```text
ios/
├── Config/
│   ├── Base.xcconfig                  # 公共构建与法务 URL 配置（含 #include? "LocalSecrets.xcconfig"）
│   └── LocalSecrets.xcconfig.example  # iOS Dramaverse 凭证与签名 Team 模板
├── NovelDrama.xcodeproj/              # 可直接用 Xcode 打开编译的完整工程（含 Unit Test Target & Scheme）
├── NovelDrama/
│   ├── App/                           # NovelDramaApp 入口与 AppConfiguration
│   ├── Theme/                         # 暗底黑 + 荧光青柠配色体系与 Brand Logo
│   ├── Localization/                  # 7 语词典 + Dramaverse 内容语言映射（含法语兜底 en）
│   ├── Models/                        # Drama / Episode / Category / PlaybackAvailability / 41 地区常量
│   ├── Storage/                       # 本地收藏、播放进度与匿名 UID（UserDefaults）
│   ├── Services/                      # ShortDramaProviding 协议、DramaverseSDKProvider、内置预览源
│   ├── ViewModels/                    # AppViewModel（含前后台切换自动重检地域许可）
│   ├── Views/                         # Home / Theater / Rewards(Coming Soon) / Me / Player / Search / 法务 WebView
│   ├── Resources/Assets.xcassets/     # 1024x1024 无透明通道 AppIcon + AccentColor + LaunchBackground
│   ├── Info.plist                     # Dark UI、Portrait、ATS、ITSAppUsesNonExemptEncryption=NO
│   └── PrivacyInfo.xcprivacy          # Apple 隐私清单（NSPrivacyTracking=false）
├── NovelDramaTests/                   # XCTest 单元测试
├── Podfile                            # Volcengine/ByteDance CocoaPods 源模板
└── project.yml                        # XcodeGen 工程描述文件（如需扩展 target 可复用）
```

---

## 二、在 Mac / Xcode 上运行与预览（开箱即用）

1. 在 Mac 上拉取 `white-label/pure-drama-ios` 分支：
   ```bash
   git fetch origin
   git checkout white-label/pure-drama-ios
   ```
2. 直接双击打开 `ios/NovelDrama.xcodeproj`。
3. 选择任意 iPhone 模拟器，按 **`Cmd + R`** 运行（内置 curated 预览短剧目录，零外部依赖可直接验证全套 UI 与交互），或按 **`Cmd + U`** 运行 `NovelDramaTests` 单元测试。
4. 可在真机/模拟器 **「我的 → 设置」** 中打开 `Simulate Restricted Region (QA)` 开关（仅 Debug 构建可见），即时预览非授权地区的交互式剧情简介卡片与 41 个支持地区清单弹窗。

---

## 三、接入正式 iOS Dramaverse 短剧 SDK（上线提审步骤）

1. 向内容合作方单独申请 **iOS 端** 正式参数（不可混用 Android 的 `.lic` 证书）：
   - iOS `appId`、`vodAppId`、`securityKey`
   - 绑定 `com.rocketfire.novdrama` 的 iOS 播放授权文件（`.lic`）
   - iOS SDK 二进制包或 CocoaPods 仓库访问权限
2. 复制凭证模板并填入真实参数（`LocalSecrets.xcconfig` 已被 `.gitignore` 排除，切勿提交）：
   ```bash
   cp ios/Config/LocalSecrets.xcconfig.example ios/Config/LocalSecrets.xcconfig
   ```
3. 将 iOS `.lic` 文件拖入 Xcode 的 `NovelDrama` target Resources，或在 `Podfile` 取消对应 pod 注释后执行 `pod install`（之后改用 `NovelDrama.xcworkspace` 打开）；也可直接将官方 `.xcframework` 放入 `ios/Frameworks/` 并完成 `DramaverseSDKProvider.swift` 中的 `#if canImport(PSSDK)` / `#if canImport(PangrowthMiniStory)` 调用桥接。
4. 在 `LocalSecrets.xcconfig` 或 Xcode Signing & Capabilities 中配置 Apple Developer `DEVELOPMENT_TEAM`，执行 `Product -> Archive` 上传 TestFlight / App Store Connect。

---

## 四、App Store 提审注意事项

- 完整的商店文案、41 个授权分发国家/地区清单、App Store Privacy 隐私标签勾选指南与审核备注（App Review Notes）见：
  `../marketing/app-store/noveldrama-pure/APP_STORE_SUBMISSION_PACK.md`
