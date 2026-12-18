# NovelDrama — Apple App Store 纯净白包上架资料

- **应用名称 (App Name)**：`NovelDrama - Short Dramas`
- **Bundle ID**：`com.rocketfire.novdrama`
- **当前版本**：`1.0.0`（Build `1`）
- **分支**：`white-label/pure-drama-ios`
- **产品形态**：纯短剧流媒体 iOS 应用（**无第三方广告、无应用内购、无网赚/提现、无 IDFA 追踪**；底部「奖励」Tab 为纯净“即将上线 Coming Soon”占位页）
- **主体与法务页面**：
  - 开发者名称：**Joyelle Asia Limited**
  - 技术支持网址 (Support URL)：`https://www.joyelleasia.com`
  - 联系邮箱：`contact@joyelleasia.com`
  - 隐私政策网址 (Privacy Policy URL)：`https://www.joyelleasia.com/noveldrama/privacy-policy.html`
  - 使用条款 (Terms of Use URL)：`https://www.joyelleasia.com/noveldrama/terms-of-use.html`

---

## 一、App Store Connect 商店文案（英文主语言 `en-US`）

- **Name（≤ 30 字符）**：
  ```text
  NovelDrama - Short Dramas
  ```
- **Subtitle（≤ 30 字符，当前 27 字符）**：
  ```text
  HD Bite-Sized Mini-Series
  ```
- **Promotional Text（≤ 170 字符，当前 147 字符）**：
  ```text
  Watch fast-paced HD vertical short dramas anytime—romance, CEO love, and thrilling comebacks ready in minutes with zero login or sign-up required.
  ```
- **Keywords（≤ 100 字符，当前 94 字符）**：
  ```text
  short drama,mini series,vertical video,romance,ceo,revenge,thriller,binge watch,asian drama
  ```
- **Description（≤ 4000 字符）**：
  ```text
  Dive into bite-sized, binge-worthy vertical dramas designed for your iPhone. NovelDrama brings you fast-paced episodes packed with twists, romance, and unforgettable cliffhangers—ready to watch wherever you have a spare minute.

  WHY YOU'LL LOVE NOVELDRAMA
  • Instant Vertical Feed: Open the app and swipe straight into trending mini-series with smooth full-screen portrait playback.
  • Rich Genres for Every Mood: Explore CEO Romance, Sweet Love, Revenge & Comeback, Historical Mystery, Urban Thriller, Time Travel, and more.
  • Smooth HD Streaming: Switch between HD and Data Saver quality, adjust playback speed (0.75x–2.0x), and jump cleanly across every episode in one tap.
  • Smart Search & Curated Theater: Browse categories or search by title and genre in seconds.
  • Personal Library: Keep track of your Continue Watching progress and save favorite series in one place—no account sign-up required.
  • Multilingual Interface: Switch effortlessly across English, Español, Português, Français, Bahasa Indonesia, 简体中文, and 繁體中文.

  Start watching your next favorite story in seconds with NovelDrama.
  ```
- **Copyright**：
  ```text
  © 2026 Joyelle Asia Limited
  ```
- **Primary Category**：`Entertainment`（次级类别可选 `Photo & Video`）
- **Age Rating**：`12+`（Mild/Infrequent Mature/Suggestive Themes 建议选 Mild，无赌博、无真实金钱激励、无用户生成内容 UGC）

---

## 二、App Store Connect 隐私标签（App Privacy / Nutrition Labels）

工程内已附带对应 [PrivacyInfo.xcprivacy](file:///D:/work/NovelDrama/pure-drama-ios/ios/NovelDrama/PrivacyInfo.xcprivacy)（`NSPrivacyTracking = false`，无 `NSUserTrackingUsageDescription`）。

在 App Store Connect → **App Privacy** 中按以下结构勾选：
- **Do you or your third-party partners collect data from this app?** → **Yes**
- **Are you collecting data that is linked to the user?** → **No**（不提供账号登录，无邮箱/手机绑定）
- **Do you use data for tracking purposes?** → **No**（无 ATT / IDFA / 广告归因 SDK）
- **仅勾选以下 3 项（全部选 `Data Not Linked to You`，用途全选 `App Functionality`）**：
  1. **Identifiers → Device ID**（匿名本地安装 UUID 与短剧内容授权标识）
  2. **Usage Data → Product Interaction**（目录加载、分类筛选及分集播放状态）
  3. **Diagnostics → Crash Data / Performance Data**（基础播放诊断与稳定性）

---

## 三、App Store 定价与国家/地区勾选清单（仅勾选以下 41 个已授权地区）

> ⚠️ **关键合规提示**：受短剧内容版权地域许可限制，视频播放仅对以下 **41 个国家/地区**开放（**务必取消勾选 美国 United States、印度 India、加拿大 Canada、英国及欧盟绝大部分国家、中国大陆及港澳**）：

| 区域 | 需在 App Store Connect「Pricing and Availability」勾选的国家 / 地区 | 数量 |
|---|---|---|
| **亞太地區** | Taiwan (台灣)、Thailand (泰國)、Vietnam (越南)、Malaysia (馬來西亞)、Indonesia (印尼)、Philippines (菲律賓)、Singapore (新加坡)、Cambodia (柬埔寨)、Japan (日本)、South Korea (南韓)、Australia (澳洲)、New Zealand (紐西蘭) | 12 |
| **拉丁美洲** | Brazil (巴西)、Argentina (阿根廷)、Chile (智利)、Colombia (哥倫比亞)、Ecuador (厄瓜多)、Peru (秘魯)、Uruguay (烏拉圭)、Mexico (墨西哥) | 8 |
| **中東與中南亞** | Saudi Arabia (沙烏地阿拉伯)、United Arab Emirates (阿聯酋)、Turkey (土耳其)、Kazakhstan (哈薩克)、Pakistan (巴基斯坦)、Kuwait (科威特)、Iraq (伊拉克)、Qatar (卡達)、Jordan (約旦)、Oman (阿曼)、Bahrain (巴林)、Lebanon (黎巴嫩)、Sri Lanka (斯里蘭卡) | 13 |
| **東歐與高加索** | Azerbaijan (亞塞拜然)、Belarus (白俄羅斯，若商店不可選則跳過)、Ukraine (烏克蘭) | 3 |
| **非洲** | Egypt (埃及)、South Africa (南非)、Morocco (摩洛哥)、Kenya (肯亞)、Algeria (阿爾及利亞) | 5 |

---

## 四、App Store 审核备注（App Review Notes — 直接复制）

```text
Hello App Store Review Team,

NovelDrama (com.rocketfire.novdrama) is a pure short-drama video streaming app.
- No account registration or sign-in is required; browsing, search, favorites, and library features work immediately upon launch.
- This version contains NO third-party advertising SDKs, NO in-app purchases, and NO cash/reward withdrawal mechanics.
- The "Rewards" tab is intentionally a static "Coming Soon" informational placeholder with a button returning to the Drama Theater.

IMPORTANT NOTE ON REGIONAL CONTENT LICENSING:
- Due to content licensing agreements with our short-drama provider, live video streaming is licensed ONLY in the 41 authorized countries/regions selected in App Store Connect Pricing and Availability (including Singapore, Japan, South Korea, Taiwan, Thailand, Indonesia, Malaysia, Philippines, Vietnam, Australia, New Zealand, Brazil, Mexico, Saudi Arabia, UAE, Turkey, and South Africa). Streaming is NOT licensed in the United States, India, Canada, or the EU/UK.
- When accessed from an unlicensed region, the app intentionally displays a regional licensing notice banner and opens an interactive Drama Preview sheet (showing synopsis, episode count, a working Favorites toggle, and the full list of 41 supported regions) instead of an error screen.
- To verify full vertical streaming in production, please test from a supported region (e.g., Singapore or Japan).

Export Compliance: ITSAppUsesNonExemptEncryption is set to NO (standard HTTPS/TLS only).

Thank you for your review!
```

---

## 五、上架前截图与最终打包自检

1. [ ] 准备 iPhone 6.7" (`1290×2796`) / 6.5" (`1284×2778`) 与 5.5" (`1242×2208`) 竖屏真机/模拟器截图（可直接对应 Android 5 屏结构：首页、剧场、高清播放与选集、搜索、我的）。
2. [ ] 确认已接入 iOS 端 Dramaverse SDK 与 iOS 专属 `.lic` 证书（并已验证 `Info.plist` 中无占位空串）。
3. [ ] 在 Xcode 中运行 `Cmd + U` 确认 `NovelDramaTests` 全部通过，然后 `Product -> Archive` 上传 App Store Connect。
