# v2.0.2：每次轮盘必须完整观看激励广告

本次仅在 `rocketdrama` 副本的奖励服务中，将 v2.0.1 免费轮盘改为「已有轮盘机会 + 本次完整激励广告授权」才能抽奖。复用现有 `complete_rewarded_ad` 和 `rewarded_ad_events`，没有增加 proof、SSV 或新的广告凭证系统。

## 业务规则

- 原有机会规则不变：当天签到增加 1 次，每完成 3 集当天有效观看增加 1 次；每日最多 5 次，签到不是观看机会的前置条件，不跨日累积机会。
- 新抽奖每次都必须有 `rv_lucky_wheel_spin` 的已完成激励广告事件，A/B/Organic 归因均不能替换成插屏。没有广告、广告不可用、关闭、跳过或只有展示遥测，都不能新抽奖。
- 不扣钱包余额、不收取赌注、不提供付费机会。基准奖励和概率完全沿用 053：50/100/200/300/500/1000 内部单位，概率 4000/3000/1800/800/300/100 基点。实际奖励继续使用现有六档阻尼、上限和本币换算。
- 激励广告完成只生成 `LUCKY_WHEEL_AUTH`，`gems_added=0`、`cash_added=0`；不调用轮盘随机抽取、不结算轮盘奖金，也不在这次授权中发皇冠等奖金。实际抽奖后才按原 `_credit_gems` 结算。
- 广告完成仍计入现有激励广告日频控和计数；没有改全局激励广告上限或原有皇冠进度统计。轮盘机会不是广告频控额度。

## 客户端调用契约

### 1. 获取状态

`POST /v2/lucky-wheel/status`，请求体 `{"user_id":"<当前用户>"}`。

必须带当前用户的现有签名会话 `Authorization: Bearer <session_token>`。即使全局 `require_user_session=false` 或客户端没有 `X-Rewards-Session: v1`，本接口仍强制校验会话。

`snapshot.lucky_wheel` 保留全部旧字段，并新增：

```json
{"requires_rewarded_ad": true}
```

`enabled` 同时要求原 `lucky_wheel_enabled=true` 和迁移 054 的 `lucky_wheel_rewarded_ad_required=true`。只有 053 的数据库显示禁用；每日旧回执数量仍可以展示。

### 2. 完整广告回调确认

客户端在开始这次轮盘流程时生成并持有一个稳定的 `reference_id` UUID，只在 SDK 的完整激励奖励回调后调用原接口：

```http
POST /v2/ads/rewarded/complete
Authorization: Bearer <当前用户的session_token>
Content-Type: application/json
```

```json
{
  "user_id": "<当前用户>",
  "ad_event_id": "<本次激励广告唯一事件ID，8至160字符>",
  "placement_id": "rv_lucky_wheel_spin",
  "target_id": "7a6f681d-3570-497a-ae1e-1e61b2ea2a01"
}
```

该 placement 强制用户会话；`target_id` 必须能解析为 UUID，并规范化为 `reference_id`。业务前置检查要求轮盘启用、054 已完成、有当前日机会、未超过每日 5 次，且该 UUID 尚未完成抽奖。重复同广告事件只有用户、placement、UUID、验证方式和零奖励授权载荷都一致，才能返回幂等授权回执；不能借用另一用户、另一逻辑广告位或另一目标的旧事件。

广告授权不预占机会。若多个广告在只有一个机会时先后确认，抽奖仍逐次重新检查机会；没有额外赠送机会。网络丢失时应重试同一 `ad_event_id`，不要为同一次广告产生多个事件。

### 3. 执行抽奖

```http
POST /v2/lucky-wheel/spin
Authorization: Bearer <当前用户的session_token>
Content-Type: application/json
```

```json
{
  "user_id": "<当前用户>",
  "reference_id": "7a6f681d-3570-497a-ae1e-1e61b2ea2a01",
  "ad_event_id": "<步骤2已成功确认的事件ID>"
}
```

三个字段全部必填。服务端新抽奖要求 `rewarded_ad_events` 同时匹配当前用户、`rv_lucky_wheel_spin`、相同 UUID 目标和 `LUCKY_WHEEL_AUTH` 零奖励载荷。正式模式只接受 `client_reward_callback`；只有 `allow_debug_ad_proof=true` 才额外接受 `debug_test_callback`。`interstitial_fallback`、`interstitial_incentive`、pending、skipped 和不存在的事件均被拒绝。

响应继续使用原 `snapshot` 和 `result` 字段；奖励字段、奖品索引及 `duplicate` 保持兼容。服务端在事务内先锁用户行，再锁广告事件，检查广告未被消费，使用原安全随机数抽奖、入账并写入轮盘回执。数据库全局 `UNIQUE(ad_event_id)` 是同广告最多一次的第二层防线。

## 重试与旧回执

`(user_id, reference_id)` 仍是跨业务日稳定的幂等键。已经存在的同用户 UUID 会直接返回原奖励回执并标记 `duplicate=true`，不再次抽奖、发奖或消耗当天机会。这一读取发生在新授权/启用检查之前，因此即使跨日、轮盘停用、阻尼或本币政策改变，也不会篡改原奖金额。

迁移前 `ad_event_id=NULL` 的历史回执同样可读，不为旧记录伪造或补写广告。API 的 `ad_event_id` 字段仍是必填格式字段，但读取已有回执不要求再看广告或验证新的授权；这只是读取，不是新抽奖。用另一广告事件重复已有 UUID 也仅返回旧回执，不消费该新事件。客户端应避免给已经完成的 UUID 再播放广告。

授权事件不新增跨日过期规则，但跨日执行新抽奖必须重新具备当前日机会。回执插入失败时，奖励事务回滚，已确认的广告授权仍可用于重试。

## 禁止替代和直接领取

`/v2/ads/rewarded/fallback-settlement` 与 `/v2/ads/interstitial/incentive-settlement` 对轮盘 placement 在读取旧 fallback 回执或写任何事件前直接拒绝。轮盘没有直发奖励的广告完成分支。只发一次 `/spin` 请求而没有对应的已确认激励广告账本记录，不会创建新授权或奖励；记录是否来自真实完整观看仍依赖下文的现有客户端回调信任模型。

## 错误码

| 代码 | 含义 |
|---|---|
| 1904 / HTTP 401 | 用户会话缺失、无效、过期或与 user_id 不匹配 |
| 2520 / HTTP 409 | 轮盘停用或新迁移尚未完成 |
| 2521 / HTTP 409 | 没有当前日轮盘机会 |
| 2522 / HTTP 429 | 当前日已抽满 5 次 |
| 2523 / HTTP 422 | reference_id / 广告目标不是有效 UUID |
| 2524 / HTTP 409 | 广告不存在、范围不匹配、验证方式/载荷非法，或试图使用插屏替代 |
| 2524 / HTTP 422 | 服务方法收到缺失/不合法长度的广告事件参数；HTTP缺必填字段由请求模型返回422 |
| 2525 / HTTP 409 | 广告已经被消费，或试图给已完成的 UUID 创建新的轮盘授权 |

## 数据库迁移

新增 `services/rewards/sql/054_v202_rewarded_lucky_wheel.sql` 并在标准 `app/migrations.py` 顺序追加 `054_v202_rewarded_lucky_wheel`，没有重写已提交的 `053_v201_lucky_wheel.sql`。

054 在事务中新增策略就绪标记、给 `lucky_wheel_spins` 增加可空 `ad_event_id TEXT`，加全局唯一约束和指向 `rewarded_ad_events(ad_event_id)` 的外键，同时更新 placement CHECK，保留全部 14 个原有激励广告位并追加轮盘广告位。新增约束具备重跑保护；旧记录不删除、不改奖励、不补虚假事件。标准迁移账本和已有会话级 advisory lock 继续防止启动时重复回放旧迁移。

数据库可空是旧记录兼容需要，服务端所有新抽奖都必须写非空且校验成功的事件。它不是允许新客户端免广告的入口。尚未执行054时，新代码关闭新抽奖和新授权，仍读取053已有回执；升级前没有053时，状态关闭且新抽奖失败关闭。

### 实际客户端与部署顺序

客户端轮盘入口和奖励路线按钮已改为「看广告，转一次」，七语言同步明确每次广告条件，取消旧“免费且不要求广告”提示。新客户端只在服务端明确返回 `requires_rewarded_ad=true` 且奖池合法时显示轮盘，连接旧免费后端时隐藏，不伪造本地资格或奖池。

开始广告前同步保存目标 UUID；只有 SDK 的完整奖励回调才进入通用广告结算。收到 `LUCKY_WHEEL_AUTH` 且事件匹配后，先同步保存轮盘专用授权，再清通用 VERIFIED 检查点，最后调用 `/spin` 并等待服务端落点。跳过、不可用、失败、拒绝广告同意均复位按钮且不调用新抽奖；不会自动拿插屏替代。超时保留 UUID 和广告事件，关闭弹窗或进程恢复后可继续同一请求，无需重复观看广告；后台重试只保存授权，不自动弹广告。相同 VERIFIED 请求的重试期间保持 processing，真正失败才复位。

物理广告单元复用现有 TopOn `rewardedPlacementId`，无需自行新增未知 unit ID。广告授权和真实现金奖励分两次服务端请求，客户端余额与动画只认 `/spin` 回执。原44dp钱包、安全区对齐和小屏长内容兜底保持。

由用户自行 push 后，在当前独立 `rocketfiredrama` 服务端拉取本分支，重新构建并启动已有 `rocketfiredrama-rewards` Compose 服务。API/Admin 的标准启动迁移会顺序执行053（若尚未执行）和054，检查健康状态及迁移账本中 `054_v202_rewarded_lucky_wheel` 后再测试新客户端。轮盘需同时满足原 `lucky_wheel_enabled` 和新就绪标记；不要新增或修改广告/API/签名密钥。用户自行 Debug 编译安装；本任务未执行上述部署或构建步骤。

部署应把054、后端代码和对应客户端作为同一次功能升级协调发布。不能在仍运行旧免费轮盘后端的同时启用新功能；旧代码本身不具备新广告校验。未在本次任务执行任何生产或本地数据库迁移。

## 信任与测试边界

**这是现有 clientcallback 信任模型，不是 SSV，也不是服务端独立验证实际完整观看。** `proof` 继续保持旧兼容参数，不新增签名验证。拥有有效用户会话的恶意修改客户端仍可能伪造完整奖励回调请求；本次提供的是已有回调账本中的范围隔离、授权前置和一次性消费，不宣称能识别这种伪造完整回调。广告 SDK 的完整奖励回调触发时机仍必须由客户端严格控制。

本地验证命令：

```powershell
python -B services/rewards/tests/test_lucky_wheel.py
```

测试执行生产源码AST中的纯函数、轮盘/激励广告完成/结算方法、会话中间件和标准迁移循环，替换数据库 I/O 与 HTTP Request/Response 为标准库替身。包含成功授权、无广告、伪事件、错用户/placement/UUID、debug开关、fallback/Organic拒绝、跳过/未确认、同广告跨UUID、重复、跨日旧NULL回执、机会/阻尼保持和模拟事务回滚；另外静态检查请求必填字段与SQL约束，并模拟053→054及重启跳过已应用迁移。

当前设备缺少 FastAPI、Pydantic、psycopg、httpx、pytest。因此这些测试**不证明**真实 HTTP 请求模型/中间件交互、PostgreSQL SQL执行/唯一约束/FK/并发锁行为、真实广告 SDK 完整回调、TopOn 投放收入或端到端变现。上线前应在隔离环境用真实依赖和专用测试数据库验证：053旧记录升级054、全量新库升级、约束冲突与并发抽奖、授权/回执事务失败重试、HTTP401/422和SDK跳过/完整回调链路。不要连接生产数据库或将密钥放入测试报告。

## 本轮整合验证与待验收（2026-12-01）

- 15个相关 Kotlin 主源码使用现有缓存真实依赖完成 CLI 子集类型检查，退出码0；仅既有系统栏弃用与 Callback 参数名警告。
- 引导/落点/签到布局及授权纯策略 JVM 测试：17项通过。
- 实际广告流程函数配合最小Android/SDK/API替身的离线回归：29项通过，含同一已验证目标重试保持busy、确认成功后才交付、配置失败复位等整合回归。此29项与上一组部分纯策略测试重叠，不合并成46个独立测试。
- 后端生产AST/内存I/O/会话与迁移模拟测试：42项通过。
- 36个引导/轮盘文案键 × 7语言，占位符、唯一键和引用检查通过。旧“免费转一次”和“不要求广告”提示移除。
- 广告版待处理UUID使用独立 `pending_rewarded:<用户>` 键，避免升级时将旧免费版待查UUID再次拿去播放广告；旧奖励仍由服务端余额和历史回执保存。新流程的目标、授权回执在断网/重启后继续复用。

尚未执行完整Gradle/APK构建、真机视觉或广告联调、真实FastAPI/Pydantic/PostgreSQL迁移与并发测试、服务器部署。检查通过不等于以上已验收。

服务器同步代码后可由用户在已有Compose目录运行（不是本任务已执行的命令）：

```bash
docker compose -p rocketfiredrama-rewards up -d --build rewards-api rewards-admin
docker compose -p rocketfiredrama-rewards ps
curl -fsS http://127.0.0.1:18100/health
curl -fsS http://127.0.0.1:18101/health
```

确认标准迁移日志/账本已含054，服务健康后，用户自行Debug编译安装客户端。真机重点：完整观看一次只增加一笔转盘奖励；跳过/失败不发奖且按钮恢复；Organic仍展示激励视频；广告完成后断网及杀进程可用原回执继续，不重看广告；每日上限和钱包金额/44dp对齐不回退。真实服务端防伪SSV仍未新增，见“信任与测试边界”。
