package com.flightring;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * 云屿 —— 主世界高空的漂浮小岛。
 * <p>
 * 形状<b>不再由代码生成</b>：改用结构方块导出的模板
 * {@code data/simpleflightring/structure/cloud_islet.nbt}（用户 2026-11-29 在游戏里搭好的，
 * 11×3×11，云块 + 一个厚云箱子）。这样形状/装饰可以在游戏里直接调，不用改代码重编译。
 * <p>
 * 放置规则：
 * <ul>
 *   <li>只在空中生成（中心点必须是空气），免得云屿贴在山顶或树冠上；</li>
 *   <li>以模板的水平中心为锚点，随机绕 Y 轴旋转 0/90/180/270，让每座岛朝向不同；</li>
 *   <li>放置后把模板里的厚云箱子挂上 {@code simpleflightring:chests/cloud_islet} 战利品表
 *       （结构文件里存的是空箱子，战利品表由代码给，方便以后改表而不用重做结构）。</li>
 * </ul>
 */
public class CloudIsletFeature extends Feature<NoneFeatureConfiguration> {

    private static final ResourceKey<LootTable> LOOT_TABLE = ResourceKey.create(Registries.LOOT_TABLE,
            ResourceLocation.fromNamespaceAndPath(FlightRingMod.MODID, "chests/cloud_islet"));

    /** 结构模板的位置：{@code data/simpleflightring/structure/cloud_islet.nbt}。 */
    private static final ResourceLocation TEMPLATE = ResourceLocation.fromNamespaceAndPath(FlightRingMod.MODID, "cloud_islet");

    public CloudIsletFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();

        // 只在空中生成
        if (!level.isEmptyBlock(origin)) {
            return false;
        }

        StructureTemplateManager manager = level.getLevel().getServer().getStructureManager();
        StructureTemplate template = manager.get(TEMPLATE).orElse(null);
        if (template == null) {
            return false;
        }

        Rotation rotation = Rotation.getRandom(random);
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation);

        // 以模板水平中心为锚点：origin 就是岛的中心
        net.minecraft.core.Vec3i size = template.getSize(rotation);
        BlockPos corner = origin.offset(-size.getX() / 2, 0, -size.getZ() / 2);

        if (!template.placeInWorld(level, corner, corner, settings, random, Block.UPDATE_CLIENTS)) {
            return false;
        }

        // 箱子：模板里是空箱子，这里补战利品表（含朝向随机，因为模板本身不存朝向需求）
        for (StructureTemplate.StructureBlockInfo info
                : template.filterBlocks(corner, settings, ModBlocks.THICK_CLOUD_CHEST.get())) {
            if (level.getBlockEntity(info.pos()) instanceof ChestBlockEntity chest) {
                chest.setLootTable(LOOT_TABLE, random.nextLong());
            }
        }
        return true;
    }
}
