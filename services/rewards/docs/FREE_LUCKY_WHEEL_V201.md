# v2.0.1 免费轮盘后端合同

> **历史版本，已被替代。** 用户已要求每次轮盘必须关联完整激励广告。当前实现与部署以 [v2.0.2 激励广告轮盘合同](REWARDED_LUCKY_WHEEL_V202.md) 为准，需新增054迁移；下文的“无广告直接 spin”仅说明旧版设计，不是当前规则。053保持迁移历史，不作为回退免费入口的依据。

本功能是免费、无下注的日常奖励，不出售抽奖次数，不扣宝石或现金，不以广告回调、广告授权或付款作为 spin 前置条件。奖励只是现有钱包中的小额活动奖励，**不承诺提现、收益或中奖金额一定大于零**。提现仍完全适用既有档位、资格审核和支付账户要求。

## 客户端入口与发布顺序

奖励页「今日」新增三步赚取路线：签到/新手奖励、有效看剧/领取存钱罐、首提资格检查；下一步按钮依据当前服务端状态切换。剧场网格顶部新增奖励入口；首页与播放器现有存钱罐在不可领取时直接打开这份路线。欢迎奖励与新手奖励金额、有效观看时长、首提档位及资格进度都读取服务端，不在客户端推导奖励或提现金额。

幸运轮盘位于奖励页「今日」。仅在服务端返回完整有效的 `lucky_wheel` 配置时显示；旧后端没有这个字段时隐藏入口，不展示模拟奖池。先更新后端并完成053迁移，再同步客户端奖励状态或重启新Debug包，才能看到轮盘。轮盘界面显示本币金额、概率、免费次数、观看要求和提现免责声明；动画仅在收到服务端回执后落到指定奖项。请求UUID先持久化，超时、关闭弹窗或重启后复用同一UUID查询，不重复消费或重复记账。

本轮也修复播放器 `Rp0` 的文本垂直重力与44dp胶囊内部高度冲突；返回、钱包和额外现金使用同一真实安全区顶边与44dp高度，取消负向光学偏移。常驻钱包/品牌/额外现金提示的同类问题一并修复，并使用加权宽度与自动字号兜底长金额和葡语/印尼语标签。新增引导和轮盘文案包含七语言。

客户端12个新增或修改Kotlin主源码通过缓存依赖的CLI子集类型检查；6项纯JVM引导优先级、轮盘落点及既有签到布局测试通过，33个新增文案的七语言、占位符和引用检查通过。仍需用户Debug编译及真机验收；这些检查不是完整Gradle构建或设备视觉验证。

## 机会与当日进度

按服务端既有业务时区 `settings.timezone` 划分业务日，不接受客户端日期、观看集数或机会余额。当天 `checkins` 有记录增加 1 次；当天 `daily_counters.episode_count` 每满 3 集增加 1 次。合计最多每日 5 次，未用机会不跨日累积。

```text
今日获得机会 = min(5, (当日已签到 ? 1 : 0) + floor(当天有效观看集数 / 3))
可用机会 = max(0, 今日获得机会 - 今日成功抽取次数)
```

未签到也可以用观看机会抽取，`requires_checkin` 固定为 `false`。未签到观看 3 集有 1 次，观看 15 集可获得每日最多 5 次；已签到观看 12 集即可获得最多 5 次。到达当日获得机会的上限后 `episodes_to_next_spin = 0`；未到上限时是 `3 - (episode_count % 3)`，指再获得一张**观看机会**需要的集数，不会因为当前尚有未用机会而置零。

**现有代码的最小兼容性适配：**现金签到仍走现有 `rv_checkin_complete` 奖励流程，`POST /v2/checkins` 仍按原逻辑拒绝旧式直接领取，不改变签到奖金、连续签到或广告结算。轮盘只读取已存在的签到事实，不增加广告检查，也不要求签到后才能抽取。因此签到奖励流程可能涉及广告，但广告不是轮盘的通用前提；通过有效观看获得的轮盘机会不需要广告。若产品要求“无广告直接签到也赠 1 次”，需要另行定义免费签到与现有现金签到如何共存，不能在此合同中隐式改变旧奖金规则。

有效观看复用 `record_watch_event`：必须达到现有 `valid_watch_seconds`，且通过事件、剧集与既有奖励记录的去重检查，只有真正写入的有效观看才增加日计数。免费集和已解锁集均可计算；重播旧剧集或重复上报不额外产生机会。本功能不修改观看有效性和去重规则。

## 接口与鉴权

先复用 `POST /v2/bootstrap` 取得服务端签名 `session_token`。两个新接口均必须提供匹配请求 `user_id` 的 `Authorization: Bearer <session_token>`，即使现有 `REWARDS_REQUIRE_USER_SESSION` 为 false 或未发送 `X-Rewards-Session` 也必须验证。支持按现有协议附带 `X-Rewards-Session: v1`，但它不是新接口绕过鉴权的开关。既有接口的默认 session 设置和 bootstrap 豁免保留。

### `POST /v2/lucky-wheel/status`

请求：

```json
{"user_id":"example-user"}
```

返回既有 envelope：`{"code":0,"data":{"snapshot":<完整现有snapshot>}}`。bootstrap、观看奖励等现有 snapshot 也新增同样的 `lucky_wheel` 字段。

### snapshot 新字段：`lucky_wheel`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| enabled | bool | 数据库开关；缺少迁移字段时禁用 |
| spins_available | int | 今日剩余可用次数，0–5 |
| spins_used | int | 今日已成功抽取次数，0–5 |
| daily_limit | int | 固定 5 |
| episodes_per_spin | int | 固定 3 |
| episodes_to_next_spin | int | 距下张观看机会还差的有效观看集数，0–3 |
| requires_checkin | bool | 固定 false，观看机会独立可用 |
| prizes | array | 六个奖档，index 0–5，概率合计 10000 |

每个 `prizes` 元素严格输出 `index:int`、`label:string`、`reward_gems:int`、`reward_cash:string`、`probability_bps:int`。`reward_gems` 是按用户当前累计奖励量及六档阻尼、总上限计算的内部进度单位；`reward_cash` 是该单位经用户市场钱包策略换算、再按现有本币精度格式化的预览。预览会随其他奖励入账或运营策略变化，最终以 spin 回执为准。`label` 仅为本币小额奖励描述，不展示下注或提现承诺。

### `POST /v2/lucky-wheel/spin`

请求：

```json
{"user_id":"example-user","reference_id":"7a6f681d-3570-497a-ae1e-1e61b2ea2a01"}
```

`reference_id` 是客户端 UUID，由 schema 校验并在服务端规范化。客户端对同一次抽取的网络重试必须使用同一个 UUID；用户明确再次抽取时才创建新 UUID。

返回结构：

```text
{
  code: 0,
  data: {
    snapshot: <完整snapshot>,
    result: {
      action: "LUCKY_WHEEL",
      prize_index: int,
      gems_added: int,
      cash_added: string,
      duplicate: bool
    }
  }
}
```

`gems_added` 是实际应用阻尼后的内部奖励量，沿用现有兼容字段，**不是可消耗的下注宝石**；`cash_added` 是此次实际入账的本币显示字符串。重复响应保持同一奖项、同一奖励量和同一现金字符串，只将 `duplicate` 改为 `true`，并附当前业务日的最新 snapshot。零阻尼或累计奖励达到总上限时，成功抽取可以入账 0，仍消费 1 张免费机会，并保留幂等回执。

错误沿用 `ServiceError` 格式 `{"code":...,"msg":"..."}`：

| code | HTTP | 说明 |
| --- | --- | --- |
| 1904 | 401 | 缺少、过期、身份不匹配或无效用户 session |
| 2520 | 409 | 未迁移或轮盘已关闭 |
| 2521 | 409 | 当前没有免费机会 |
| 2522 | 429 | 每日 5 次已用完 |
| 2523 | 422 | 服务方法直接调用时 UUID 无效；HTTP schema 无效 UUID 返回 FastAPI 原有 422 验证错误 |

## 奖档、安全随机与成本

随机只在用户锁和额度检查之后调用服务器 `secrets.randbelow(10000)`。不使用客户端 seed、客户端选奖或普通伪随机；`[0,10000)` 全部票值按连续累计概率区间映射。

| index | 阻尼前内部单位 | probability_bps | 概率 |
| --- | ---: | ---: | ---: |
| 0 | 50 | 4000 | 40% |
| 1 | 100 | 3000 | 30% |
| 2 | 200 | 1800 | 18% |
| 3 | 300 | 800 | 8% |
| 4 | 500 | 300 | 3% |
| 5 | 1000 | 100 | 1% |

阻尼前每次期望为 135 内部单位。以现有 10000 单位 = US$1 的参考关系计算，期望约 US$0.0135/次、每日 5 次期望约 US$0.0675；每日最大约 US$0.50。实际入账仍使用数据库中的市场费率、阻尼和总上限，这些参考数值不是固定承诺。奖档和概率目前固定在代码中，只有启停开关在数据库中，避免误配置为付费抽奖或大额奖金。

## 事务、幂等与数据库

- 复用 `_transaction`，先锁 `users WHERE user_id = ... FOR UPDATE`，再检查 `(user_id, reference_id)` 回执和今日成功次数。同用户并发请求串行决策；不同用户的相同 UUID 不冲突。
- `lucky_wheel_spins` 主键为 `(user_id, reference_id)`，UUID 在用户范围内跨日唯一。另以 `(user_id, business_date, spin_number)` 唯一和 `spin_number BETWEEN 1 AND 5` 形成数据库层每日最大 5 次的第二道防线。
- `_credit_gems`、奖励账本和轮盘回执均在同一个事务中；任一步失败整个事务回滚，不消费机会、不留下半笔入账。
- 原 `_credit_gems` 六档算法提取为纯函数 `damped_reward_gems`，用于原奖励源以及轮盘预览/结算。轮盘锁内读取市场钱包策略，并传入 `_credit_gems`，避免同次结算重新读取费率导致回执与入账不一致。
- 账本沿用已部署 046 的用户级 `(user_id, reference_type, reference_id)` 唯一约束；轮盘用 `entry_type=LUCKY_WHEEL`、`reference_type=lucky_wheel`。
- 旧用户无需批量初始化或资产回写，已有今日签到和有效观看自动计入，历史日不会补机会。迁移只增加启用列与回执表，不改用户资产、提现规则或签到奖金。
- 停用后仍可用旧 UUID 读取历史回执；不会再次抽奖或入账。必须保留回执以维持跨日幂等，不应单独清理回执而保留其账本。

## 部署步骤（未在本次任务执行）

1. 先在预发布 PostgreSQL 上确认既有迁移已到 `052_v200_withdrawal_tiers`，尤其包含 046 用户级账本唯一约束；备份数据库并按正常发布流程部署这次后端代码与 `sql/053_v201_lucky_wheel.sql`。原 Dockerfile 已 `COPY sql ./sql`，无需修改镜像定义。
2. API 入口 `app.api_main:app` 通过 `app.main` 启动。053 已注册到 `app/migrations.py` 的标准迁移序列。`APPLY_RUNTIME_MIGRATIONS=true` 时，在原 advisory session lock 保护下按 002–053 的顺序迁移；没有独立的重复迁移入口。SQL 自带事务及 `schema_migrations` 完成标记，可重复执行，不会覆盖已关闭的轮盘开关。
3. 更新后的 `apply_runtime_migrations()` 运维脚本也会包含 053。若生产关闭自动迁移，使用既有安全 PostgreSQL 连接方式，在同一数据库 session 中获取 `joyedrama_rewards_runtime_migrations` advisory lock，执行 053 文件并释放锁，随后重启更新的 API。不要把数据库口令写入命令、日志或本文。
4. 保留现有 `SESSION_SIGNING_SECRET` 配置。依次验证 bootstrap 获取会话；新接口无 token 或错用户为 401；未签到有效观看 3 集即可 spin；同 UUID 连续请求只入账一次；不同 UUID 并发最多 5 次；跨日原 UUID 返回同回执；签到带来 1 次但最多仍为 5；零阻尼时回执为零且不扣资产。
5. 在预发布运行真实 HTTP/Pydantic 验证、SQL 迁移重放，以及 PostgreSQL 多连接并发、回滚和跨业务日测试，再逐步发布。不要把本次内存单测当作真实数据库并发证明。

运行本次轻量测试（工作目录为仓库根目录）：

```powershell
python -B services/rewards/tests/test_lucky_wheel.py
```

无需安装第三方依赖、读取配置或连接数据库。测试从生产文件 AST 提取实际函数及中间件，纯规则、赔率和票映射直接执行；事务与接口调度测试仅替换数据库/HTTP I/O。

## 回滚与风险

紧急停用可在授权运维 SQL session 中执行 `UPDATE reward_policy SET lucky_wheel_enabled = FALSE WHERE id = 1;`；保留表、回执和账本。回滚应用代码不需要删列或删表。客户端应依据 `enabled` 隐藏或禁用入口。

本功能继承现有匿名账号、观看事件信任与签到奖励流程；服务器有效观看验证不是完整反作弊证明。大规模多账号、伪造合法观看回调仍需现有风控约束。用户行锁在 status/spin 完整 snapshot 期间持有，需观察请求延迟。现有广告结算部分先锁日计数再锁用户，与观看路径的锁顺序不同；本次未改该老流程，预发布应包含广告/观看/spin 混合并发，观察已有死锁重试或异常行为。所有奖励仍使用原金额格式化规则，极小的 micros 奖励可能显示为 0 或发生现有半入舍入；最终账本 micros 是审计依据。

当前 Windows 缺少 FastAPI/Pydantic/psycopg/httpx/pytest/geoip2，因此后端21项测试使用生产AST与内存I/O替代，未运行真实 HTTP、第三方 schema 导入或 PostgreSQL 测试。5个Python文件语法及标准053迁移注册检查通过。未运行生产迁移、服务器部署、Gradle、APK或push；代码仅作本地提交。
