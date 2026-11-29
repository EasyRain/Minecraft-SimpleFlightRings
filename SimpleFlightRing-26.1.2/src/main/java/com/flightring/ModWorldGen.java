package com.flightring;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Worldgen registration for the broken dimension (M2): the island chunk generator, its biome source and
 * the mod's own snow feature. All three are codecs in worldgen registries, so the dimension JSON and
 * the biome modifier JSONs can name them ({@code "type": "simpleflightring:island"},
 * {@code "type": "simpleflightring:broken_snow"}).
 */
public final class ModWorldGen {

    public static final DeferredRegister<MapCodec<? extends BiomeSource>> BIOME_SOURCES =
            DeferredRegister.create(Registries.BIOME_SOURCE, FlightRingMod.MODID);

    public static final DeferredRegister<MapCodec<? extends ChunkGenerator>> CHUNK_GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, FlightRingMod.MODID);

    public static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, FlightRingMod.MODID);

    /** 结构类型注册表（云上村庄用的是自己算高度的 jigsaw 变体）。 */
    public static final DeferredRegister<net.minecraft.world.level.levelgen.structure.StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(net.minecraft.core.registries.Registries.STRUCTURE_TYPE, FlightRingMod.MODID);

    /** 结构件类型注册表（云上村庄的"地基件"：填坑 + 削顶，序列化进 StructureStart 的 Children NBT）。 */
    public static final DeferredRegister<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> STRUCTURE_PIECES =
            DeferredRegister.create(net.minecraft.core.registries.Registries.STRUCTURE_PIECE, FlightRingMod.MODID);

    public static final DeferredHolder<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType,
            net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> CLOUD_FOUNDATION_PIECE =
            STRUCTURE_PIECES.register("cloud_foundation", () ->
                    (net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType.ContextlessType)
                            CloudFoundationPiece::new);

    public static final DeferredHolder<net.minecraft.world.level.levelgen.structure.StructureType<?>,
            net.minecraft.world.level.levelgen.structure.StructureType<CloudVillageStructure>> CLOUD_VILLAGE_TYPE =
            STRUCTURE_TYPES.register("cloud_village", () -> new net.minecraft.world.level.levelgen.structure.StructureType<CloudVillageStructure>() {
                @Override
                public com.mojang.serialization.MapCodec<CloudVillageStructure> codec() {
                    return CloudVillageStructure.CODEC;
                }
            });

    /** {@code simpleflightring:island} biome source: one biome per island, void in between. */
    public static final DeferredHolder<MapCodec<? extends BiomeSource>, MapCodec<? extends BiomeSource>>
            ISLAND_BIOME_SOURCE = BIOME_SOURCES.register("island", () -> BrokenIslandBiomeSource.CODEC);

    /** {@code simpleflightring:island} chunk generator: floating islands, nothing else. */
    public static final DeferredHolder<MapCodec<? extends ChunkGenerator>, MapCodec<? extends ChunkGenerator>>
            ISLAND_GENERATOR = CHUNK_GENERATORS.register("island", () -> BrokenIslandChunkGenerator.CODEC);

    /**
     * {@code simpleflightring:broken_snow} - our replacement for vanilla's {@code freeze_top_layer},
     * which cannot work here any more (see {@link BrokenSnowFeature}).
     */
    public static final DeferredHolder<Feature<?>, BrokenSnowFeature> BROKEN_SNOW =
            FEATURES.register("broken_snow", () -> new BrokenSnowFeature(NoneFeatureConfiguration.CODEC));

    /** {@code simpleflightring:cloud} 群系源：5 个云群系按大尺度噪声分布。 */
    public static final DeferredHolder<MapCodec<? extends BiomeSource>, MapCodec<? extends BiomeSource>>
            CLOUD_BIOME_SOURCE = BIOME_SOURCES.register("cloud", () -> CloudBiomeSource.CODEC);

    /** {@code simpleflightring:cloud} 生成器：云海大陆 + 岛屿，主层 y=192。 */
    public static final DeferredHolder<MapCodec<? extends ChunkGenerator>, MapCodec<? extends ChunkGenerator>>
            CLOUD_GENERATOR = CHUNK_GENERATORS.register("cloud", () -> CloudChunkGenerator.CODEC);

    /** {@code simpleflightring:cloud_islet} - 主世界高空的云屿（整座云块 + 我们的箱子）。 */
    /** 通用「模板结构」特性：云屿等结构都通过它生成（见 TemplateStructureConfig）。 */
    public static final DeferredHolder<Feature<?>, TemplateStructureFeature> TEMPLATE_STRUCTURE =
            FEATURES.register("template_structure", () -> new TemplateStructureFeature(TemplateStructureConfig.CODEC));

    private ModWorldGen() {
    }
}
