# AE2 合成处理器 UI+ / cpuuiplus

给 AE2 合成 CPU 状态界面加**状态标签、智能排序、搜索过滤**的纯客户端附属模组。
不改变合成逻辑，不往服务器写数据，服务器端不需要装。

- Minecraft 1.20.1 / Forge 47.x
- 依赖 AE2 `15.4.x`（在 15.4.10 上开发与验证）
- 客户端专用（`ModConfig.Type.CLIENT`）

## 功能

| 功能 | 说明 |
|---|---|
| 状态 chip | 每个合成条目描述行末尾追加 `· 执行中 / · 等待派工 / · 已存入`，悬停 tooltip 同步显示 |
| 智能排序（SMART） | 执行中 > 等待派工 > 已存入 > 空；同级按 active / pending / stored 数量降序，最后按 serial 稳定排序。整条比较链单调，不会触发 `Comparison method violates its general contract` |
| 搜索过滤 | CPU 界面下方搜索框，按物品显示名或注册名过滤，空格分词表示 AND |
| `@modid` 语法 | `@gtceu 铂` → 只看 GTCEu 的物品再叠关键词；`@minecraft` 同理 |
| 排序切换 | 搜索框右侧按钮在「智能 / 原版」之间切换，原版模式交给 AE2 自己排序 |
| 计数 | 右侧显示 `可见/总数` |
| 中英双语 | `assets/cpuuiplus/lang/en_us.json`、`zh_cn.json` |

### 操作

- 打开任意合成 CPU 状态界面，面板下方会出现搜索框与排序按钮
- `Ctrl+F` 聚焦搜索框
- 聚焦时：`Esc` 先清空再失焦，`Enter` 失焦，点击搜索框外失焦
- 过滤/排序立即生效；关闭界面不保留搜索词

### 配置

`config/cpuuiplus-client.toml`

| 键 | 默认 | 作用 |
|---|---|---|
| `enabled` | true | 总开关（关掉后 mixin 不改动状态） |
| `defaultSortMode` | SMART | 每次打开界面时的初始排序 |
| `showStatusChips` | true | 是否显示状态 chip 与 tooltip 状态行 |
| `searchEnabled` | true | 是否显示搜索框 |
| `debugLogging` | false | 把诊断写入 `latest.log`（`[cpuuiplus]` 前缀），排查问题时打开 |

## 构建

需要 JDK 17 与 Gradle 8.14（本机路径见 `gradle.properties` 的
`org.gradle.java.installations.paths`；换机器时改这一行或删掉交给 Gradle 自动探测）。

```powershell
$env:JAVA_HOME = 'C:\Program Files\Microsoft\jdk-21.0.8.9-hotspot'
& 'C:\Users\Deu\.gradle\wrapper\dists\gradle-8.14-bin\38aieal9i53h9rfe7vjup95b9\gradle-8.14\bin\gradle.bat' --offline -p projects/cpuuiplus build
```

产物：`build/libs/cpuuiplus-0.1.0.jar`。构建前确保 `libs/appliedenergistics2-forge-15.4.10.jar`
存在（AE2 作为 `compileOnly` 依赖，不打进产物）。

> 注意：Gradle 需要写 `~/.gradle`，在 DSH 的 `workspace-write` 沙箱下会报
> `Could not initialize native services`，构建请用 `danger-full-access`。

## 实现要点

- 两个 mixin：
  - `CraftingCPUScreenMixin` 挂在 `postUpdate(CraftingStatus)` 的 HEAD/TAIL：
    HEAD 把过滤视图还原成 `fullStatus`，保证 AE2 的增量合并基于全量；
    TAIL 保存全量、构建过滤视图、再把 `status` 换成视图。
  - `CraftingStatusTableRendererMixin` 在 `getEntryDescription` / `getEntryTooltip`
    的 RETURN 追加 chip 与 tooltip 行。
- UI 用 Forge `ScreenEvent` 驱动（Init/Render/Mouse/Key/Char），`EditBox` 只作为状态对象，
  不注册成 widget，避免与 AE2 自己的控件生命周期打架。
- 排序使用单一全序比较器（不依赖上一帧 rank，无迟滞），从根上规避 TimSort 契约问题。

## 已知限制

- chip 是描述行第 4 行，22px 行高已经接近上限；再加行会溢出，需要改成图标列。
- 过滤后 `status` 条目数变少，AE2 的「取消合成」按钮按可见条目数决定是否可用——全过滤掉时按钮会变灰，这是 AE2 自身逻辑。
- 原版模式不重排（保留服务器下发的顺序）。
- 拼音搜索按约定暂缓，仅预留了过滤入口（`CpuTableModel#matches`），后续加拼音映射表即可。
- 只增强 `CraftingCPUScreen`；将来 AE2 若改类名/方法签名，mixin 会启动失败（`defaultRequire: 1`），需跟着更新。
- 与 AE2 Crafting Time（ae2ct）同装未做完整回归，两者注入点不重叠但都改这一屏，升级时需实测。
