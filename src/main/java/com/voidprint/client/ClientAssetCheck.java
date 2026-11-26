package com.voidprint.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.voidprint.Voidprint;
import com.voidprint.migrate.Migration;
import com.voidprint.migrate.MigrationCatalog;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

/**
 * 客户端资源自检（每次进世界跑一次，只读）。
 *
 * <p>逐命名空间检查迁移方块的 {@code blockstates → models/block → textures} 是否真的在客户端资源里：
 * <ul>
 *   <li>全部存在 → 一行 INFO；</li>
 *   <li>有缺失 → 一行 WARN 列出前几个 id，并把缺失数量写清楚。</li>
 * </ul>
 *
 * <p>这就是"物品栏正常、放下变紫黑方块"的定位器：物品用 item 模型，放下用 blockstate + block 模型，
 * 两者读的是不同的资源；缺哪一类，日志会直接点名。
 */
@OnlyIn(Dist.CLIENT)
public final class ClientAssetCheck {
    private static boolean ran;
    private static boolean pending = true;

    private ClientAssetCheck() {
    }

    /** 每次客户端 tick 调用；进入世界后跑一次，退出世界后重置。 */
    public static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            pending = true;
            return;
        }
        if (!pending) {
            return;
        }
        pending = false;
        if (ran) {
            return;
        }
        ran = true;
        run(minecraft);
    }

    private static void run(Minecraft minecraft) {
        for (Migration.Spec spec : MigrationCatalog.ALL) {
            List<String> materials;
            try {
                materials = Migration.names(spec.tablePath());
            } catch (RuntimeException ex) {
                Voidprint.LOGGER.warn("[assets] {}: cannot read material table {} ({})",
                        spec.namespace(), spec.tablePath(), ex.getMessage());
                continue;
            }
            List<String> missing = new java.util.ArrayList<>();
            int checked = 0;
            for (String block : materials) {
                checked++;
                String statePath = "assets/" + spec.namespace() + "/blockstates/" + block + ".json";
                Optional<Resource> state = resource(minecraft, statePath);
                if (state.isEmpty()) {
                    missing.add("blockstate " + block);
                    continue;
                }
                JsonObject stateJson = parse(state.get());
                if (stateJson == null) {
                    missing.add("blockstate json invalid " + block);
                    continue;
                }
                String model = firstModel(stateJson);
                if (model == null) {
                    missing.add("no model in blockstate " + block);
                    continue;
                }
                String modelPath = modelPath(model);
                Optional<Resource> modelResource = resource(minecraft, modelPath);
                if (modelResource.isEmpty()) {
                    missing.add("model " + model);
                    continue;
                }
                JsonObject modelJson = parse(modelResource.get());
                if (modelJson == null || !modelJson.has("textures")) {
                    continue;
                }
                for (var entry : modelJson.getAsJsonObject("textures").entrySet()) {
                    String value = entry.getValue().getAsString();
                    if (value.startsWith("#")) {
                        continue;
                    }
                    String texturePath = texturePath(value);
                    if (texturePath != null && resource(minecraft, texturePath).isEmpty()) {
                        missing.add("texture " + value + " (" + block + ")");
                    }
                }
            }
            if (missing.isEmpty()) {
                Voidprint.LOGGER.info("[assets] {}: {}/{} block assets present", spec.namespace(), checked, checked);
            } else {
                Voidprint.LOGGER.warn("[assets] {}: {} problem(s) — first: {}",
                        spec.namespace(), missing.size(), missing.subList(0, Math.min(5, missing.size())));
            }
        }
    }

    private static Optional<Resource> resource(Minecraft minecraft, String path) {
        ResourceLocation id = ResourceLocation.tryParse(path);
        if (id == null || minecraft.getResourceManager() == null) {
            return Optional.empty();
        }
        return minecraft.getResourceManager().getResource(id);
    }

    private static JsonObject parse(Resource resource) {
        try (InputStream in = resource.open()) {
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception ex) {
            return null;
        }
    }

    private static String firstModel(JsonObject state) {
        if (state.has("variants")) {
            for (var variant : state.getAsJsonObject("variants").asMap().values()) {
                String found = modelOf(variant);
                if (found != null) {
                    return found;
                }
            }
        }
        if (state.has("multipart")) {
            for (var part : state.getAsJsonArray("multipart")) {
                if (part.isJsonObject() && part.getAsJsonObject().has("apply")) {
                    String found = modelOf(part.getAsJsonObject().get("apply"));
                    if (found != null) {
                        return found;
                    }
                }
            }
        }
        return null;
    }

    private static String modelOf(com.google.gson.JsonElement element) {
        if (element.isJsonArray()) {
            for (var entry : element.getAsJsonArray()) {
                String found = modelOf(entry);
                if (found != null) {
                    return found;
                }
            }
            return null;
        }
        if (element.isJsonObject() && element.getAsJsonObject().has("model")) {
            return element.getAsJsonObject().get("model").getAsString();
        }
        return null;
    }

    private static String modelPath(String reference) {
        String namespace = reference.contains(":") ? reference.substring(0, reference.indexOf(':')) : "minecraft";
        String path = reference.contains(":") ? reference.substring(reference.indexOf(':') + 1) : reference;
        return "assets/" + namespace + "/models/" + path + ".json";
    }

    private static String texturePath(String reference) {
        String namespace = reference.contains(":") ? reference.substring(0, reference.indexOf(':')) : "minecraft";
        String path = reference.contains(":") ? reference.substring(reference.indexOf(':') + 1) : reference;
        return "assets/" + namespace + "/textures/" + path + ".png";
    }
}
