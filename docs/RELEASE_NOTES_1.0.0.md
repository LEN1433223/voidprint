# Voidprint 1.0.0

Minecraft **1.21.1** · NeoForge **21.1.249** · Java **21**

## 这是什么

虚空蓝图（Voidprint）：把超大多方块建筑压缩成一份 `.bp` 蓝图，用**仪式石碑**绑定、预览、一次性成型。
单次成型 380 万方块实测 12.7 秒完成，平均 tick 3.72 ms、峰值 30.27 ms（详见 `README.md` 性能一节）。

## 内容清单

### 仪式石碑（8 座）

| 石碑 | 方块 id | 蓝图 | 尺寸 | 方块数 | 光照 |
|---|---|---|---|---|---|
| 沉釜熬炼仪式石碑 | `ritual_stele` | `aurora_sanctum` 极光圣殿 | 555×372×207 | 3,814,690 | 7 |
| 回响召名仪式石碑 | `echo_stele` | `lilac_sanctum` 紫环圣殿 | 479×362×67 | 4,749,778 | 8 |
| 亡者名册仪式石碑 | `codex_stele` | `ivory_codex` 亡者名册 | 389×373×98 | 3,671,036 | 8 |
| 燔祭献火仪式石碑 | `pyre_stele` | `pyre_offering` 燔祭献火 | 223×347×183 | 2,772,881 | 7 |
| 苦艾浸渍仪式石碑 | `porcelain_stele` | `moon_porcelain` 苦艾浸渍 | 279×370×133 | 1,543,946 | 8 |
| 长明守火仪式石碑 | `aurea_stele` | `aurea` 长明守火 | 231×384×228 | 1,392,128 | 8 |
| 魔渊仪式石碑 | `abyss_stele` | `abyss_tower` 魔渊塔 | 256×222×280 | 580,066 | 10 |
| 刻咒仪式石碑 | `curse_stele` | `zenith_crown` 天顶仪冕 | 333×413×321 | 1,735,085 | 12 |
| 竞技石碑 | `arena_stele` | `frostlight_arena` 霜曜圣环 | 575×314×511 | 4,557,108 | 12 |

### 魔能核心（3 枚，不可破坏）

`crown_core` 冠位核心（光 15）、`chroma_core` 色位核心（光 12）、`codex_core` 典位核心（光 9）——
32×32 / 12 帧动画贴图 + 全亮自发光 + 专属粒子，生存与创造都挖不掉（管理员可用 `/setblock`、`/fill` 移除）。

### 仪式之石（7 种，不可破坏）

`refine_stone` 沉炼石（12）、`recall_stone` 回名石（10）、`epitaph_stone` 亡名石（9）、
`pyre_stone` 燔献石（13）、`absinthe_stone` 苦浸石（8）、`ward_stone` 长守石（14）、
`curse_stone` 刻咒石（11）。

每块之石各以 3×3 镶嵌在对应仪式的建筑蓝图里（回名石在 `lilac_sanctum` 的**背面正中心** x238..240 / y176..178 / z60，
其余六块在正面最外层表面），镶嵌后同样不可破坏。

### 迁移的建筑方块（7 个命名空间 / 254 个方块）

`aurorasanctum` 32、`lilac_sanctum` 69、`ivorycodex` 37、`lilacsanctum` 18、
`moonporcelain` 28、`aureate` 52、`ritual` 18（含柱状 / 透明方块类，属性与光照逐条复刻原模组）。

### 其它

- 主世界高度 **768 格**（y = -64..703），数据包随 jar 内置；
- `ritual:sanctum` 空域维度（y = 0..1023，flat void）随模组提供；
- 命令：`/voidprint list|place|cancel|status|steles|audit|resync|reload`；
- 配置 `config/voidprint-server.toml`（`maxBlocksPerPlacement`、`placeMode`、`overwriteGuard` 等；区块列上限按 `max(配置, 4096)` 兜底，随模组发布的蓝图开箱可用）。


## 内存

- 蓝图**不缓存 section 数据**：面板/投影/列表只读 v2 明文头部（每份几百字节，0–2 ms）；
  成型时读入单份（1.9–6.1 MB 数据，堆峰值 ≈6 MB），作业结束即可被 GC 回收；
- 实测常驻 ≈ 0 MB，八份全部用过也不再累积（`gradlew memoryReport` / `-Ppeek=true`）；
- `.bp` 升级到 v2（明文头 + 同格式 deflate 负载），v1 文件仍可读，`gradlew convertBlueprints` 可批量升级；
- 成型额外内存有界（变更缓冲 64 section 刷一次、区块票据 = 占地列数），主要开销来自被加载的区块。


## 专用服务器 / 多人

- 客户端类在 `DEDICATED_SERVER` 不可加载（`@OnlyIn` / `Dist.CLIENT` 订阅），网络只有 serverbound 成型包且回主线程处理；
- 所有作业共享一份每 tick 预算（`msPerTick` 8 ms / `maxBlocksPerTick` 16000），起始作业轮转，避免多作业叠加拖垮 tick；
- 并发上限 `maxConcurrentJobs`（1–8）、单玩家单作业、按石碑+包围盒占位、覆盖保护、`autoPauseOnLag`、离线续建；
- 自带无头冒烟测试：`echo smoke > run\voidprint-smoke.flag` 后 `gradlew runServer`，
  依次校验侧别隔离、v2 蓝图读取、占位语义、两个并发作业同时推进、取消后清理，最后输出 `[smoke] PASS`。

## 质量门

- `gradlew verifyCore`：蓝图格式往返 / 旋转 / 锚点 / 损坏文件拒绝 / 石碑清单 → PASSED
- `gradlew verifySteles`：8 石碑 + 7 命名空间（254 方块）+ 3 核心 + 7 之石的
  方块状态→模型→贴图 链路、动画 mcmeta、双语语言、掉落表、蓝图落点包围盒 → 0 问题
- 专用服务器实测：7 个命名空间注册（254 方块）+ 3 核心 + 7 之石，8 座石碑全部 `status=OK`，
  世界高度 `y=-64..703 (768)`、`ritual:sanctum y=0..1023`

## 安装

1. 客户端与服务端都装 **NeoForge 21.1.249**（MC 1.21.1，Java 21）；
2. 把 `voidprint-1.0.0.jar` 放进 `mods/`；
3. 首次进世界后 `/voidprint status` 应显示世界高度 768，创造页「虚空蓝图」里可见 3 核心 / 7 之石 / 8 石碑。

## 已知边界

- 蓝图落点必须完全在建造高度内（越界时面板提示"此处无法成型"）；
- 覆盖保护：目标区域已有大量与蓝图不一致的方块时会拒绝建造（抽样 4096 格）；
- 服务器停止时保留 `BuildJournal`，重启后自动续建。
