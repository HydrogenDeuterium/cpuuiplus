# AE2 合成处理器 UI+ / cpuuiplus

给 AE2 合成 CPU 状态界面加**阻塞提示、智能排序、搜索过滤**的附属模组。
不改变合成逻辑，不往服务器写数据以外的内容，服务器端可选。

- Minecraft 1.20.1 / Forge 47.x
- 依赖 AE2 `15.4.x`（在 15.4.10 上开发与验证）

界面增强本身是纯客户端；「阻塞提示」由服务端只读计算后通过 AE2 的 `@GuiSync` 同步。
客户端进没有装本模组的服务器时，不追加行内阻塞提示，行内容保持 AE2 原样（排序、搜索等本地增强仍可用）。

## 功能

| 功能 | 说明 |
|---|---|
| 行级阻塞提示（服务端） | 只对「计划合成」行（`pending>0` 且 `active==0`）显示真正堵住当前行为的阻碍：`缺料 · N 种` / `无供应器` / `供应器锁定` / `供应器待推料` / `容器不接收`。正常状态（执行中、等待派工、等待上游、上游待派工、可派工）不显示 chip；服务端没装则整行不追加内容 |
| 缺料明细 | 只对 `缺料` chip 的 tooltip：逐项列出 `物品名 需要 X · 库存 Y · 在途 Z（缺 D）`，最多 4 行、超出用 `…`；仍在途的部分标金色，真正没有在途的部分标红色，不再列出已经够用的输入 |
| 并行满载提示（CPU 级） | 当存在排队中的就绪任务、而并行名额已用满（`usedOps` 总量 ≥ `coProcessors+1`）时，标题追加 `· 并行满载`，悬停显示排队行数。只是排队提示，不是故障 |
| 成品存不下 | 不在行内重复：AE2 标题本身已用红字显示 `Can't store items`，本模组不再加 chip |
| 物料的用途（计划预览） | 合成计划预览里每一行 tooltip 都追加「用于 目标 ×数量」：服务端用完整计划（`patternTimes`）找出消耗该物料的配方，按需求总量降序最多 3 个；需要服务端装本 mod（单人默认满足） |
| 智能排序（SMART） | 执行中 > 等待派工 > 其他；同级按 active / pending 数量降序，最后按 serial 稳定排序。整条比较链单调，不会触发 `Comparison method violates its general contract` |
| 层序排序（LAYER） | 按合成依赖分层：最终产物（无人消耗）在前，然后直接原料、再下一层……同层再按 SMART 次序；只影响显示 |
| 搜索过滤 | CPU 界面下方搜索框，按物品显示名或注册名过滤，空格分词表示 AND |
| 拼音搜索（可选） | 装了 [Just Enough Characters](https://github.com/Towdium/JustEnoughCharacters) 时，搜索框直接支持全拼/首字母/混合输入，并沿用 JECh 的模糊音等设置；没装时退回普通包含匹配 |
| `@modid` 语法 | `@gtceu 铂` → 只看 GTCEu 的物品再叠关键词；`@minecraft` 同理 |
| 排序切换 | 搜索框右侧按钮在「智能 / 层序 / 原版」之间循环切换，原版模式交给 AE2 自己排序 |
| 计数 | 右侧显示 `可见/总数` |
| 中英双语 | `assets/cpuuiplus/lang/en_us.json`、`zh_cn.json` |

### 操作

- 打开任意合成 CPU 状态界面，面板下方会出现搜索框与排序按钮
- `Ctrl+F` 聚焦搜索框
- 聚焦时：`Esc` 先清空再失焦，`Enter` 失焦，点击搜索框外失焦
- 过滤/排序立即生效；关闭界面不保留搜索词

### 合成计划预览

下单前弹出的合成计划预览（`CraftConfirmScreen`）下方同样有搜索框：

- 搜索语法与 CPU 界面一致（空格 AND、`@modid`、`Ctrl+F`、`Esc`/`Enter`）。
- 「全部 / 只看缺料」按钮切换：只看缺料时按缺口数量从大到小排，缺什么料一目了然。
- 「排序：默认 / 层序」按钮：层序把最终产物排最前，再按依赖逐层往下（同一层按缺口降序）。
- 右侧计数 `缺料 N · 可见/总数`：N 是本次计划里缺料的**物品种类数**（不是数量）。
- 每一行的 tooltip 在 AE2 原有「已有 / 合成 / 缺料」明细后追加「用于 目标 ×数量」：
  服务端用完整计划的 `patternTimes` 找出消耗该物料的配方，按需求总量降序最多 3 个。
  该数据依赖服务端装本 mod（单人/集成服务器默认满足），纯客户端时只是不显示这一行。
- 只改变显示，**不影响下单**：开始合成时服务端用的仍是完整计划。

### 配置

`config/cpuuiplus-client.toml`

| 键 | 默认 | 作用 |
|---|---|---|
| `enabled` | true | 总开关（关掉后 mixin 不改动状态） |
| `defaultSortMode` | SMART | 每次打开界面时的初始排序 |
| `showStatusChips` | true | 是否显示阻塞 chip、原因 tooltip 与「并行满载」标题提示 |
| `searchEnabled` | true | 是否显示搜索框 |
| `planSearchEnabled` | true | 是否在合成计划预览界面显示搜索框与「只看缺料」筛选 |
| `jecharactersPinyin` | true | 装了 JECh 时是否启用拼音匹配；没有 JECh 时该项无效 |

`config/cpuuiplus-common.toml`（COMMON，专用服务器也生效）

| 键 | 默认 | 作用 |
|---|---|---|
| `serverDiagnosis` | true | 是否在服务端计算每行卡住原因并同步给界面 |
| `diagnosisIntervalTicks` | 5 | 同一 CPU 两次扫描的最小间隔（1–40 tick），调大更省性能 |
| `debugLogging` | false | 在 `[logging]` 段；把诊断写入 `latest.log`（`[cpuuiplus]` 前缀），客户端与专用服务器都可开关 |

## 与其他 mod 的关系

| Mod | 关系 | 说明 |
|---|---|---|
| AE2 `15.4.x` | 必需 | mixin 目标为 `CraftingCPUScreen` / `CraftingStatusTableRenderer` / `CraftingCPUMenu` / `CraftConfirmScreen` / `CraftConfirmMenu` / `CraftConfirmTableRenderer` / `AEBaseScreen`（标题访问器）与 `PatternProviderLogic`（只观察 `pushPattern` 的返回值），不替换任何 AE2 类；`mods.toml` 锁 `[15.4.0,15.5.0)` |
| ExtendedAE Plus（EAEP） | 兼容 | 智能翻倍样板是 `ScaledProcessingPattern`，其 `IInput.getMultiplier()` 已含翻倍倍率，诊断直接按该值判断需求；EAEP 对 `CraftingService.getProviders` 的解包不影响我们遍历 providers |
| GTL（gtlcore） | 兼容 | ME 样板缓冲仓 / ME 合成 IO 会一次抽完整批（GTL 用 mixin 替换了 `executeCrafting`）；诊断按 `TaskProgress.value` 估算整批需求，`MEPatternBufferPartMachine` 的 `isBusy()` 也照常检查。GTL 的 ME 分子装配室 IO 部件（`IMECraftIOPart`）只收物品产物：配方产物不是物品时，AE2 实际派发会失败，观察到的失败会显示 `容器不接收`；两个可选 GTL mixin 用 `require = 0`，GTL 签名变化时只降级为不提示，不阻断启动 |
| Just Enough Characters | 可选 | 拼音匹配的软依赖（反射调用 `Match.contains`），只编译期引用、不打包；未安装时退回普通包含匹配 |
| AE2 Crafting Time（ae2ct） | 兼容 | 它负责 ETA / `DELAYED`，我们负责逐行原因与搜索排序，互不改对方逻辑；同装时 chip 仍附加在描述行末尾 |
| AdvancedAE | 兼容 | 装了 EAEP 时缩放样板可能是 `ScaledProcessingPatternAdv`，我们只依赖 `IPatternDetails` 接口 |
| EMI / JEI | 无关 | 搜索只作用于 CPU 状态表与计划预览，不接管物品面板或终端搜索 |
| AE2 UEL Modern | 不兼容 | 它是整包替换 AE2，本 mod 的 mixin 目标不存在或签名不同，不要同装 |
| NeoECO | 功能重叠 | 它自带 CPU 状态页（分页、排序、搜索、定位机器），与本 mod 目标重合，建议二选一 |
| 旧原型 `aecpuinspector` | 冲突 | 注入同一个 CPU 界面会重复追加 chip，需禁用（可改名 `.disabled`） |

AE2 只验证到 15.4.10：其他 15.x 补丁若改了上述类的私有字段或方法名，诊断会降级，
但 `defaultRequire: 1` 的 mixin 可能直接启动失败。升级 AE2 前先核对注入点签名。

## 审阅约定

- [审阅约定](docs/REVIEW.md)：审阅前必读的约定、已确定的设计边界与避免重复提出的清单。
- 问题台账 `docs/ISSUES.md` 目前只保存在维护者本地（已加入 `.gitignore`），待功能稳定后再迁移到 GitHub Issues；启用 GitHub Issues 本身也列为台账中的 `pending` 项。

## 构建

需要 JDK 17 与 Gradle 8.14（本机路径见 `gradle.properties` 的
`org.gradle.java.installations.paths`；换机器时改这一行或删掉交给 Gradle 自动探测）。

```powershell
$env:JAVA_HOME = 'C:\Program Files\Microsoft\jdk-21.0.8.9-hotspot'
& 'C:\Users\Deu\.gradle\wrapper\dists\gradle-8.14-bin\38aieal9i53h9rfe7vjup95b9\gradle-8.14\bin\gradle.bat' --offline -p projects/cpuuiplus build
```

产物：`build/libs/cpuuiplus-0.8.7.jar`。`build` 结束后 `verifyMixins` 会校验 `cpuuiplus.mixins.json` 里列出的每个类都存在于 jar 中（防止 0.6.0/0.6.1 那种启动崩溃）。
`build` 成功后还会自动执行 `installToGame`：把新 jar 复制到本机游戏实例的 `mods/`，并删除其中旧的 `cpuuiplus-*.jar`，因此构建完直接开游戏就是新版本。游戏路径写在本机 `local.properties` 的 `gameModsDir=...`（已被 `.gitignore` 忽略），也可用 `-PgameModsDir=...` 或环境变量 `CPUUIPLUS_GAME_MODS_DIR` 临时覆盖；未配置时只跳过安装并打印提示，不影响构建。

构建前把以下两个编译期依赖放进 `libs/`（**不入库**，已在 `.gitignore` 中忽略）：
- `libs/appliedenergistics2-forge-15.4.10.jar`（AE2，`compileOnly`，不打进产物）
- `libs/jecharacters-1.20.1-forge-4.6.12.jar`（JECh，`compileOnly`，运行时通过反射软依赖，未安装时自动失效）

> 注意：Gradle 需要写 `~/.gradle`，在 DSH 的 `workspace-write` 沙箱下会报
> `Could not initialize native services`，构建请用 `danger-full-access`。

## 实现要点

- 七个 mixin（六个功能注入 + 一个访问器）：
  - `CraftingCPUScreenMixin` 挂在 `postUpdate(CraftingStatus)` 的 HEAD/TAIL：
    HEAD 把过滤视图还原成 `fullStatus`，保证 AE2 的增量合并基于全量；
    TAIL 保存全量、构建过滤视图、再把 `status` 换成视图。另在 `updateBeforeRender` 里
    `@Redirect` 标题设置，在并行满载时追加 `· 并行满载`，并对 `drawFG` 的标题绘制
    `@Inject` 处理后缀悬停提示；后缀位置按标题起始点与字体宽度计算。
  - `AEBaseScreenAccessor` 是 `AEBaseScreen.setTextContent` 的 `@Invoker`，供标题 `@Redirect` 调用原方法。
  - `CraftingStatusTableRendererMixin` 在 `getEntryDescription` / `getEntryTooltip`
    的 RETURN 仅给计划行追加阻塞 chip 与原因 tooltip（`cancellable = true`）。
  - `CraftingCPUMenuMixin` 在服务端 `broadcastChanges` 的 HEAD 计算逐行原因与 CPU 并行负载，写进
    `@Unique @GuiSync(2) String`，借 AE2 自己的字段同步下发；按 tick 节流，只在内容变化时赋值。
  - `CraftConfirmScreenMixin` 把 `drawFG` / `updateBeforeRender` 里对 `menu.getPlan()` 的调用
    `@Redirect` 成过滤后的 `CraftingPlanSummary`（按 plan 实例 + 过滤版本缓存），同时负责滚动条归零；
    `menu` 本身的计划不动，所以「开始合成」提交的仍是全量计划。
  - `CraftConfirmMenuMixin` 在服务端 `broadcastChanges` 的 RETURN 用完整 `ICraftingPlan`
    计算「每个物料被计划里的哪些配方消耗」，写进 `@Unique @GuiSync(20) String`（只按 plan 实例算一次）。
  - `CraftConfirmTableRendererMixin` 在预览表 `getEntryTooltip` 的 RETURN 给每一行追加用途行（有消费者时）。
- 诊断负载：`DiagCodec` v3 用 `FriendlyByteBuf` 序列化（`AEKey.writeKey`，键不会撞名）后 deflate +
  base64；布局为版本号 + 行数 + 每行（编码、层、状态、缺料明细、缺失标记、真实缺失种类数）+ CPU 负载（预算/已用/就绪行数）。
  原始字节预算 48000，编码后字符上限 30000（AE2 的 `@GuiSync` 字符串上限 32767），
  超限时按条目折半截断，版本不符或解码失败一律当作「没有诊断」。
- 计划预览的用途：`DiagCodec.encodeUsageOnly` 单独编码（每个物料 key → 最多 3 个 `目标配方 + 需求总量`，按总量降序），只覆盖计划行里出现过的 key（`missingItems ∪ usedItems ∪ emittedItems ∪ 所有 pattern 输出`，所以「本计划合成后再消耗」的中间产物也能归因），避免标签类输入把负载灌满；走 `CraftConfirmMenu` 自己的 `@GuiSync(20)` 字段，与 CPU 诊断负载互不复用。
- 服务端只读：反射读 `CraftingCpuLogic.job`、`ExecutingCraftingJob.tasks/waitingFor` 与
  `CraftingCpuLogic.usedOps`，不改任何合成状态；`PatternProviderPushMixin` / GTL 可选 mixin 只在 AE2 调用 `pushPattern` 后记录它返回的布尔值，不阻止、不伪造派发；任何异常只记一次并当作「没有诊断」，不显示行内提示。
- 并行负载：`usedOps` 是 AE2 正在占用的并行名额，预算 = `coProcessors + 1`；只有
  「存在就绪排队任务且名额用满」才提示「并行满载」，避免和普通的等待原料混在一起。
- 翻倍供应适配：AE2 的 `IInput.getMultiplier()` 本身已经包含 EAEP 智能翻倍的倍率，不需要额外乘；
  GTL 的 ME 样板缓冲仓 / ME 合成 IO 会按任务剩余批次一次抽取/推送（`TaskProgress.value`），
  诊断对这类供应器按「输入 × 剩余批次」计算需求，否则会把整批需求低估成单批而误报「可派工」；
  供应器类型判断用 `ClassValue` 按类缓存，扫描路径不再重复递归反射。
- UI 用 Forge `ScreenEvent` 驱动（Init/Render/Mouse/Key/Char），`EditBox` 只作为状态对象，
  不注册成 widget，避免与 AE2 自己的控件生命周期打架。
- 排序使用单一全序比较器（不依赖上一帧 rank，无迟滞），从根上规避 TimSort 契约问题。
- 层序：服务端 `CpuDiagnosisService.computeLayers` 用本 job 的 `tasks` 构图（输入候选 key → 消费它的 task 输出），
  `layer(output) = 0` 或 `1 + max(consumer layer)`，递归防环、深度上限 64，随 `DiagEntry` 用 varint 同步；
  计划预览没有服务端层数据，改由客户端用「物料 → 消费方」表递归计算，表里没有的行按 0 处理。

## 已知限制

- chip 是描述行第 4 行，22px 行高已经接近上限；再加行会溢出，需要改成图标列。
- 过滤后 `status` 条目数变少，AE2 的「取消合成」按钮按可见条目数决定是否可用——全过滤掉时按钮会变灰，这是 AE2 自身逻辑。
- 原版模式不重排（保留服务器下发的顺序）。
- 拼音搜索依赖 Just Enough Characters：未安装时只有原名/id 包含匹配；JECh 大版本升级若改动
  `me.towdium.jecharacters.utils.Match` 的签名，拼音会静默失效（不会崩），需要跟着更新。
- mixin 绑定 AE2 15.4.10 的具体类/方法签名；升级后若签名变化，`defaultRequire: 1` 会启动失败，需按「实现要点」的注入点逐个核对。
- 服务端诊断是启发式：AE2 没有派工队列，同产物多样板时只能按第一个样板归因；已经开始加工、正在等待上游或排队等待上游派工的行不显示 chip（它们是正常进度，不是阻塞）。
- `容器不接收` 是一个合并后的阻塞原因，不在界面上细分「只收物品 / 只收流体 / 啥都不收 / 被过滤 / 容量已满」——现场看容器就能判断，再分类只会增加噪声。诊断不再复制 AE2 的容器模拟逻辑：`PatternProviderPushMixin` 与 GTL 的两个 `@Pseudo` mixin 记录 AE2 实际 `pushPattern` 调用的返回值，服务端只把最近至少两个扫描周期内真实发生过的失败当作「容器不接收」（窗口随 `diagnosisIntervalTicks` 变化）；成功会清除记录，过期的失败在读取时清理。未安装 GTL、GTL 类改名或其他模组自有的供应器不会导致误报，只会漏掉那类拒绝原因（保守地不提示）。
- 行级提示只覆盖当前能派工的计划行（`active==0` 且 `pending>0`）。`缺料 · N 种` 的 N 只统计真正缺的输入（无库存、无在途、同 job 也没有生产任务）；tooltip 还会列出同一行里仍有在途/上游缺口的输入（金色），最多 4 行、超出显示 `…`；每条需求最多上报 8 个输入，超出的不进 tooltip（N 仍按全部输入统计）。
- 翻倍需求同样是启发式：同一产物既有普通供应器又有 GTL 批次供应器时，按「存在批次供应器即按整批需求」估算；
  `TaskProgress.value` 走反射，字段改名会退回按单批计算（不会崩，但可能误报可派工）。
- 层序也是启发式：依赖图按本 CPU job 的 `tasks` 主产物归因；服务端没装本 mod 时 CPU 表的层序退化为原序
  （所有行 layer 未知），计划预览的层序只依赖客户端用途表，仍可用。
- 「等待上游 / 上游待派工 / 缺料」的区分依据是本 CPU job 的 `tasks` 主产物集合：`waitingFor` 有该输入 → 等待上游；输入由同 job 的另一任务生产但尚未派工 → 上游待派工；库存与在途都没有、job 里也没有生产它的任务 → 缺料。跨 CPU 的上游不在判断范围内。
- 诊断只读 CPU 自身的库存与供应器状态，不看机器内部缓存（GT 机器内已抽走的输入算作在途）。tooltip 把「库存」和「在途」分开显示，真正能否派工仍只看库存；「在途」是 `waitingFor` 中已派工上游欠本 CPU 的产出，跨 CPU 的上游不会计入。
- 「并行满载」依赖反射读取 `usedOps`；字段改名或读取失败会退化为不提示（不会误报），且只反映扫描瞬间的并行占用和就绪行数。`OUTPUT_BLOCKED` 不显示行 chip，因为 AE2 标题已用红字显示 `Can't store items`。
- 服务端/客户端 `DiagCodec` 版本不一致（例如混用不同版本的 cpuuiplus）时按「没有诊断」处理，不显示行级提示；升级时两端一起换。
- 计划预览的「用于」来自 `ICraftingPlan.patternTimes()`；每行都要能归因，计划内「先合成、再被下游消耗」的中间产物也在归因范围内，开 `debugLogging` 后日志会打印 `plan usage: … no consumer: [...]` 便于核对漏行；列表里的配方是计划内的配方（不是终端里所有配方），多候选输入只归因到第一个在计划行中出现的候选；标签类输入（任意木板）可能归因到某个实际未使用的候选，归属仅供参考。该项需要服务端也装本 mod，纯客户端预览不显示。
- 只在单人/装了本模组的服务器上显示原因；专用服务器未实测（构建目标仍是客户端 + 集成服务器）。
- 与 AE2 Crafting Time（ae2ct）同装未做完整回归，两者注入点不重叠但都改这一屏，升级时需实测。
