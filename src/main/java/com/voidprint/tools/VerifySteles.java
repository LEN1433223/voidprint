package com.voidprint.tools;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.voidprint.blueprint.Blueprint;
import com.voidprint.blueprint.BlueprintLibrary;
import com.voidprint.blueprint.BlueprintTransform;
import com.voidprint.stele.RitualSteleGeometry;
import com.voidprint.stele.SteleCatalog;
import com.voidprint.stele.SteleSpec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 构建期校验：每座石碑都必须"资源齐、语言齐、蓝图可读、落点合法"。
 *
 * <p>纯资源 + 纯数据检查，不启动游戏：
 * <pre>
 * gradlew verifySteles
 * </pre>
 * 任何一条不满足都以非零退出码结束，把"加石碑忘了贴图 / 忘了语言 / 蓝图 id 写错"挡在发版之前。
 */
public final class VerifySteles {
    private static final String ASSET_ROOT = "assets/voidprint/";
    private static final String LANG_EN = "assets/voidprint/lang/en_us.json";
    private static final String LANG_ZH = "assets/voidprint/lang/zh_cn.json";

    private VerifySteles() {
    }

    public static void main(String[] args) throws Exception {
        JsonObject en = readJson(LANG_EN);
        JsonObject zh = readJson(LANG_ZH);
        List<String> failures = new ArrayList<>();
        Set<String> blockIds = new HashSet<>();
        Set<String> blueprintIds = new HashSet<>();

        for (SteleSpec spec : SteleCatalog.SPECS) {
            String id = spec.blockId();
            List<String> problems = new ArrayList<>();
            if (!blockIds.add(id)) {
                problems.add("duplicate block id");
            }
            if (!blueprintIds.add(spec.blueprintId())) {
                problems.add("blueprint id reused by another stele: " + spec.blueprintId());
            }
            List<String> blockProblems = new ArrayList<>();
            // 方块状态必须能解析、能指向存在的模型、模型的贴图必须存在（"物品正常、放下紫黑"就是这里漏了）
            JsonObject state = checkResource(ASSET_ROOT + "blockstates/" + id + ".json", blockProblems);
            if (state != null) {
                List<String> modelRefs = collectModels(state);
                if (modelRefs.isEmpty()) {
                    blockProblems.add("blockstate references no model");
                }
                for (String modelRef : modelRefs) {
                    JsonObject modelJson = checkResource(modelPath(modelRef), blockProblems);
                    if (modelJson != null) {
                        checkModelTextures(modelJson, blockProblems);
                    }
                }
            }
            JsonObject itemModel = checkResource(ASSET_ROOT + "models/item/" + id + ".json", blockProblems);
            if (itemModel != null && itemModel.has("parent")) {
                checkResource(modelPath(itemModel.get("parent").getAsString()), blockProblems);
            }
            checkExists("data/voidprint/loot_table/blocks/" + id + ".json", blockProblems);
            problems.addAll(blockProblems);
            String key = "block.voidprint." + id;
            if (!en.has(key) || en.get(key).getAsString().isBlank()) {
                problems.add("missing lang key " + key + " in en_us");
            }
            if (!zh.has(key) || zh.get(key).getAsString().isBlank()) {
                problems.add("missing lang key " + key + " in zh_cn");
            }

            Blueprint blueprint = BlueprintLibrary.get(spec.blueprintId());
            String status;
            if (blueprint == null) {
                problems.add("blueprint not loadable: " + spec.blueprintId()
                        + " (check data/voidprint/blueprints/index.txt)");
                status = "MISSING";
            } else {
                status = blueprint.sizeX() + "x" + blueprint.sizeY() + "x" + blueprint.sizeZ()
                        + " " + blueprint.blockCount() + " blocks";
                checkPlacement(spec, blueprint, problems);
            }

            if (problems.isEmpty()) {
                System.out.printf(Locale.ROOT, "%-18s light=%-2d %-18s %s%n", id, spec.light(), spec.blueprintId(), status);
            } else {
                failures.addAll(problems.stream().map(p -> id + ": " + p).toList());
                System.out.printf(Locale.ROOT, "%-18s FAILED%n", id);
                problems.forEach(p -> System.out.println("    - " + p));
            }
        }

        int migrationProblems = auditMigratedNamespaces(failures);
        int coreProblems = auditCores(en, zh, failures);
        int stoneProblems = auditStones(en, zh, failures);
        int total = failures.size() + migrationProblems + coreProblems + stoneProblems;

        System.out.printf(Locale.ROOT,
                "%n[verifySteles] %d stele(s), %d migrated namespace(s), %d core(s), %d stone(s), %d problem(s)%n",
                SteleCatalog.SPECS.size(), com.voidprint.migrate.MigrationCatalog.ALL.size(),
                com.voidprint.core.CoreCatalog.TIERS.size(),
                com.voidprint.stone.RitualStone.values().length, total);
        if (!failures.isEmpty() || migrationProblems > 0 || coreProblems > 0 || stoneProblems > 0) {
            throw new IllegalStateException("verifySteles failed with " + total + " problem(s)");
        }
    }

    /** 七种仪式之石：方块状态可解析、模型贴图齐全、动画 mcmeta 存在、双语语言存在、掉落表存在。 */
    private static int auditStones(JsonObject en, JsonObject zh, List<String> failures) {
        int problems = 0;
        for (com.voidprint.stone.RitualStone stone : com.voidprint.stone.RitualStone.values()) {
            String id = stone.blockId();
            List<String> issues = new ArrayList<>();
            JsonObject state = checkResource(ASSET_ROOT + "blockstates/" + id + ".json", issues);
            if (state != null) {
                List<String> modelRefs = collectModels(state);
                if (modelRefs.isEmpty()) {
                    issues.add("blockstate references no model");
                }
                for (String modelRef : modelRefs) {
                    JsonObject model = checkResource(modelPath(modelRef), issues);
                    if (model != null) {
                        checkModelTextures(model, issues);
                    }
                }
            }
            checkResource(ASSET_ROOT + "models/item/" + id + ".json", issues);
            checkExists("assets/voidprint/textures/block/" + id + ".png.mcmeta", issues);
            checkExists("data/voidprint/loot_table/blocks/" + id + ".json", issues);
            String key = "block.voidprint." + id;
            if (!en.has(key) || en.get(key).getAsString().isBlank()) {
                issues.add("missing lang key " + key + " in en_us");
            }
            if (!zh.has(key) || zh.get(key).getAsString().isBlank()) {
                issues.add("missing lang key " + key + " in zh_cn");
            }
            if (issues.isEmpty()) {
                System.out.printf(Locale.ROOT, "%-18s light=%-2d animated stone OK%n", id, stone.light());
            } else {
                problems += issues.size();
                failures.addAll(issues.stream().map(p -> id + ": " + p).toList());
                System.out.printf(Locale.ROOT, "%-18s FAILED%n", id);
                issues.forEach(p -> System.out.println("    - " + p));
            }
        }
        return problems;
    }

    /** 三枚魔能核心：方块状态可解析、模型贴图齐全、动画 mcmeta 存在、双语语言存在、掉落表存在。 */
    private static int auditCores(JsonObject en, JsonObject zh, List<String> failures) {
        int problems = 0;
        for (com.voidprint.core.CoreTier tier : com.voidprint.core.CoreCatalog.TIERS) {
            String id = tier.blockId();
            List<String> issues = new ArrayList<>();
            JsonObject state = checkResource(ASSET_ROOT + "blockstates/" + id + ".json", issues);
            if (state != null) {
                List<String> modelRefs = collectModels(state);
                if (modelRefs.isEmpty()) {
                    issues.add("blockstate references no model");
                }
                for (String modelRef : modelRefs) {
                    JsonObject model = checkResource(modelPath(modelRef), issues);
                    if (model != null) {
                        checkModelTextures(model, issues);
                    }
                }
            }
            checkResource(ASSET_ROOT + "models/item/" + id + ".json", issues);
            checkExists("assets/voidprint/textures/block/" + id + ".png.mcmeta", issues);
            checkExists("data/voidprint/loot_table/blocks/" + id + ".json", issues);
            String key = "block.voidprint." + id;
            if (!en.has(key) || en.get(key).getAsString().isBlank()) {
                issues.add("missing lang key " + key + " in en_us");
            }
            if (!zh.has(key) || zh.get(key).getAsString().isBlank()) {
                issues.add("missing lang key " + key + " in zh_cn");
            }
            if (issues.isEmpty()) {
                System.out.printf(Locale.ROOT, "%-18s light=%-2d unbreakable animated core OK%n", id, tier.light());
            } else {
                problems += issues.size();
                failures.addAll(issues.stream().map(p -> id + ": " + p).toList());
                System.out.printf(Locale.ROOT, "%-18s FAILED%n", id);
                issues.forEach(p -> System.out.println("    - " + p));
            }
        }
        return problems;
    }

    /**
     * 迁移命名空间的整包资源审计：材质表里每个方块都要有 方块状态 → 模型 → 贴图 的完整链路。
     *
     * <p>这是"进游戏看到紫黑方块"那类问题的构建期防线：模型文件缺失、贴图缺失、
     * {@code #alias} 悬空、点名到具体方块与文件。
     */
    private static int auditMigratedNamespaces(List<String> failures) {
        int problems = 0;
        for (com.voidprint.migrate.Migration.Spec spec : com.voidprint.migrate.MigrationCatalog.ALL) {
            List<String> materials;
            try {
                materials = com.voidprint.migrate.Migration.names(spec.tablePath());
            } catch (RuntimeException ex) {
                failures.add(spec.namespace() + ": unreadable material table " + spec.tablePath());
                problems++;
                continue;
            }
            int checked = 0;
            for (String block : materials) {
                String statePath = "assets/" + spec.namespace() + "/blockstates/" + block + ".json";
                List<String> blockProblems = new ArrayList<>();
                JsonObject state = checkResource(statePath, blockProblems);
                if (state != null) {
                    for (String model : collectModels(state)) {
                        JsonObject modelJson = checkResource(modelPath(model), blockProblems);
                        if (modelJson != null) {
                            checkModelTextures(modelJson, blockProblems);
                        }
                    }
                }
                checked++;
                if (!blockProblems.isEmpty()) {
                    problems += blockProblems.size();
                    failures.addAll(blockProblems.stream()
                            .map(p -> spec.namespace() + ":" + block + ": " + p).toList());
                }
            }
            System.out.printf(Locale.ROOT, "%-18s %d block(s) audited%n", spec.namespace(), checked);
        }
        return problems;
    }

    private static List<String> collectModels(JsonObject state) {
        List<String> models = new ArrayList<>();
        if (state.has("variants")) {
            for (var variant : state.getAsJsonObject("variants").asMap().values()) {
                collectModelRefs(variant, models);
            }
        }
        if (state.has("multipart")) {
            for (var part : state.getAsJsonArray("multipart")) {
                if (part.isJsonObject() && part.getAsJsonObject().has("apply")) {
                    collectModelRefs(part.getAsJsonObject().get("apply"), models);
                }
            }
        }
        return models;
    }

    private static void collectModelRefs(com.google.gson.JsonElement element, List<String> models) {
        if (element.isJsonArray()) {
            for (var entry : element.getAsJsonArray()) {
                collectModelRefs(entry, models);
            }
            return;
        }
        if (element.isJsonObject() && element.getAsJsonObject().has("model")) {
            models.add(element.getAsJsonObject().get("model").getAsString());
        }
    }

    private static String modelPath(String reference) {
        String ns = reference.contains(":") ? reference.substring(0, reference.indexOf(':')) : "minecraft";
        String path = reference.contains(":") ? reference.substring(reference.indexOf(':') + 1) : reference;
        return "assets/" + ns + "/models/" + path + ".json";
    }


    private static void checkExists(String path, List<String> problems) {
        if (VerifySteles.class.getClassLoader().getResource(path) == null) {
            problems.add("missing resource " + path);
        }
    }


    private static JsonObject checkResource(String path, List<String> problems) {
        try (InputStream in = VerifySteles.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                problems.add("missing resource " + path);
                return null;
            }
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException ex) {
            problems.add("unreadable " + path + ": " + ex.getMessage());
            return null;
        }
    }

    /** 模型引用的每张贴图都必须存在（支持 {@code #alias} 与命名空间补全）。 */
    private static void checkModelTextures(JsonObject model, List<String> problems) {
        if (!model.has("textures")) {
            problems.add("block model has no textures");
            return;
        }
        JsonObject textures = model.getAsJsonObject("textures");
        for (String key : textures.keySet()) {
            String value = textures.get(key).getAsString();
            if (value.startsWith("#")) {
                if (!textures.has(value.substring(1))) {
                    problems.add("model texture alias " + value + " is undefined");
                }
                continue;
            }
            String path = texturePath(value);
            if (VerifySteles.class.getClassLoader().getResource(path) == null) {
                problems.add("missing texture " + path + " (from " + key + ")");
            }
        }
    }

    private static String texturePath(String reference) {
        String full = reference.contains(":") ? reference : "minecraft:" + reference;
        String namespace = full.substring(0, full.indexOf(':'));
        String path = full.substring(full.indexOf(':') + 1);
        return "assets/" + namespace + "/textures/" + path + ".png";
    }

    private static void checkPlacement(SteleSpec spec, Blueprint blueprint, List<String> problems) {
        BlockPos stele = new BlockPos(0, 64, 0);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            BlueprintTransform transform = RitualSteleGeometry.transform(stele, facing, blueprint.header());
            int spanX = transform.maxWorldX() - transform.minWorldX() + 1;
            int spanZ = transform.maxWorldZ() - transform.minWorldZ() + 1;
            boolean rotated = facing == Direction.EAST || facing == Direction.WEST;
            int expectedX = rotated ? blueprint.sizeZ() : blueprint.sizeX();
            int expectedZ = rotated ? blueprint.sizeX() : blueprint.sizeZ();
            if (spanX != expectedX || spanZ != expectedZ) {
                problems.add("facing " + facing + " span " + spanX + "x" + spanZ
                        + " != expected " + expectedX + "x" + expectedZ);
            }
            if (transform.minWorldY() < -2032 || transform.maxWorldY() >= 2032) {
                problems.add("facing " + facing + " Y range out of world limits: "
                        + transform.minWorldY() + ".." + transform.maxWorldY());
            }
        }
    }

    private static JsonObject readJson(String path) throws IOException {
        try (InputStream in = VerifySteles.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IOException("missing " + path);
            }
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
