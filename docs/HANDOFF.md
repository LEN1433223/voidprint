# Voidprint 交接文档（给接手的 AI / 开发者）

> 读这一份就能接手。仓库里的 `AGENTS.md` 是硬规则摘要，本文件是完整说明。
> 最后校订：Voidprint **1.0.0**（MC 1.21.1 / NeoForge 21.1.249 / Java 21）。

## 0. 一分钟摘要

- 模组 id `voidprint`，包名 `com.voidprint`，jar `build/libs/voidprint-1.0.0.jar`（约 5.4 MiB）。
- 仓库：https://github.com/LEN1433223/voidprint ，分支 `main`，发布标签 `v1.0.0`（指向**产出该 jar 的提交**）；
  之后只改文档的提交不会再动标签，见 `git log -1 v1.0.0^{} `。
- 核心能力：把超大多方块建筑存成 `.bp` 蓝图 → 用**仪式石碑**绑定 → 面板"预览 / 成型"一次性铺完
  （实测 380 万方块 12.7 s，均值 3.72 ms/tick，见 `docs/PERFORMANCE.md`）。
- 当前内容：**9 座石碑 / 9 份蓝图、3 枚魔能核心、7 种仪式之石、8 个迁移命名空间共 289 个建筑方块**。
- 交付物：`dist/voidprint-1.0.0.jar` + `.sha256` + `RELEASE_NOTES.md`（`dist/` 被 gitignore，需手动上传 GitHub Release）。

## 1. 环境与构建

| 项 | 值 |
|---|---|
| MC / 加载器 | 1.21.1 / NeoForge **21.1.249**（moddev 2.0.144） |
| JDK | 21（`C:\Program Files\Zulu\zulu-21`） |
| 版本号 | `gradle.properties` → `mod_version=1.0.0` |
| 构建 | **只能**用项目 wrapper：`gradlew.bat build`（自动化环境里走 `mc_gradle` 任务接口） |
| 产物 | `build/libs/voidprint-1.0.0.jar`；发布副本 `dist/` |

## 2. 代码地图

```
com.voidprint
├─ Voidprint.java              入口：迁移 / 核心 / 之石 / 石碑注册、网络、配置、事件总线
├─ blueprint/                  蓝图格式与内存模型（无 MC 依赖的关键部分）
│   BlueprintIO                .bp v2 读写（明文头 + deflate 负载；兼容读 v1）
│   BlueprintHeader            尺寸/锚点/方块数/调色板规模（面板和投影只用它）
│   BlueprintLibrary           header() 带小缓存；get() 每次现读、不缓存 section 数据
│   BlueprintBuilder/Section   逐格构建 / 16³ 调色板位打包
│   BlueprintTransform         锚点+旋转 → 世界坐标与区块键
│   StateKey / StateMapper     状态串 <-> BlockState
├─ stele/                      石碑方块、方块实体、规格与目录（表驱动）
│   SteleCatalog               **加石碑只改这里一行** new SteleSpec(id, blueprint, light)
│   SteleRegistry              DeferredRegister 注册 + isStele/specOf/validate
│   RitualSteleBlock/-Entity   FACING、放置朝向玩家、蓝图 id 存方块实体
│   RitualSteleGeometry        anchor()/rotationFor() —— 蓝图原点与世界锚点的唯一换算处
├─ placement/                  成型引擎（全部在主线程；分 tick 预算）
│   PlacementManager           校验（权限/并发/越界/调色板/区块数/占位/覆盖）→ 建作业 → tick 循环
│   PlacementJob               逐 section 写入 + 每节发 ClientboundSectionBlocksUpdatePacket
│   BuildClaims                按「石碑 + 包围盒」占位，重叠加作业被拒
│   BuildJournal               每作业一条记录（`config/voidprint_pending.dat`），重启续建
│   ChunkLoader/ChunkResync    区块票据 / 完成后整区块重发给追踪玩家
│   ClientSync                 进度与状态同步
├─ migrate/                    原模组方块迁移框架
│   MigrationCatalog           **加迁移命名空间只改这里一行**
│   Migration                  按材质表注册方块/物品/创造页
│   MaterialCatalog            解析 materials/*.tsv（name / light / profile / kind）
│   BlockProfile               原模组 Properties 链的固化（每档一条枚举）
│   BlockKind                  BLOCK / PILLAR(RotatedPillarBlock) / TRANSPARENT(TransparentBlock)
├─ core/  stone/               3 枚不可破坏核心 + 7 种不可破坏仪式之石（动画贴图 + 粒子）
├─ registry/                   ModBlocks / ModCreativeTab / CoreBlocks / RitualStones
├─ client/                     仅客户端（全部 @OnlyIn(Dist.CLIENT) 或 Dist.CLIENT 订阅）
│   SteleScreen/StelePreview/StelePreviewRenderer/ClientEvents/ClientAssetCheck/UiTestHook
├─ command/                    /voidprint list|place|cancel|status|steles|audit|resync|reload
├─ server/                     ServerEvents（启动/停止/日志）、CoreProtection、MultiplayerSmoke
├─ config/                     ServerConfig（msPerTick、maxConcurrentJobs…）、ClientConfig
└─ tools/                      离线工具（纯 Java，Gradle JavaExec 任务调用，见 §4）
```

资源：`assets/voidprint`（石碑/核心/之石 + 语言）、`assets/<8 命名空间>`（迁移方块资产原样复制）、
`data/voidprint/blueprints/*.bp`、`data/<ns>/loot_table/blocks/*`、`materials/*.tsv`、
`data/minecraft/dimension_type/overworld.json`（768 高度）、`data/ritual/dimension*`（空域维度）。

## 3. 必须遵守的硬规则

1. **构建只用 wrapper**（`mc_gradle` / `gradlew.bat`），不要手工拼 build 产物。
2. **`.bp` 保持 v2 可读兼容 v1**：`VBP2 | u16 version | u32 headerLen | 明文头 | deflate(负载)`；
   v2 的 id / 显示名以**明文头为准**，重命名只改头（`tools/rename_blueprint.py`）。
3. **石碑几何不可乱改**：`anchor = stele.relative(facing.getOpposite()).below()`；蓝图正面 = 局部 `-Z`；
   旋转 NORTH/EAST/SOUTH/WEST → 0/90/180/270（`RitualSteleGeometry`）。建筑整体必须落在目标维度建造高度内。
4. **注册走表**：石碑 → `SteleCatalog`；迁移命名空间 → `MigrationCatalog` + `materials/<ns>.tsv`；
   核心/之石 → `CoreCatalog` / `RitualStone`。不要在别处硬编码方块。
5. **不可破坏**语义：`strength(-1F, 3_600_000F)` + `pushReaction(BLOCK)` + `isValidSpawn(false)`
   + `CoreProtection` 拦截 `BlockEvent.BreakEvent`（创造也挖不掉）。新加"不可破坏方块"必须同时做这四件。
6. **客户端类隔离**：任何引用 `net.minecraft.client.*` 的类必须 `@OnlyIn(Dist.CLIENT)`，
   事件订阅用 `@EventBusSubscriber(value = Dist.CLIENT)`；否则专用服务器启动即崩。
7. **不缓存蓝图 section 数据**：面板/投影/尺寸同步只用 `BlueprintLibrary.header()`；成型才 `get()` 整份，
   调用方持有强引用、用完即弃。不要退回"常驻整份蓝图"的设计（内存实测见 README）。
8. **提交前必须全绿**：`verifyCore` + `verifySteles`（含全部迁移方块资产链路）+ `build`；
   改到成型/服务器逻辑时再跑 `runServer`（无头冒烟见 §5）。失败不是"差一点"，就是没做完。
9. **文本编码**：PowerShell 5.1 控制台是 GBK，读写中文请用 Python（UTF-8）或 `write`/`edit` 工具；
   多行脚本替换要照顾 CRLF（文件多为 CRLF）。
10. **不要提交**：`build/`、`run/`、`dist/`、`apiKey`（`build/tmp/apikey.txt`）、任何 token/私钥。

## 4. 常用任务（全部通过 wrapper）

| 任务 | 用途 | 典型命令 |
|---|---|---|
| `verifyCore` | 蓝图往返 / 旋转 / 锚点 / 损坏拒绝 / 石碑清单 | `gradlew verifyCore` |
| `verifySteles` | 9 石碑 + 8 命名空间 + 核心 + 之石的资产链路、语言、蓝图、落点 | `gradlew verifySteles` |
| `probeBlueprint` | 打印每座石碑四向落点包围盒 | `gradlew probeBlueprint` |
| `probeSave` | 不开游戏统计存档方块分布与包围盒 | `gradlew probeSave -Psave="<世界目录或 zip>"` |
| `extractBlueprint` | Anvil → `.bp`（可 `-Pextract.clip=x1,y1,z1,x2,y2,z2` 裁剪） | 见 §5.1 |
| `anvilToStructure` | Anvil → 原版 `structure .nbt`（三遍扫描） | `gradlew anvilToStructure -Psave=... -Pid=... -Pclip=... -Pout=...` |
| `structureToBlueprint` | `.nbt` → `.bp`（`-Pbpname=` 设显示名，注意 `-Pname` 是 Gradle 保留字！） | `gradlew structureToBlueprint -Pin=... -Pid=... -Pbpname=...` |
| `newStele` | 生成石碑资产（贴图/模型/方块状态/掉落/语言） | `gradlew newStele -Pstele.specs=id:blueprint:light:bodyHex:accentHex` |
| `scanBlueprint` | 打印蓝图某侧表面剖面 | `gradlew scanBlueprint -Pbp=<id> [-Pside=back] -Py=16` |
| `inlayStone` | 3×3 镶嵌之石（`-Pall` 批量 / `-Pseal` 补缝 / `-Prender=<png>` 出立面图） | 见 §5.3 |
| `convertBlueprints` | 把旧 v1 `.bp` 重写成当前 v2 格式 | `gradlew convertBlueprints` |
| `memoryReport` | 头部路径 / 整份读入的堆占用实测 | `gradlew memoryReport [-Ppeek=true]` |
| `runServer` | 专用服务器（`run/` 下开发世界） | `gradlew runServer` |

`runServer` 前的无头冒烟：`echo smoke > run\voidprint-smoke.flag` 再 `gradlew runServer`，
服务器自检后自动 `halt`，输出 `[smoke] PASS`（检查侧别隔离、v2 读取、占位语义、双作业并发、取消清理）。

## 5. 标准作业流程

### 5.1 迁移一个新模组 + 出一座新石碑

```bat
:: 1) 摸清原模组：属性链（javap -c / decompile）、blockstates 变体、模型是否有 neoforge_data、每块亮度
::    - 有源码就读源码；只有 jar 就 javap -c 看 Properties.of() 链与 new Block(...) 的类
:: 2) 资产：assets/<ns>/** 与 data/<ns>/loot_table/** 原样复制到 src/main/resources（模型/贴图 1:1，不要重做）
:: 3) 材质表：materials/<ns>.tsv，每行 name<TAB>light<TAB>PROFILE[<TAB>KIND]
:: 4) BlockProfile 增一档（照原 Properties 链），MigrationCatalog 增一行 Migration.Spec
:: 5) 存档 → 蓝图（两种等价路径，任选）
::      a) gradlew extractBlueprint -Pextract.save="<世界>" -Pextract.id=<bp> -Pextract.name=<ascii> ^
::             [-Pextract.clip=...] -Pextract.expectBlocks=<n> -Pextract.expectDims=<WxHxD>
::      b) gradlew anvilToStructure -Psave=... -Pid=<bp> -Pclip=... -Pout=build/tmp/<bp>.nbt
::         gradlew structureToBlueprint -Pin=build/tmp/<bp>.nbt -Pid=<bp> -Pbpname=<ascii>
:: 6) 中文显示名：python tools/rename_blueprint.py <bp> "<中文名>"
:: 7) 石碑资源：gradlew newStele -Pstele.specs=<stele_id>:<bp>:<light>:<bodyHex>:<accentHex>
:: 8) SteleCatalog 加一行 + assets/voidprint/lang/{zh_cn,en_us}.json 加 block.voidprint.<stele_id>
:: 9) gradlew verifySteles && gradlew build
```

### 5.2 只加/改一座石碑绑定

`SteleCatalog.SPECS` 一行 → `newStele` 生成资产 → 语言键 → `verifySteles`。方块 id 与蓝图 id 都必须匹配
`[a-z0-9_]+`（`SteleSpec` 会校验）。

### 5.3 之石镶嵌

```bat
gradlew inlayStone -Pbp=<bp> -Pstone=<stone_id> [-Py=<起始层>] [-Pside=back] [-Pcenter]
gradlew inlayStone -Pall=true     :: 六块正面
gradlew inlayStone -Pseal=true    :: 补面板背后的空气缝（阶梯立面必须跑）
```

规则：每格压在该列**最外层表面**；回名石放在 `lilac_sanctum` 背面正中心（x238..240 / y176..178 / z60）。

### 5.4 出正式版

```bat
:: 1) gradle.properties mod_version 升级
:: 2) gradlew build && gradlew verifyCore && gradlew verifySteles
:: 3) 复制 build/libs/voidprint-<ver>.jar → dist/，重算 .sha256，更新 docs/RELEASE_NOTES_<ver>.md
:: 4) git add -A && git commit -m "release: <ver>" && git tag -a v<ver> -m "Voidprint <ver>" && git push origin main --follow-tags
:: 5) GitHub Release 上传 dist/*.jar 与 .sha256（无 API token 时需人工点）
```

## 6. 当前内容清单（1.0.0）

### 石碑 / 蓝图（9）

| 石碑 | 方块 id | 蓝图 | 尺寸 | 方块数 | 光 |
|---|---|---|---|---|---|
| 沉釜熬炼 | `ritual_stele` | `aurora_sanctum` 极光圣殿 | 555×372×207 | 3,814,690 | 7 |
| 回响召名 | `echo_stele` | `lilac_sanctum` 紫环圣殿 | 479×362×67 | 4,749,778 | 8 |
| 亡者名册 | `codex_stele` | `ivory_codex` 亡者名册 | 389×373×98 | 3,671,036 | 8 |
| 燔祭献火 | `pyre_stele` | `pyre_offering` 燔祭献火 | 223×347×183 | 2,772,881 | 7 |
| 苦艾浸渍 | `porcelain_stele` | `moon_porcelain` 苦艾浸渍 | 279×370×133 | 1,543,946 | 8 |
| 长明守火 | `aurea_stele` | `aurea` 长明守火 | 231×384×228 | 1,392,128 | 8 |
| 魔渊 | `abyss_stele` | `abyss_tower` 魔渊塔 | 256×222×280 | 580,066 | 10 |
| 刻咒 | `curse_stele` | `zenith_crown` 天顶仪冕 | 333×413×321 | 1,735,085 | 12 |
| 竞技 | `arena_stele` | `frostlight_arena` 霜曜圣环 | 575×314×511 | 4,557,108 | 12 |

### 迁移命名空间（8 / 289 方块）

`aurorasanctum` 32、`lilac_sanctum` 69、`ivorycodex` 37、`lilacsanctum` 18、`moonporcelain` 28、
`aureate` 52、`ritual` 18、`aureole` 35（霜曜圣环；注意与已移除的旧「律条造物」同名但方块集合不同）。

### 核心 / 之石

- 核心：`crown_core` 光15、`chroma_core` 光12、`codex_core` 光9，全部不可破坏。
- 之石：`refine_stone` 12、`recall_stone` 10、`epitaph_stone` 9、`pyre_stone` 13、`absinthe_stone` 8、
  `ward_stone` 14、`curse_stone` 11，全部不可破坏；3×3 已镶嵌进对应蓝图。

## 7. 已知坑（都是踩过的）

1. **`newStele` 曾漏引号**导致 blockstate 非法 → 放下即紫黑"缺失模型"、物品却正常。现已修，
   且 `verifySteles` 会**解析**石碑方块状态并校验模型/贴图。
2. **`-Pname` 是 Gradle 保留属性**（值恒为工程名），蓝图显示名要用 `-Pbpname`。
3. NBT 列表元素**不带类型字节**；写结构文件时多写一个 `TAG_Compound` 会让读端报 `unsupported NBT tag`。
4. 结构读取：`size`/`pos` 是 `TAG_Int_Array`（`int[]`），不是 `List<Integer>`。
5. `AnvilReader` 只扫 `region/` 目录（`entities/`、`poi/` 也是 `.mca`，混进来会读到垃圾）。
6. 多作业各自吃满 `msPerTick` 会把主线程拖垮 —— 现在是**全局共享预算 + 轮转**（`PlacementManager.tick`）。
7. 面板每帧都会取蓝图：只能走 `header()`，绝不能 `get()`（否则每帧解压）。
8. 阶梯立面镶嵌要跑 `-Pseal`，否则面板与墙面之间留空气缝（看起来悬空）。
9. Gradle 传中文属性会被 GBK 吞掉：中文名一律写文件（Python）或 `rename_blueprint.py`。
10. 旧存档里被移除的方块（`aureole` 旧 36 块、`ash_stele` 等）加载时会变成缺失注册，属预期。

## 8. 待办 / 可继续的方向

- **GitHub Release 尚未上传资产**（需要网页操作或 `repo` 权限 PAT）。
- 可选：`blueprintCache = EAGER | LAZY | SOFT` 配置项（当前等价于"无 section 缓存"）。
- 可选：给超长建筑加"分段成型"（先铺骨架再填充）以进一步压低峰值区块占用。
- 可选：`/voidprint purge <namespace>` 清理旧存档里的失效方块。
- 每个新建筑建议同时产出对照图（`docs/*.png`），`present` 给用户确认后再定稿。

## 9. 协作约定

- 提交信息用英文前缀 + 一句话：`feat(...)`、`fix(...)`、`perf(...)`、`docs(...)`、`release: x.y.z`。
- 一次提交只做一件事；`verifyCore` / `verifySteles` / `build` 未通过不提交。
- 改动涉及用户可见数值（尺寸、方块数、光照）时，同步更新 `README.md` 表格与 `docs/BUILDINGS.md`。
- 需要联网/外部服务（图像生成等）时，密钥只放 `build/tmp/`（已 gitignore），绝不进仓库。
