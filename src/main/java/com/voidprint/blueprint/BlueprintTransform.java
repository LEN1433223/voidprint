package com.voidprint.blueprint;

/**
 * 锚点 + 四向旋转的坐标变换（纯 Java，可单测）。
 *
 * <p>蓝图局部坐标以 {@code (0,0,0)} 为最低层的最小角，正面朝 {@code -Z}。
 * 锚点 {@code (anchorX, anchorZ)} 是"建筑最底层正中外围"那一格；它对应的世界方块是绑定方块本身，
 * 因此蓝图 {@code y = 0} 层被放到绑定方块上方一格。
 *
 * <p>旋转按玩家朝向取整到四个基本方向：{@code q = (round(yaw / 90) + 2) & 3}，
 * 使蓝图正面（局部 {@code -Z}）指向玩家绑定时所看的方向。
 */
public final class BlueprintTransform {
    private final int anchorX;
    private final int anchorY;
    private final int anchorZ;
    private final int rotation;
    private final int localAnchorX;
    private final int localAnchorZ;
    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;

    public BlueprintTransform(int anchorX, int anchorY, int anchorZ, int rotation, BlueprintHeader blueprint) {
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.anchorZ = anchorZ;
        this.rotation = rotation & 3;
        this.localAnchorX = blueprint.anchorX();
        this.localAnchorZ = blueprint.anchorZ();
        this.sizeX = blueprint.sizeX();
        this.sizeY = blueprint.sizeY();
        this.sizeZ = blueprint.sizeZ();
    }

    public static int rotationFromYaw(float yaw) {
        return (Math.round(yaw / 90.0F) + 2) & 3;
    }

    public int rotation() {
        return rotation;
    }

    public int anchorY() {
        return anchorY;
    }

    public int worldY(int localY) {
        return anchorY + 1 + localY;
    }

    public int worldX(int localX, int localZ) {
        int dx = localX - localAnchorX;
        int dz = localZ - localAnchorZ;
        return switch (rotation) {
            case 1 -> anchorX - dz;
            case 2 -> anchorX - dx;
            case 3 -> anchorX + dz;
            default -> anchorX + dx;
        };
    }

    public int worldZ(int localX, int localZ) {
        int dx = localX - localAnchorX;
        int dz = localZ - localAnchorZ;
        return switch (rotation) {
            case 1 -> anchorZ + dx;
            case 2 -> anchorZ - dz;
            case 3 -> anchorZ - dx;
            default -> anchorZ + dz;
        };
    }

    public int minWorldX() {
        return Math.min(Math.min(worldX(0, 0), worldX(sizeX - 1, 0)),
                Math.min(worldX(0, sizeZ - 1), worldX(sizeX - 1, sizeZ - 1)));
    }

    public int maxWorldX() {
        return Math.max(Math.max(worldX(0, 0), worldX(sizeX - 1, 0)),
                Math.max(worldX(0, sizeZ - 1), worldX(sizeX - 1, sizeZ - 1)));
    }

    public int minWorldZ() {
        return Math.min(Math.min(worldZ(0, 0), worldZ(sizeX - 1, 0)),
                Math.min(worldZ(0, sizeZ - 1), worldZ(sizeX - 1, sizeZ - 1)));
    }

    public int maxWorldZ() {
        return Math.max(Math.max(worldZ(0, 0), worldZ(sizeX - 1, 0)),
                Math.max(worldZ(0, sizeZ - 1), worldZ(sizeX - 1, sizeZ - 1)));
    }

    public int minWorldY() {
        return worldY(0);
    }

    public int maxWorldY() {
        return worldY(sizeY - 1);
    }

    /** 该 section 覆盖的世界区块键（{@link net.minecraft.world.level.ChunkPos#asLong} 编码）。 */
    public long[] chunkKeysOfSection(int sectionX, int sectionY, int sectionZ) {
        int x0 = sectionX << 4;
        int z0 = sectionZ << 4;
        int x1 = Math.min(x0 + 15, sizeX - 1);
        int z1 = Math.min(z0 + 15, sizeZ - 1);
        int cx0 = Math.min(Math.min(worldX(x0, z0), worldX(x1, z0)),
                Math.min(worldX(x0, z1), worldX(x1, z1))) >> 4;
        int cx1 = Math.max(Math.max(worldX(x0, z0), worldX(x1, z0)),
                Math.max(worldX(x0, z1), worldX(x1, z1))) >> 4;
        int cz0 = Math.min(Math.min(worldZ(x0, z0), worldZ(x1, z0)),
                Math.min(worldZ(x0, z1), worldZ(x1, z1))) >> 4;
        int cz1 = Math.max(Math.max(worldZ(x0, z0), worldZ(x1, z0)),
                Math.max(worldZ(x0, z1), worldZ(x1, z1))) >> 4;
        long[] keys = new long[(cx1 - cx0 + 1) * (cz1 - cz0 + 1)];
        int i = 0;
        for (int cx = cx0; cx <= cx1; cx++) {
            for (int cz = cz0; cz <= cz1; cz++) {
                keys[i++] = chunkKey(cx, cz);
            }
        }
        return keys;
    }

    public static long chunkKey(int chunkX, int chunkZ) {
        return (chunkX & 0xFFFFFFFFL) | ((long) chunkZ << 32);
    }

    public static int chunkKeyX(long key) {
        return (int) key;
    }

    public static int chunkKeyZ(long key) {
        return (int) (key >> 32);
    }
}
