package com.voidprint.stone;

/**
 * 七种仪式之石：与七座仪式石碑对应的"铺垫"方块。
 *
 * <p>每种石头都有自己的贴图（32×32、12 帧循环动画）、光色、光照等级和粒子语言，
 * 放在建筑里既是装饰也是光源；方块本身可正常破坏（与不可破坏的魔能核心区分）。
 *
 * <table>
 *   <tr><th>方块</th><th>名称</th><th>光照</th><th>粒子语言</th></tr>
 *   <tr><td>refine_stone</td><td>沉炼石</td><td>12</td><td>琥珀火星 + 电火花</td></tr>
 *   <tr><td>recall_stone</td><td>回名石</td><td>10</td><td>紫罗兰回声 + 末地烛光</td></tr>
 *   <tr><td>epitaph_stone</td><td>亡名石</td><td>9</td><td>冷青魂火 + 轻烟</td></tr>
 *   <tr><td>pyre_stone</td><td>燔献石</td><td>13</td><td>烈焰 + 熔岩火星</td></tr>
 *   <tr><td>absinthe_stone</td><td>苦浸石</td><td>8</td><td>苦艾绿雾 + 荧光</td></tr>
 *   <tr><td>ward_stone</td><td>长守石</td><td>14</td><td>暖金烛光 + 火苗</td></tr>
 *   <tr><td>curse_stone</td><td>刻咒石</td><td>11</td><td>咒文电光 + 淡金余烬</td></tr>
 * </table>
 */
public enum RitualStone {
    REFINE("refine_stone", 12),
    RECALL("recall_stone", 10),
    EPITAPH("epitaph_stone", 9),
    PYRE("pyre_stone", 13),
    ABSINTHE("absinthe_stone", 8),
    WARD("ward_stone", 14),
    CURSE("curse_stone", 11);

    private final String blockId;
    private final int light;

    RitualStone(String blockId, int light) {
        this.blockId = blockId;
        this.light = light;
    }

    public String blockId() {
        return blockId;
    }

    public int light() {
        return light;
    }
}
