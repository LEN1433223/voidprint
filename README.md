# Voidprint · 虚空蓝图

NeoForge 1.21.1 大型建筑蓝图模组：**仪式石碑**右击打开面板，「预览」看包围盒、「成型」**一次到底**把整座建筑建完。
交付体量按 480 万方块设计（3,814,681 方块的极光圣殿实测 **12.7 秒**建完、TPS 全程 20）。

**八座石碑、八份蓝图**，规格集中在 `SteleCatalog.SPECS` 一处，新增石碑只改一行：

| 石碑 | 默认蓝图 | 尺寸 | 方块数 |
|---|---|---|---|
| 沉釜熬炼仪式石碑 `ritual_stele` | `aurora_sanctum` | 555×372×207 | 3,814,681 |
| 回响召名仪式石碑 `echo_stele` | `lilac_sanctum` | 479×362×67 | 4,749,769 |
| 亡者名册仪式石碑 `codex_stele` | `ivory_codex` | 389×373×98 | 3,671,027 |
| 燔祭献火仪式石碑 `pyre_stele` | `pyre_offering` | 223×347×183 | 2,772,872 |
| 苦艾浸渍仪式石碑 `porcelain_stele` | `moon_porcelain` | 279×370×133 | 1,543,937 |
| 长明守火仪式石碑 `aurea_stele` | `aurea` | 231×384×228 | 1,392,119 |
| 魔渊仪式石碑 `abyss_stele` | `abyss_tower`（魔渊塔 · 魔渊仪式） | 256×222×280 | 580,066 |
| 刻咒仪式石碑 `curse_stele` | `zenith_crown`（天顶仪冕 · 刻咒仪式） | 333×413×321 | 1,735,085 |
| 竞技石碑 `arena_stele` | `frostlight_arena`（霜曜圣环 · 魔法竞技场） | 575×314×511 | 4,557,108 |

本仓库同时**内置迁移了 7 个命名空间的建筑方块**（共 272 个），原存档可以只装本模组直接打开：

| 命名空间 | 方块 | 属性档案 | 来源 |
|---|---|---|---|
| `aurorasanctum` | 32 | `AURORA`（1.5/6.0 STONE，亮度 >0 才设光照） | 沉釜熬炼 |
| `lilac_sanctum` | 69 | `LILAC_SANCTUM`（1.8/6.0 + `requiresCorrectToolForDrops`） | 回响召名 |
| `ivorycodex` | 37 | `IVORY_CODEX` | 亡者名册 |
| `lilacsanctum` | 18 | `LILACSANCTUM_PYRE`（亮块 AMETHYST） | 燔祭献火 |
| `moonporcelain` | 28 | `MOON_PORCELAIN` | 苦艾浸渍 |
| `aureate` | 52 | `AUREATE`（亮块 AMETHYST） | 长明守火 |
| `ritual` | 18 | `RITUAL`（mapColor TERRACOTTA_WHITE，柱状/透明两种方块类） | 刻咒仪式 |
| `aureole`（霜曜） | 35 | `AUREOLE_ARENA` / `AUREOLE_ARENA_LIT`（QUARTZ / ICE，发光材料 AMETHYST 音效） | 魔法竞技场 |

逐项清单与属性对照见 [docs/BUILDINGS.md](docs/BUILDINGS.md)，新增石碑的完整流程见
[docs/ADDING_A_STELE.md](docs/ADDING_A_STELE.md)。

![紫环圣殿 · 回响召名仪式](docs/lilac-sanctum.png)

## 魔能核心（三阶）

物品栏「虚空蓝图」里最前面三枚，等级从高到低：

| 方块 | 名称 | 光照 | 硬度/抗爆 | 动态表现 |
|---|---|---|---|---|
| `voidprint:crown_core` | **冠位核心** | 15 | 不可破坏 | 金冠环 12 帧动画 + 末地烛光升腾 + 环绕电火花 + 火焰 + 紫水晶清音 |
| `voidprint:chroma_core` | **色位核心** | 12 | 不可破坏 | 银蓝星盘 12 帧动画 + 环绕附魔符文 + 荧光点 + 共鸣音 |
| `voidprint:codex_core` | **典位核心** | 9 | 不可破坏 | 黄铜典籍环 12 帧动画 + 上升符文 + 小火苗 + 巫术烟 |

- 贴图：32×32、12 帧循环（`<id>.png` + `<id>.png.mcmeta`，`frametime: 2`，`interpolate: true`），
  由 `tools/gen_cores.py` 调用图像模型生成后再做像素化、调色板量化与逐帧环带旋转/星核脉冲/火花环绕；
- 方块属性：`SoundType.AMETHYST`、`emissiveRendering(state,level,pos) -> true`（全亮自发光）、按阶给光；
- 粒子：`MagicCoreBlock#animateTick` 在客户端随机 tick 生成，只在客户端跑，不占服务端 tick；
- 资源校验：`gradlew verifySteles` 现在同时检查三枚核心的 方块状态/模型/贴图/mcmeta/双语语言/掉落表。
- **不可破坏**：`strength(-1.0F, 3_600_000.0F)`（生存不可破坏 + 抗爆）+ `pushReaction(BLOCK)`（活塞推不动）+ 不刷怪；
  另有 `CoreProtection` 拦截 `BlockEvent.BreakEvent`，**创造模式也挖不掉**（管理员仍可用 `/setblock`、`/fill` 移除）。

![三枚魔能核心的 12 帧动画](docs/cores.png)

## 交接 / 接手开发

完整交接文档见 `docs/HANDOFF.md`（架构地图、标准作业流程、已知坑、当前内容清单），AI 协作的硬规则摘要见仓库根目录 `AGENTS.md`。

## 快速开始

1. 构建：`gradlew.bat build` → `build/libs/voidprint-0.1.1.jar`，放进 `mods/`（客户端 + 服务端）。
   **不要再装这些原模组的 jar**（会重复注册；检测到原模组时本模组会自动跳过对应迁移）。
2. 创造模式物品栏「虚空蓝图」拿对应石碑，放在地上：
   - 放置时**正面自动朝向玩家**；石碑的**背面就是建筑的位置**，建筑正面朝向石碑（也就是朝向玩家）；
   - 正面贴图带边框 + 铭文，顶面还有一支指向正面的箭头，方向一眼可辨。
3. **右击石碑**打开面板（与虚空石碑同款底图/布局）：
   - **预览**：把建筑包围盒画成烬色线框，默认 10 秒后消失（再点一次可提前关闭）；
   - **成型**：从这一下开始**持续建造到整座建筑完成**，不再分批；建造期间再点只会提示"正在建造"。

![石碑面板](docs/stele-panel.png)

![石碑正面与方向](docs/stele-block.png)

![预览包围盒](docs/stele-preview.png)


## 仪式之石（七种）

与八座仪式石碑一一对应的可破坏发光石块（创造页顺序：核心 → 之石 → 石碑）：

| 方块 | 名称 | 光照 | 动态表现 |
|---|---|---|---|
| `voidprint:refine_stone` | **沉炼石** | 12 | 玄武岩底 + 冶金釜刻纹，琥珀熔金呼吸光；小火苗 + 环绕电火花 |
| `voidprint:recall_stone` | **回名石** | 10 | 紫花岗 + 回声环刻纹，淡紫光脉动；环绕附魔符文 + 末地烛光 |
| `voidprint:epitaph_stone` | **亡名石** | 9 | 骨白大理石 + 无字碑铭刻纹，冷青微光；魂火 + 轻烟 |
| `voidprint:pyre_stone` | **燔献石** | 13 | 焦红石 + 祭坛火纹，中心火焰脉动；烈焰 + 偶发熔岩火星 |
| `voidprint:absinthe_stone` | **苦浸石** | 8 | 苦艾绿石 + 杯叶刻纹，绿雾荧光；巫术雾 + 荧光点 |
| `voidprint:ward_stone` | **长守石** | 14 | 板岩 + 长明灯刻纹，暖金外溢；末地烛光 + 灯芯火苗 |
| `voidprint:curse_stone` | **刻咒石** | 11 | 骨白碑石 + 抽象咒文刻痕，淡金+紫雾；符文电光 |

- 贴图：32×32、12 帧循环（`<id>.png` + `<id>.png.mcmeta`，`frametime: 3`，`interpolate: true`），
  由 `tools/gen_stones.py` 调图像模型生成后做像素化、调色板量化，并按"呼吸脉冲 + 环带缓转 + 光点环绕"逐帧合成；
- 属性：`strength(-1, 3_600_000)`（**不可破坏**，与魔能核心一致）、`SoundType.STONE`、
  `pushReaction(BLOCK)`（活塞推不动）、不刷怪、`emissiveRendering(...) -> true`（全亮自发光）、按表给光（8–14）；
- 粒子：`RitualStoneBlock#animateTick`，仅在客户端随机 tick 生成，服务端零开销；
- 保护：`CoreProtection` 同时拦截两类方块的 `BlockEvent.BreakEvent`（创造模式也挖不掉，管理员可用 `/setblock`、`/fill` 移除）；
- 校验：`gradlew verifySteles` 会一并检查这 7 个方块的 方块状态/模型/贴图/mcmeta/双语语言/掉落表。
- **镶嵌**：每块之石各以 3×3 的形式嵌进对应仪式的蓝图正面（`gradlew inlayStone -Pall=true` 可重放）；
  取「每列最外层表面」，台阶式立面形成阶梯状镶嵌，背后缝隙由 `-Pseal=true` 补成之石，绝不悬空。
  对照表：沉炼→`aurora_sanctum` 正面 y2／亡名→`ivory_codex` 正面 y4／燔献→`pyre_offering` 正面 y2／
  苦浸→`moon_porcelain` 正面 y3／长守→`aurea` 正面 y2／刻咒→`zenith_crown` 正面 y8；
  **回名石在 `lilac_sanctum` 的背面正中心**（x=238..240, y=176..178, z=60，背面封印盘中心），
  生成命令 `gradlew inlayStone -Pbp=lilac_sanctum -Pstone=recall_stone -Pside=back -Py=176`。

![七种仪式之石的 12 帧动画](docs/stones.png)

## 石碑几何

```
        玩家
          ↓ 正面（FACING）
      ┌────────┐
      │  石碑   │   背面 →  建筑从这里开始，向远处展开
      └────────┘   ↑ 建筑最低层与石碑同高
```

- `FACING` 水平四向；锚点 = 石碑背面相邻一格、下方一格，蓝图四向旋转让"蓝图的正面"指向石碑；
- 客户端预览与服务端成型共用同一套 `RitualSteleGeometry`，所以**线框和实际落点永远一致**；
- 线框用世界坐标绘制（`PoseStack.translate(-camera)` + `LevelRenderer.renderLineBox`），
  钉死后不会随视角转动。

## 命令

| 命令 | 说明 |
|---|---|
| `/voidprint list` | 列出内置与 `config/voidprint/blueprints/` 中的蓝图 |
| `/voidprint place <id>` | 以脚下为锚点直接建造（管理员，不走石碑） |
| `/voidprint status` / `cancel` | 查看 / 取消建造任务 |
| `/voidprint resync [radius]` | 把玩家周围 radius（默认 8）个区块整块重发给客户端，不用退出重进 |
| `/voidprint steles` | 列出八座石碑：方块 id、光照、绑定蓝图、状态（OK / MISSING）与尺寸 |
| `/voidprint audit` | 诊断：七个迁移命名空间"材质表 vs 实际注册数"，八份蓝图"未注册状态数" |
| `/voidprint reload` | 清空蓝图缓存 |

## 客户端同步

- 建造过程中按 16³ section 增量发包（`ClientboundSectionBlocksUpdatePacket`），所以边建边能看到；
- 任务结束（完成或取消）时，把本次**改动过的区块整块重发**（含光照），2 秒后再补发一遍，
  兜住"包先到、区块后到"的竞态；日志里会出现 `[resync] re-sent N chunk(s) to clients`；
- 要是你在别处发现局部没刷出来，直接 `/voidprint resync 16` 即可，不用退出世界。

## 配置

- `config/voidprint-server.toml`：`msPerTick`（默认 8）、`maxBlocksPerTick`（默认 16000）、
  `maxBlocksPerPlacement`（600 万）、`maxChunksPerPlacement`（代码里按 `max(配置, 4096)` 兜底，随模组发布的蓝图开箱可用）、`placeMode`（REPLACE / SKIP_EXISTING）、
  `autoPauseOnLag` + `tpsFloor`、`maxConcurrentJobs`、`requirePermission`、
  `overwriteGuard` + `overwriteThresholdPercent`（覆盖保护）、`stallTimeoutSeconds`（卡死超时）。
- `config/voidprint-client.toml`：`previewSeconds`（预览线框持续时间，默认 10 秒）。

## 世界高度（768 格）

模组内置了一份数据包覆盖 `minecraft:overworld` 的维度类型（`data/minecraft/dimension_type/overworld.json`），
装进 `mods/` 即生效，**不需要额外装升高模组**：

| 维度 | min_y | 高度 | 可建造上限 |
|---|---|---|---|
| 主世界 | -64 | **768** | y = **703** |
| 下界 / 末地 | 0 | 256（原版） | 255 |

- Minecraft 要求 `height` 是 16 的倍数，所以填 768（可建造上限 703，约等于 700 格）；`logical_height` 同步改为 768；
- 启动日志会打印实际生效的范围，便于确认：
  ```
  Voidprint: World height [minecraft:overworld] y=-64..703 (768 blocks)
  ```
- **老存档**第一次用新高度加载时，原版会对每个区块报一次
  `Ignoring heightmap data ... size does not match; expected: 43, got: 37`，
  这是高度图按新高度重算的正常提示，只在首次加载出现一次，不影响方块数据；
- 想还原成 384：在存档的 `datapacks/` 里放一份 `data/minecraft/dimension_type/overworld.json`（世界数据包优先级高于模组内置数据）；
- 同一份覆盖也单独放在 [docs/datapack/height768](docs/datapack/height768)（`pack_format` 48），
  没装本模组、或只想给某个存档加高时，把整个 `height768` 文件夹丢进 `saves/<存档>/datapacks/` 即可；
- 原先 372 格高的极光圣殿 / 362 格高的紫环圣殿，现在放在任意地面高度都不会再被"高度越界"拦下。

## 稳健性

| 机制 | 作用 |
|---|---|
| 幂等放置 | 目标格已是同一状态就跳过，重跑只补差量；所以"续建"不需要保存游标 |
| **重启续建**（`BuildJournal`） | 多条并存：每座进行中的建造都写进 `<world>/data/voidprint_pending.dat`，崩溃/关服后下次启动逐条恢复；实测重扫 381 万方块约 2 秒 |
| **空间占位**（`BuildClaims`） | 按石碑占位并检查包围盒重叠：同一片空间只允许一个建造，两个玩家点同一座石碑也只有一个人启动 |
| **覆盖保护** | 动手前抽样 4096 格：目标区域已有大量**与蓝图不一致**的方块时拒绝建造（同款建筑不算，重跑仍可） |
| **卡死取消** | 连续 `stallTimeoutSeconds` 秒没有任何方块写入就取消任务，避免僵尸任务一直占着并发名额 |
| **统一入口**（`SteleRegistry`） | "是不是石碑 / 绑定哪份蓝图"只有这一个判断入口，杜绝再出现"只认某座石碑"导致的静默失败 |
| **启动自检** | 服务端启动逐条打印 `stele → blueprint → dims → status=OK/MISSING`；`/voidprint steles` 可随时复看 |
| **面板反馈** | 蓝图缺失时底行红字 + 两个按钮禁用并带 tooltip；成型被拒会回具体原因，不再静默 |
| **构建期校验**（`verifySteles`） | 九座石碑 + 八个迁移命名空间（289 个方块）+ 3 枚核心 + 7 种仪式之石的 方块状态→模型→贴图 链路、双语语言、蓝图、落点包围盒逐条断言，缺一样就构建失败 |
| **客户端资源自检**（`ClientAssetCheck`） | 进世界后逐命名空间检查 blockstate/model/texture 是否真的在客户端资源里，日志一行点名缺失项（定位"物品正常、放下紫黑"） |
| **调色板预检** | 成型前校验蓝图里每个方块状态都已注册，缺一个就拒绝并列出 id，不会默默填空气 |
| **破坏石碑即取消** | 拆除石碑会取消它发起的建造并释放占位 |
| **客户端补偿** | 建造结束整块重发改动过的区块（两遍），另有 `/voidprint resync` 手动刷新 |

## 蓝图文件（`.bp` v2，兼容读 v1）

v2 在 deflate 流之前放了**明文头部**（`id/name/size/anchor/blocks/palette/sections`），所以面板、投影框、列表命令只读几百字节就能拿到尺寸；v1 文件依旧可读（读头部时会降级为完整解压）。`gradlew convertBlueprints` 可把旧文件批量重写成 v2。

| 蓝图 | 尺寸 | 方块数 | section | 状态 | 文件 |
|---|---|---|---|---|---|
| `aurora_sanctum` | 555×372×207 | 3,814,681 | 3,103 | 33 | 1.35 MiB |
| `lilac_sanctum` | 479×362×67 | 4,749,769 | 2,286 | 66 | 0.53 MiB |
| `ivory_codex` | 389×373×98 | 3,671,027 | 1,869 | 38 | 0.17 MiB |
| `pyre_offering` | 223×347×183 | 2,772,872 | 1,232 | 19 | 0.56 MiB |
| `moon_porcelain` | 279×370×133 | 1,543,937 | 1,511 | 29 | 0.27 MiB |
| `aurea` | 231×384×228 | 1,392,119 | 1,305 | 51 | 0.35 MiB |
| `abyss_tower` | 256×222×280 | 580,066 | 990 | 91 | 0.14 MiB |
| `zenith_crown` | 333×413×321 | 1,735,076 | 1,935 | 27 | 0.21 MiB |
| `frostlight_arena` | 575×314×511 | 4,557,108 | 3,231 | 36 | 0.46 MiB |

稀疏 16³ section + 每节独立调色板（大多 section 只需 4 bit/格），整份文件 deflate 后再存。
格式与读写实现在 `com.voidprint.blueprint`（纯 Java，可脱离游戏运行）。

批量提取（推荐，manifest 驱动 + 逐条断言尺寸/方块数）：

```bat
gradlew.bat extractBlueprints -Pmanifest="D:\Agnet_all\1.21.1 mod\Agnet_5\二期多方块\blueprints.tsv"
```

单份提取：

```bat
gradlew.bat extractBlueprint -Pextract.save="D:\path\to\save.zip" -Pextract.id=my_blueprint ^
  -Pextract.name="My Blueprint" -Pextract.expectBlocks=1234 -Pextract.expectDims=100x200x50
```

大世界提取建筑时用 `-Pextract.clip=x1,y1,z1,x2,y2,z2` 只取指定长方体（先 `probeSave` 看分布）。
工具会遍历 Anvil 区块、求非空气包围盒、把锚点定在"最低层正中外围"，写出
`src/main/resources/data/voidprint/blueprints/<id>.bp` 并自动重写 `index.txt`。
校验已有文件：`gradlew.bat extractBlueprint -Pextract.verify=<path to .bp>`。

## 新增石碑

一条命令生成资源，加一行规格即可注册；完整流程见 [docs/ADDING_A_STELE.md](docs/ADDING_A_STELE.md)。

```bat
gradlew.bat newStele -Pstele.specs="my_stele:my_blueprint:7:E8E2D6:C9A24A"
```

## 自检与校验

```bat
gradlew.bat verifyCore        :: 蓝图格式往返 / 四向旋转 / 锚点 / 损坏文件拒绝 / 石碑清单不变量
gradlew.bat verifySteles      :: 八座石碑的资源 / 模型贴图 / 双语语言 / 蓝图 / 落点包围盒
gradlew.bat probeBlueprint    :: 每座石碑的蓝图尺寸与四向落点包围盒
gradlew.bat probeSave -Psave="<存档目录或 zip>"   :: 不开游戏统计方块分布与包围盒（判断建筑范围）
gradlew.bat anvilToStructure  -Psave=<...> -Pid=<id> [-Pclip=x1,y1,z1,x2,y2,z2] [-Pout=...]
gradlew.bat structureToBlueprint -Pin=<structure.nbt> -Pid=<蓝图 id> [-Pbpname="显示名"]
```

探针支持过滤：

```bat
gradlew.bat probeBlueprint -Pprobe.id=echo_stele -Pprobe.stele=100,64,200 -Pprobe.facing=NORTH
```

```
echo_stele  lilac_sanctum  紫环圣殿 · 回响召名仪式  479x362x67  4749769 blocks  sections=3450  states=66
    facing north anchor=0, 63, 1   box x=-239..239 y=64..425 z=-11..55
```

## 迁移的方块

七个命名空间、272 个方块，逐项对齐各自原模组的属性链（详见 [docs/BUILDINGS.md](docs/BUILDINGS.md)）：

| 命名空间 | 数量 | 属性档案 | 来源 |
|---|---|---|---|
| `aurorasanctum` | 32 | `AURORA` | 沉釜熬炼仪式群 |
| `lilac_sanctum` | 69 | `LILAC_SANCTUM` | 回响召名仪式 |
| `ivorycodex` | 37 | `IVORY_CODEX` | 亡者名册仪式 |
| `lilacsanctum` | 18 | `LILACSANCTUM_PYRE` | 燔祭献火仪式 |
| `moonporcelain` | 28 | `MOON_PORCELAIN` | 苦艾浸渍仪式 |
| `aureate` | 52 | `AUREATE` | 长明守火仪式 |
| `ritual` | 18 | `RITUAL` | 刻咒仪式（柱状/透明方块按 kind 列注册） |

材质表在 `src/main/resources/materials/<namespace>.tsv`（`name<TAB>light<TAB>profile`），
档案在 `com.voidprint.migrate.BlockProfile`，导入脚本 `tools/import_mod_assets.py`。
方块状态 / 模型 / 贴图 / 掉落表全部原样打包，命名空间保持原值，所以原存档零改动加载。
缺掉落表的两份（律条造物 24、长明守火 52）已按"掉自己"补齐。

## 结构

```
com.voidprint
├─ stele/          SteleSpec / SteleCatalog（规格表）/ SteleRegistry / 方块 / 方块实体 / 几何
├─ migrate/        BlockProfile（属性档案）/ MaterialCatalog / Migration / MigrationCatalog
├─ aurora/ lilac/ + assets 各命名空间：迁移方块的资源（按原模组命名空间）
├─ blueprint/      蓝图格式、锚点/旋转变换、状态映射、蓝图库（核心为纯 Java）
├─ placement/      分区块流式放置、tick 预算、section 批量发包、TPS 保护、占位、重启续建、区块重发
├─ net/            SteleBuildPayload（面板"成型"→服务端）
├─ command/ server/ config/  命令（含 /voidprint steles）、启动自检、配置
├─ client/         石碑面板、包围盒预览渲染、UI 自测钩子
├─ debug/          PlacementBenchmark（无玩家复现性能）
└─ tools/          NBT/Anvil 读取、提取器、批量提取、探针、verifySteles、newStele
```



## 多人服务器（无头专用服务器）

**服务端只跑逻辑，客户端类在服务端不可加载**（`ClientEvents`/`StelePreview`/`SteleScreen` 等均为
`@EventBusSubscriber(value = Dist.CLIENT)` 或 `@OnlyIn(Dist.CLIENT)`，`RuntimeDistCleaner` 会拒绝在
`DEDICATED_SERVER` 加载它们）。网络只有一个 serverbound 包（面板"成型"），handler 走
`context.enqueueWork` 回主线程，且**重新校验**玩家权限、方块是否为石碑、蓝图是否存在、区块是否加载。

### 并发与公平

| 机制 | 行为 |
|---|---|
| 权限 | `requirePermission`（默认 true）要求 `hasPermissions(2)` |
| 单玩家 | 同一玩家同时只能有一个作业（重复点击给"正在建造"） |
| 全局并发 | `maxConcurrentJobs`（默认 1，可调到 8） |
| 占位 | 按「石碑方块 + 包围盒」登记，重叠作业直接被拒（提示冲突石碑坐标） |
| 覆盖保护 | 抽样 4096 格，与蓝图不一致的方块超过 `overwriteThresholdPercent` 就拒绝，避免铲平别人的建筑 |
| 每 tick 预算 | **所有作业共享一份** `msPerTick`（默认 8 ms）+ `maxBlocksPerTick`（默认 16000）；起始作业按 tick 轮转，预算耗尽时不会被饿死 |
| 卡顿保护 | `autoPauseOnLag` + `tpsFloor`（默认 19.0）：TPS 掉到阈值以下就暂停推进 |
| 离线 | `continueWhenOwnerOffline`（默认 true）：玩家下线作业继续；进度消息只发给在线 owner |
| 进度提示 | action bar，每 10 tick 一次，不刷聊天栏 |
| 区块同步 | 作业完成/取消后按区块重发给**追踪该区块的所有玩家**，不是只发给 owner |
| 重启 | 每个作业写一条 `BuildJournal` 记录，启动时全部恢复（实测两个并发作业重启后都被 resume） |

### 无头冒烟测试

```bat
echo smoke > run\voidprint-smoke.flag
gradlew.bat runServer
```

标记文件存在时，服务器启动后会自己跑一遍多人场景检查，然后 `halt`：

```
[smoke] ok   running on a dedicated (headless) server
[smoke] ok   client-only classes are not loadable on the dedicated server
[smoke] ok   v2 header readable on server
[smoke] ok   v2 payload readable on server
[smoke] ok   metadata path does not keep section data
[smoke] ok   ritual:sanctum void dimension is available
[smoke] ok   blueprint loaded for the smoke jobs
[smoke] ok   previous jobs/journal cleared
[smoke] ok   first claim accepted
[smoke] ok   duplicate claim on the same stele is rejected
[smoke] ok   overlapping claim is rejected
[smoke] ok   disjoint claim accepted
[smoke] ok   two jobs registered concurrently
[smoke] ok   both jobs advanced: A=348 B=868 blocks processed
[smoke] ok   jobs cleared after cancel
[smoke] ok   claims released after cancel
[smoke] PASS headless multiplayer smoke test
```

### 多人服推荐配置

```toml
# config/voidprint-server.toml
msPerTick = 8              # 所有作业共享的每 tick 时间预算
maxBlocksPerTick = 16000
maxConcurrentJobs = 1      # 大型建筑建议保持 1；小建筑可 2–3
tpsFloor = 19.0            # 低于此 TPS 自动暂停推进
requirePermission = true   # 只有 OP 能成型
```

## 内存占用

蓝图**不做数据级缓存**：只在真正要用的时候读一次，用完由调用方丢弃。

| 路径 | 内存 | 耗时 |
|---|---|---|
| 面板 / 投影框 / 尺寸同步 / 列表命令 → 读**头部**（v2 明文头） | 每份几百字节，8 份合计 < 2 KB | **0–2 ms** |
| 成型 / 审计 → 完整读入 section 数据 | 单份 1.9–6.1 MB 数据，堆峰值 **≈6 MB**，作业结束即可回收 | 38–118 ms |
| 八份全用过之后（假如都保留） | 27.8 MB 数据 / ≈41 MB 堆 | —— **但实际不会发生**，见下 |

实测（`gradlew memoryReport`）：

```
mode=header-only : 8 份头部 read=0–2ms，heapDelta=0MB，cached headers=8
mode=full        : 单份 load=38–118ms，sectionData 合计 27.80MB（仅当全部保留时），
                   peak during one load ≈ 6MB，GC 后堆回到 13MB（工具基线）
```

也就是说：**常驻 = 0 MB（只剩几 KB 头部），峰值 = 成型时那一份蓝图 ≈6 MB**，成型结束、作业对象释放后即可被 GC 回收。

- v2 格式把头部（id/名称/尺寸/锚点/方块数/调色板规模）放在 deflate 流之前，读头部不解压 section：
  `magic "VBP2" | u16 version | u32 headerLength | header | deflate(负载)`；v1 旧文件仍可读（降级为完整读取）。
- `/voidprint reload` 清掉头部缓存并回报数量；section 数据本来就不缓存。
- 成型过程中的额外内存有界：`pendingChanges` 超过 64 个 section 立刻刷包（每节 ≤4096 个 short），
  区块票据上限 = 占地区块列数（万物成灰 1296 个 `long`）。
- 真正吃内存的是**成型时被加载的区块本身**：563×563 要拉 1296 个区块列。空域维度里很小；
  实心地形世界每列几百 KB 量级。服务端建议 `-Xmx`：小服 2 GB，300 万格以上 + 实心地形维度 3–4 GB。

自测：`gradlew memoryReport`（完整读入路径）、`gradlew memoryReport -Ppeek=true`（只读头部路径）。

## 性能

3,814,681 方块在专用服务器（虚空世界、8ms/tick 预算）一次到底：**12.7 秒**，平均 tick 3.72 ms，
峰值平均 tick 30 ms（只出现在开头的区块加载阶段）。完整数据与复现方法见 [docs/PERFORMANCE.md](docs/PERFORMANCE.md)。

## 已知边界

- 蓝图只包含方块状态；方块实体 / 实体 / 容器内容不在 v1 范围。
- 取消没有回滚，重放是幂等的（相同状态直接跳过）；对已建成的区域再点「成型」会空跑一遍（约 13 秒）。
- 面板底图沿用虚空石碑的 176×100 面板（原模组 `void_stele_panel.png` 缩放），按钮与文字由本模组绘制。
