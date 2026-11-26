# 新增一座仪式石碑

目标：加一座石碑 = **1 行规格 + 资源 + 1 份蓝图**，不改预览 / 成型 / 网络 / 命令代码。

下面以"某座新建筑 `xxx`"为例，全部命令都在 `Voidprint/` 目录下执行。

## 0. 先看现有清单

```bat
gradlew verifySteles      :: 当前 8 座石碑的资源/语言/蓝图/落点是否齐全
gradlew probeBlueprint    :: 每座石碑的蓝图尺寸与四向落点
```

## 1. 迁移原模组方块（如果建筑用了专属方块）

1. 把原模组 jar 和存档 zip 放进 `二期多方块/<建筑目录>/`（存档名固定为 `Java 1.21.1 地图存档.zip`）。
2. 用 `tools/import_mod_assets.py` 导入资源、生成材质表与缺失的掉落表（脚本顶部 `MODS` 列表加一行）：

   ```bat
   python tools\import_mod_assets.py
   ```

   产物：
   - `src/main/resources/assets/<namespace>/**`、`data/<namespace>/**`（方块状态、模型、贴图、掉落表）；
   - `src/main/resources/materials/<namespace>.tsv`（`name<TAB>light<TAB>profile`）；
   - 缺失的掉落表自动补成"掉自己"；`data/minecraft/tags/**` 做并集合并。
3. 确认属性档案与原始模组一致：`com.voidprint.migrate.BlockProfile`（每档都对应一次 `javap -c` 实测的
   `strength / sound / lightLevel / requiresCorrectToolForDrops / emissiveRendering` 组合）。
   新模组的属性组合不一样时，在枚举里加一档，并在材质表第三列引用它。
4. 在 `com.voidprint.migrate.MigrationCatalog` 里加一行：

   ```java
   new Migration.Spec("<namespace>", "/materials/<namespace>.tsv", null, null),
   ```

   第三个参数非 null 表示建专属创造页（标题翻译键），第四个是图标方块名；否则物品进 `minecraft:building_blocks`。

## 2. 提取蓝图

1. 在 `二期多方块/blueprints.tsv` 加一行：

   ```
   <建筑目录>	<blueprintId>	<显示名>	<宽x高x深 或 ?>	<方块数 或 ?>
   ```

2. 运行：

   ```bat
   gradlew extractBlueprints -Pmanifest="D:\Agnet_all\1.21.1 mod\Agnet_5\二期多方块\blueprints.tsv"
   ```

   首次可以把后两列写 `?`，跑完把实测值回填 —— 之后再跑就会逐条断言尺寸与方块数。
   产物 `data/voidprint/blueprints/<blueprintId>.bp` 与自动重写的 `index.txt`。

## 3. 生成石碑资源

```bat
gradlew newStele -Pstele.specs="xxx_stele:xxx_blueprint:7:E8E2D6:C9A24A"
```

规格格式：`方块id:蓝图id:光照:碑体色(hex):点缀色(hex)`，分号分隔可一次生成多座。

生成：`blockstates/<id>.json`（facing 四向）、`models/block/<id>.json`、`models/item/<id>.json`、
`data/voidprint/loot_table/blocks/<id>.json`、`textures/block/<id>_{front,side,top}.png`。

## 4. 注册石碑（唯一需要手改的一行）

`com.voidprint.stele.SteleCatalog.SPECS` 追加：

```java
new SteleSpec("xxx_stele", "xxx_blueprint", 7),
```

同时在 `assets/voidprint/lang/zh_cn.json` 与 `en_us.json` 各加一条：

```json
"block.voidprint.xxx_stele": "XXX 仪式石碑"
```

## 5. 校验

```bat
gradlew build verifyCore verifySteles probeBlueprint
```

`verifySteles` 会逐条检查：方块状态/模型/物品模型/掉落表存在、模型引用的贴图存在、双语语言键存在、
蓝图在 `index.txt` 且可读、四向落点包围盒尺寸与 Y 范围合法。

## 6. 进游戏验收

- 创造页「虚空蓝图」里应出现新石碑；放下时**正面朝向玩家**，建筑落在背面；
- 右击 → 面板标题是方块名、底行是 `蓝图id 宽×高×深`；
- 「预览」画线框、「成型」一次建完；占位重叠会被拒绝；拆石碑会取消建造；
- 服务端日志应出现两行：
  ```
  [stele] xxx_stele → xxx_blueprint 123x456x78 (…) status=OK
  Registered N architecture blocks in namespace 'xxx' (/materials/xxx.tsv)
  ```

## 排错

| 现象 | 原因 |
|---|---|
| 面板红字「缺少蓝图」 | 蓝图 id 拼错 / `index.txt` 未包含 / `.bp` 损坏 → `verifySteles` 会指出 |
| 两个按钮禁用但无红字 | 只在缺蓝图时禁用；先跑 `verifySteles` |
| 成型无反应且动作栏提示「需要管理员权限」 | `requirePermission` 默认 true，给 OP 或改配置 |
| 启动时 `IllegalStateException: duplicate stele block id` | 规格表里 blockId 重复 |
| 启动时 `material table is missing` | 材质表路径与 `MigrationCatalog` 不一致 |
