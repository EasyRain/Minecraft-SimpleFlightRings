package com.flightring;

import net.minecraft.client.renderer.block.FluidModel;
import net.neoforged.neoforge.client.fluid.FluidTintSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterFluidModelsEvent;

/**
 * 液态星光的客户端渲染（26.x）。
 * <p>
 * 26.x 把流体贴图从 {@code IClientFluidTypeExtensions} 挪到了"模型"这一层：
 * 要在 {@link RegisterFluidModelsEvent} 里注册 {@link FluidModel.Unbaked}（still / flowing /
 * overlay / tint 四个参数）。我们不做彩虹、也不需要染色，所以 overlay 与 tint 都传 null。
 * <p>
 * 动画（星点闪烁、十字浮现）完全由贴图的 {@code .mcmeta} 帧动画实现，没有 shader。
 */
public final class StarlightFluidClient {

    private static final Material STILL = new Material(
            Identifier.fromNamespaceAndPath(FlightRingMod.MODID, "block/liquid_starlight_still"));

    private static final Material FLOWING = new Material(
            Identifier.fromNamespaceAndPath(FlightRingMod.MODID, "block/liquid_starlight_flow"));

    /**
     * tint：按调用方分两套颜色。
     * <p>
     * <b>关键前提</b>（对照 oritech 2.0.0-exp15 才找到）：流体方块必须用
     * {@code Properties.ofFullCopy(Blocks.WATER)}、blockstate 指向
     * {@code minecraft:block/water} —— 只有这样 Xaero 才会采信我们的 tint；
     * 否则它一律退回生物群系水色（这就是之前怎么调颜色都发蓝的原因）。
     * <p>
     * 前提就位后，地图和世界内渲染走的是两条不同的重载，可以分别给色：
     * <ul>
     *   <li><b>世界内渲染</b>（带 FluidState 的重载）：给不透明白 —— tint 是贴图的乘数，
     *       贴图本身已是最终色，白色等于不染色，星点不会被乘暗；</li>
     *   <li><b>地图</b>（带 BlockState 的重载）：给深灰 —— 星液本体是黑底占大头。</li>
     * </ul>
     */
    private static final int WORLD_TINT = 0xFFFFFFFF;

    /**
     * 地图上的颜色：中性深灰（R=G=B，不发紫不偏蓝）。
     * <p>
     * 实测地图像素就是这个值本身 ⇒ 想多深/多浅直接改这里；
     * 注意 Xaero 会做一定提亮，所以给纯黑也会显示成深灰。
     */
    private static final int MAP_TINT = 0xFF262626;

    private static final FluidTintSource STARLIGHT_TINT = new FluidTintSource() {
        @Override
        public int color(FluidState state) {
            return WORLD_TINT;
        }

        @Override
        public int color(BlockState state) {
            return MAP_TINT;
        }

        @Override
        public int colorInWorld(BlockState blockState, BlockAndTintGetter getter, BlockPos pos) {
            return MAP_TINT;
        }

        @Override
        public int colorInWorld(FluidState state, BlockState blockState,
                                BlockAndTintGetter getter, BlockPos pos) {
            return WORLD_TINT;
        }
    };

    private StarlightFluidClient() {
    }

    public static void onRegisterFluidModels(RegisterFluidModelsEvent event) {
        // 源与流动两种流体共用同一套贴图
        // 照抄 oritech：still 与 flowing 用同一个模型，一次 register 把两个流体都登记
        event.register(new FluidModel.Unbaked(STILL, FLOWING, null, STARLIGHT_TINT),
                ModFluids.LIQUID_STARLIGHT, ModFluids.FLOWING_LIQUID_STARLIGHT);
    }
}
