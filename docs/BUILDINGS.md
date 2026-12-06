# 八座建筑 / 八座石碑

全部方块按**原模组命名空间**注册（存档里的方块 id 不需要任何转换），蓝图由对应存档离线提取。

| 建筑 | 石碑方块 | 蓝图 id | 尺寸 X×Y×Z | 方块数 | 迁移命名空间 | 源 jar |
|---|---|---|---|---|---|---|
| 沉釜熬炼仪式群 | `ritual_stele` | `aurora_sanctum` | 555×372×207 | 3,814,681 | `aurorasanctum` (32) | `AuroraSanctum-NeoForge-1.21.1.jar` |
| 回响召名仪式 | `echo_stele` | `lilac_sanctum` | 479×362×67 | 4,749,769 | `lilac_sanctum` (69) | `lilac-sanctum-1.0.0.jar` |
| 亡者名册仪式 | `codex_stele` | `ivory_codex` | 389×373×98 | 3,671,027 | `ivorycodex` (37) | `Ivory-Codex-NeoForge-1.21.1.jar` |
| 燔祭献火仪式 | `pyre_stele` | `pyre_offering` | 223×347×183 | 2,772,872 | `lilacsanctum` (18) | `lilac-sanctum-1.0.0.jar`（燔祭版） |
| 苦艾浸渍仪式 | `porcelain_stele` | `moon_porcelain` | 279×370×133 | 1,543,937 | `moonporcelain` (28) | `moon-porcelain-1.0.0.jar` |
| 长明守火仪式 | `aurea_stele` | `aurea` | 231×384×228 | 1,392,119 | `aureate` (52) | `aureate-1.0.0.jar` |

合计迁移 **272** 个建筑方块，**8** 份蓝图（约 3.6 MiB）。

- 已按需求移除：**万物成灰仪式**（`ash_stele` / `ash_ritual`）与 **律条造物仪式**（`aureole_stele` / `aureole_sanctum`），连同 `aureole` 命名空间的 36 个迁移方块与两份蓝图一起删除。

## 属性档案（逐项对齐原模组字节码）

| 档案 | strength | sound | 额外 |
|---|---|---|---|
| `AURORA` | 1.5 / 6.0 | STONE | 光照 >0 才设置 |
| `LILAC_SANCTUM` | 1.8 / 6.0 | STONE | `requiresCorrectToolForDrops` |
| `IVORY_CODEX` | 1.5 / 6.0 | STONE | — |
| `LILACSANCTUM_PYRE` | 1.45 / 6.0 | 光照 >0 → AMETHYST | — |
| `MOON_PORCELAIN` | 1.75 / 6.0 | STONE | — |
| `AUREATE` | 1.5 / 6.0 | 光照 >0 → AMETHYST | — |

## 注意

- 存档自带的 `resources.zip` 与 jar 资源逐字节一致（4 个存档已比对），因此以 jar 为准；苦艾的云贴图属于存档包，未随模组发布。
## 魔渊仪式（存档「魔渊塔」）

| 项目 | 内容 |
|---|---|
| 石碑 | `voidprint:abyss_stele`（魔渊仪式石碑，光照 10） |
| 蓝图 | `abyss_tower` —「魔渊塔 · 魔渊仪式」 |
| 尺寸 / 方块数 | 256×222×280（X×Y×Z） / 580,066 |
| 来源 | `run/saves/魔渊塔`（普通世界：基岩 -64 / 泥土 -63..-61 / 草方块 -61，建筑在 y=-60..161） |
| 提取方式 | `probeSave` 定位建筑范围 → `extractBlueprint -Pextract.clip=-133,-60,-157,132,161,132` 只取长方体 |
| 方块构成 | 原版调色板：smooth_quartz 209,408、stone_bricks 183,437、calcite 77,287、cut_copper 26,234、purple/cyan/magenta 玻璃、sea_lantern、gold_block 等；另含存档里已有的三枚 `voidprint` 核心 |

建筑的**最低层是 y=-60**（地面上方一层），所以放置时石碑站在 y=-60、建筑向背面展开即可；蓝图锚点为 (128,0,128)（正面正中）。

## 刻咒仪式（存档「Crown of the Zenith · 天顶仪冕」）

| 项目 | 内容 |
|---|---|
| 石碑 | `voidprint:curse_stele`（刻咒仪式石碑，光照 12） |
| 蓝图 | `zenith_crown` —「天顶仪冕 · 刻咒仪式」 |
| 尺寸 / 方块数 | 333×413×321（X×Y×Z） / 1,735,076 |
| 来源 | `Crown-of-the-Zenith.zip` 里的 `Crown of the Zenith` 存档（空域世界）；结构在专用维度 `ritual:sanctum`，中心 (0,430,0)，实测 y=221..633 |
| 方块来源 | 原模组 `ritual`（NeoForge 1.21.1）：18 个建筑方块已迁移，见 `materials/ritual.tsv` |
| 提取方式 | `probeSave`（3205 区块 / 1,735,076 方块 / 全在 ritual 命名空间）→ `extractBlueprint`（只扫 `region/`，无需裁剪） |
| 复核 | `extractBlueprint` 自带校验：333×413×321、1,735,076 方块、1935 段、27 个方块状态、锚点 (166,0,159)、0.21 MiB |

### 迁移要点（原模组有针对性实现，已逐条复刻）

- 属性：`BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(1.3F, 6F)`，并**始终**设置 `lightLevel`；
- 光照表（原源码 switch）：`pale_gold_crystal`/`spike_tip_block` 15、`light_beam_block` 14、`pale_violet_crystal`/`pale_cyan_crystal` 13、`star_glyph_block`/`diamond_glyph_block` 10、三条 `rune_band_*` 8，其余 0；
- 方块类：
  - `RotatedPillarBlock`（6 个）：`rune_band_gold/violet/cyan`、`star_glyph_block`、`diamond_glyph_block`、`spike_block` —— 方块状态带 `axis=x|y|z`，用普通 `Block` 注册会导致这些状态找不到模型；
  - `TransparentBlock` + `noOcclusion()`（4 个）：三色 `pale_*_crystal`、`light_beam_block`；
  - 其余 8 个普通 `Block`；
- 发光效果来自模型的 `neoforge_data`（`block_light: 15`、逐面 `color`、`ambient_occlusion: false`）与 `render_type: minecraft:translucent/cutout`，贴图/模型 1:1 复制，未改动；
- 同时迁移 `data/ritual/dimension/sanctum.json` + `data/ritual/dimension_type/sanctum.json`（空域 flat 维度，建造高度 y=0..1023），服务端启动日志实测 `World height [ritual:sanctum] y=0..1023`。

### 放置提示

建筑高 413 格。主世界（y=-64..703）在 y≈64 的地面放置石碑时，顶部落在 y≈476，余量充足；若放进 `ritual:sanctum` 空域，直接在 y≈220 附近放石碑即可。占地 333×321 = 441 个区块列，远低于 4096 的兜底上限。

## 仪式之石镶嵌位置

七种仪式之石各以 3×3（9 格）镶嵌在对应蓝图的**正面最外层表面**，由 `gradlew inlayStone -Pall=true` 生成、
`-Pseal=true` 补缝（确保没有悬空格）。坐标是蓝图局部坐标（y 自最低层起算，z=0 为正面）。

| 之石 | 蓝图 | 起始层 | 镶嵌格（3×3 的中心） | 替换掉的方块 |
|---|---|---|---|---|
| `refine_stone` 沉炼石 | `aurora_sanctum` | y=2 | x=276..278, z=26 | `aurorasanctum:lantern`（灯带正中） |
| `recall_stone` 回名石 | `lilac_sanctum` | **背面** y=176 | x=238..240, z=60（背面正中的封印盘中心） | `lilac_sanctum:seal_light_04` |
| `epitaph_stone` 亡名石 | `ivory_codex` | y=4 | x=193..195, z=53 | `silver` / `pearl` / `ivory` / `carved_ivory` |
| `pyre_stone` 燔献石 | `pyre_offering` | y=2 | x=110..112, z=0 | `lilacsanctum:ivory_honed` |
| `absinthe_stone` 苦浸石 | `moon_porcelain` | y=3 | x=138..140, z=7 | `moonporcelain:fillet` |
| `ward_stone` 长守石 | `aurea` | y=2 | x=114..116, z=10/13 | `aureate:plinth` / `aureate:coping` |
| `curse_stone` 刻咒石 | `zenith_crown` | y=8 | x=165..167, z=155 | `ritual:rune_band_gold[axis=y]`（符文带正中） |

- 每份蓝图因此多出 9 个方块（例如 `aurora_sanctum` 3,814,681 → 3,814,690）；
- 魔渊塔（`abyss_tower`）来自存档提取、不属于七仪式之一，未镶嵌；
- 七块之石与三枚核心一样**不可破坏**（`strength(-1, 3_600_000)` + `pushReaction(BLOCK)` + 拦截 `BlockEvent.BreakEvent`），
  所以在建筑里镶嵌之后，无论生存还是创造都无法挖掉，只能靠 `/setblock`、`/fill` 移除。

### 回名石的特殊放置

回名石按需求放在 `lilac_sanctum` 的**背面正中心**：
- 位置：蓝图局部 x=238..240（水平正中，anchorX=239）、y=176..178（背面封印盘「seal_light」的垂直中心，
  整座建筑 362 高、封印盘约在 y=160..192）、z=60（背面最外层表面）；
- 生成命令：`gradlew inlayStone -Pbp=lilac_sanctum -Pstone=recall_stone -Pside=back -Py=176`；
- 背面没有空气缝（直接替换封印盘上的实心格），因此不需要 `-Pseal`；
- 正面不再有回名石，`inlayStone -Pall=true` 的 PLAN 也已移除这一项，避免重放时又嵌回正面。

## 魔法竞技场（霜曜圣环 · Frostlight Aureole）

| 项目 | 内容 |
|---|---|
| 石碑 | `voidprint:arena_stele`（竞技石碑，光照 12） |
| 蓝图 | `frostlight_arena` —「霜曜圣环 · 魔法竞技场」 |
| 尺寸 / 方块数 | 575×314×511（X×Y×Z） / 4,557,108 |
| 来源 | `Frostlight-Aureole-World.zip`（空域世界，无地形）；实测 613 区块、包围盒 X=-287..287 / Y=-8..305 / Z=-257..253 |
| 方块来源 | 原模组 `aureole`（NeoForge 1.21.1，modId 与旧「律条造物」相同但方块集合完全不同）：35 个方块已迁移 |
| 提取方式 | `anvilToStructure`（Anvil → 原版 structure `.nbt`，10.03 MiB）→ `structureToBlueprint`（`.nbt` → `.bp`，0.46 MiB） |

### 迁移要点（来自 jar 内 `studio.aureole.Aureole` / `MaterialCatalog` 的字节码）

- 属性链：`Properties.of().mapColor(light>0 ? MapColor.ICE : MapColor.QUARTZ).strength(1.75F, 6.0F)
  .sound(light>0 ? SoundType.AMETHYST : SoundType.STONE).lightLevel(state -> light)`；
- **全部是普通 `Block`**（字节码里 `new Block(properties)`），没有柱状/透明类，blockstates 都是单变体 `""`；
- 35 种材料的亮度：`lancet_blue` 4、`lancet_cerulean` 7、`lancet_ice` 11、`luminous_rib` 14、
  `luminous_heart` 15、`crystal_deep` 6、`crystal_azure` 11、`crystal_cyan` 14、`crystal_pearl` 15、
  `dedication` 4、`opal_paving` 2，其余 24 种为 0；
- **发光表现完全来自模型**：11 种发光材料的模型里每个面都带
  `neoforge_data: {block_light: N, sky_light: N, ambient_occlusion: false}`，并且 `ambientocclusion: false`、
  `shade: false`；模型（含 3 段式柱头/托石/浮雕）与 70 张贴图（`*_side` + `*_end`）1:1 复制，未改动；
- 原模组自带独立创造页 `itemGroup.aureole.materials`（icon = 第 25 项 `luminous_heart`），迁移时一并复刻。

### 放置提示

高 314 格：主世界在 y≈64 地面立碑，顶部落在 y≈377，余量充足；占地 575×511 = 1152 个区块列，低于 4096 上限。
