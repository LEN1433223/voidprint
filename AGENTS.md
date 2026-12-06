# AGENTS.md — 接手本仓库的 AI 先读这个

完整交接文档：`docs/HANDOFF.md`（架构、流程、坑、清单）。这里是硬规则摘要。

## 硬规则（违反即修坏项目）

1. 构建只用 wrapper：`gradlew.bat build`（自动化接口 `mc_gradle`）。不要手工改产物。
2. 提交前必须全绿：`gradlew verifyCore`、`gradlew verifySteles`、`gradlew build`；
   动了成型/服务端逻辑再跑 `gradlew runServer`；需要无头冒烟就先 `echo smoke > run\voidprint-smoke.flag` 再 `gradlew runServer`，服务器自检后自动 halt 并打印 `[smoke] PASS`（详见 `docs/HANDOFF.md` §4）。
3. 注册一律走表：石碑 → `SteleCatalog`；迁移命名空间 → `MigrationCatalog` + `materials/<ns>.tsv`；
   核心/之石 → `CoreCatalog` / `RitualStone`。
4. 蓝图 `.bp` 必须保持 v2（明文头 + deflate 负载）且能读 v1；id/显示名以明文头为准。
5. 石碑几何不要改：`anchor = stele.relative(facing.getOpposite()).below()`，正面 = 局部 `-Z`，
   NORTH/EAST/SOUTH/WEST → 0/90/180/270。
6. 客户端类必须 `@OnlyIn(Dist.CLIENT)` / `@EventBusSubscriber(value = Dist.CLIENT)`，否则无头服务器崩。
7. 不缓存蓝图 section 数据：面板/投影只用 `BlueprintLibrary.header()`，成型才 `get()`。
8. "不可破坏"要四件齐：`strength(-1F, 3_600_000F)` + `pushReaction(BLOCK)` + `isValidSpawn(false)`
   + `CoreProtection` 拦 `BlockEvent.BreakEvent`。
9. 不提交：`build/`、`run/`、`dist/`、任何密钥/token。
10. 中文文本用 Python(UTF-8) 或 write/edit 工具写；PowerShell 5.1 控制台是 GBK，会吞中文。

## 常用命令

```bat
gradlew verifyCore
gradlew verifySteles
gradlew probeBlueprint
gradlew probeSave       -Psave="<世界目录或 zip>"
gradlew extractBlueprint -Pextract.save=... -Pextract.id=... -Pextract.name=... -Pextract.expectBlocks=... -Pextract.expectDims=...
gradlew anvilToStructure -Psave=... -Pid=... [-Pclip=x1,y1,z1,x2,y2,z2] [-Pout=...]
gradlew structureToBlueprint -Pin=<nbt> -Pid=<bp> [-Pbpname="..."]
gradlew newStele        -Pstele.specs=<id>:<blueprint>:<light>:<bodyHex>:<accentHex>
gradlew inlayStone      -Pall=true | -Pbp=<bp> -Pstone=<id> [-Py=..] [-Pside=back] [-Pcenter]
gradlew convertBlueprints
gradlew memoryReport    [-Ppeek=true]
gradlew build
```
