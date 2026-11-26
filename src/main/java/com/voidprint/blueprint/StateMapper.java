package com.voidprint.blueprint;

import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.slf4j.Logger;

import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** 蓝图里的状态键 {@code ns:path[prop=value]} 与运行时 {@link BlockState} 的互转。 */
public final class StateMapper {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Map<String, BlockState> CACHE = new ConcurrentHashMap<>();
    private static final Set<String> WARNED = new HashSet<>();

    private StateMapper() {
    }

    public static BlockState get(String stateKey) {
        BlockState cached = CACHE.get(stateKey);
        if (cached != null) {
            return cached;
        }
        BlockState resolved = resolve(stateKey);
        CACHE.put(stateKey, resolved);
        return resolved;
    }

    /** 蓝图里的方块 id 是否已在注册表里（属性缺失不算，只有整个方块缺失才算）。 */
    public static boolean blockExists(String stateKey) {
        int bracket = stateKey.indexOf('[');
        String name = bracket < 0 ? stateKey : stateKey.substring(0, bracket);
        ResourceLocation id;
        try {
            id = ResourceLocation.parse(name);
        } catch (RuntimeException ex) {
            return false;
        }
        return BuiltInRegistries.BLOCK.getOptional(id).isPresent();
    }

    private static BlockState resolve(String stateKey) {
        int bracket = stateKey.indexOf('[');
        String name = bracket < 0 ? stateKey : stateKey.substring(0, bracket);
        ResourceLocation id;
        try {
            id = ResourceLocation.parse(name);
        } catch (RuntimeException ex) {
            warnOnce(stateKey, "malformed block id");
            return Blocks.AIR.defaultBlockState();
        }
        Optional<Block> blockOptional = BuiltInRegistries.BLOCK.getOptional(id);
        if (blockOptional.isEmpty()) {
            warnOnce(stateKey, "unknown block id");
            return Blocks.AIR.defaultBlockState();
        }
        BlockState state = blockOptional.get().defaultBlockState();
        for (Map.Entry<String, String> entry : StateKey.properties(stateKey).entrySet()) {
            Property<?> property = findProperty(state, entry.getKey());
            if (property == null) {
                warnOnce(stateKey, "unknown property '" + entry.getKey() + "'");
                continue;
            }
            state = apply(state, property, entry.getValue());
        }
        return state;
    }

    private static Property<?> findProperty(BlockState state, String name) {
        for (Property<?> property : state.getProperties()) {
            if (property.getName().equals(name)) {
                return property;
            }
        }
        return null;
    }

    private static <T extends Comparable<T>> BlockState apply(BlockState state, Property<T> property, String rawValue) {
        Optional<T> value = property.getValue(rawValue);
        return value.map(v -> state.setValue(property, v)).orElse(state);
    }

    private static void warnOnce(String stateKey, String reason) {
        if (WARNED.add(stateKey)) {
            LOG.warn("Blueprint state '{}' cannot be resolved ({}); it will be treated as air", stateKey, reason);
        }
    }
}
