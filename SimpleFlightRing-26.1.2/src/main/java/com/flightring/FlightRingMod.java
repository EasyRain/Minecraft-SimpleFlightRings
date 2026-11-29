package com.flightring;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RegisterFluidModelsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(FlightRingMod.MODID)
public class FlightRingMod {

    public static final String MODID = "simpleflightring";
    public static final Logger LOGGER = LoggerFactory.getLogger(FlightRingMod.class);

    public FlightRingMod(IEventBus modEventBus) {
        ModItems.ITEMS.register(modEventBus);
        ModFluids.FLUID_TYPES.register(modEventBus);
        ModFluids.FLUIDS.register(modEventBus);
        ModBlocks.BLOCKS.register(modEventBus);
        ModDataComponents.COMPONENTS.register(modEventBus);
        ModLootFunctions.LOOT_FUNCTIONS.register(modEventBus);
        ModMobEffects.EFFECTS.register(modEventBus);
        ModSounds.SOUNDS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ModAttributes.ATTRIBUTES.register(modEventBus);
        ModParticles.PARTICLES.register(modEventBus);
        // M2: the broken dimension's biome source / chunk generator / snow feature are all codec-based
        // worldgen registries. Without these three the dimension JSON and the placed feature cannot resolve
        // "simpleflightring:island" / "simpleflightring:broken_snow" and the server dies on registry loading.
        ModWorldGen.BIOME_SOURCES.register(modEventBus);
        ModWorldGen.CHUNK_GENERATORS.register(modEventBus);
        ModWorldGen.FEATURES.register(modEventBus);
        ModWorldGen.STRUCTURE_TYPES.register(modEventBus);
        ModRecipeSerializers.SERIALIZERS.register(modEventBus);
        ModCreativeTabs.TABS.register(modEventBus);
        // Our dodge attribute has to be part of the player's attribute supplier to be applied.
        modEventBus.addListener(EntityAttributeModificationEvent.class, ModAttributes::onEntityAttributeModification);

        // 村民认床：原版 HOME 兴趣点是**硬编码**的 16 张床（PoiTypes.BEDS），不像方块标签那样可扩展，
        // 所以自定义床必须用 NeoForge 的 ExtendPoiTypesEvent 把自己的方块状态挂到 minecraft:home 上，
        // 否则村民不会把它当床位（不认领、不睡觉、村庄人口统计里也不算）。
        modEventBus.addListener(net.neoforged.neoforge.common.world.poi.ExtendPoiTypesEvent.class,
                event -> event.addStatesToPoi(
                        net.minecraft.world.entity.ai.village.poi.PoiTypes.HOME,
                        ModBlocks.THICK_CLOUD_BED.get().getStateDefinition().getPossibleStates().stream()
                                // ★ 只登记 HEAD 那半张床：原版 BEDS 集合就是这么过滤的
                                //   （`filter(state.getValue(BedBlock.PART) == BedPart.HEAD)`）。
                                //   把 FOOT 也登记会让村民认领脚边那半，躺下来就差一格（用户 2026-11-29 实测）。
                                .filter(state -> state.getValue(net.minecraft.world.level.block.BedBlock.PART)
                                        == net.minecraft.world.level.block.state.properties.BedPart.HEAD)
                                .collect(java.util.stream.Collectors.toSet())));

        // Client config (HUD flight timer): config/simpleflightring-client.toml
        ModList.get().getModContainerById(MODID).ifPresent(container ->
                container.registerConfig(ModConfig.Type.CLIENT, FlightRingConfig.SPEC));

        // Common (server-side) gameplay config: config/simpleflightring-common.toml
        ModList.get().getModContainerById(MODID).ifPresent(container ->
                container.registerConfig(ModConfig.Type.COMMON, BrokenConfig.SPEC));

        // Client-only: HUD flight timer layer (fires on the mod event bus).
        if (FMLEnvironment.getDist().isClient()) {
            modEventBus.addListener(RegisterGuiLayersEvent.class, FlightHud::onRegisterGuiLayers);
            // Ring ability key (V by default); the ticking handler lives in ModKeyMappings.
            modEventBus.addListener(RegisterKeyMappingsEvent.class, ModKeyMappings::onRegisterKeyMappings);
            // The mod's own soul fire particle (see ModParticles).
            modEventBus.addListener(RegisterParticleProvidersEvent.class, ClientParticles::onRegisterParticleProviders);
            // Liquid starlight: fluid sprites (26.x uses fluid models, 1.21.1 client extensions).
            modEventBus.addListener(RegisterFluidModelsEvent.class, StarlightFluidClient::onRegisterFluidModels);
        }

        // Network payloads (server -> client flight time sync).
        modEventBus.addListener(RegisterPayloadHandlersEvent.class, ModPayloads::onRegisterPayloadHandlers);

        // Game bus: the eternal soul fire's recorded damage factors are per loaded world, so they
        // are dropped when the server shuts down.
        NeoForge.EVENT_BUS.addListener(EternalSoulFireEffect::onServerStopping);

        // /simpleflightring locate ... - pure grid arithmetic, no chunk loading (see BrokenLocateCommand).
        NeoForge.EVENT_BUS.addListener(BrokenLocateCommand::register);
        // /simpleflightring reforge [prefix] [rarity] - put a random affix on the held ring (see RingReforgeCommand).
        NeoForge.EVENT_BUS.addListener(RingReforgeCommand::register);
        NeoForge.EVENT_BUS.addListener(AmbienceCommand::register);
        // Anvil reforge (ring + reforge stone): the preview hides the roll, taking the result applies it.
        NeoForge.EVENT_BUS.addListener(RingAnvilHandler::onUpdate);
        NeoForge.EVENT_BUS.addListener(RingAnvilHandler::onTaken);
        // Fallback: the anvil drops the ring when the inventory is full, so settle it on pickup.
        NeoForge.EVENT_BUS.addListener(RingAnvilHandler::onPickup);
        // Keep the affix when a ring is upgraded into another ring.
        NeoForge.EVENT_BUS.addListener(RingUpgradeHandler::onCrafted);
        // Event-driven affix prefixes, batch 1: 精准 / 凋零 / 荼毒 / 荆棘.
        NeoForge.EVENT_BUS.addListener(RingAffixHandler::onIncomingDamage);
        // Settle a reforged ring that is sitting on the player's cursor (normal click in the anvil).
        NeoForge.EVENT_BUS.addListener(RingAffixHandler::onPlayerTick);
        // 破甲: restore the shredded armour when the debuff really goes away (expiry or manual removal).
        NeoForge.EVENT_BUS.addListener(RingAffixHandler::onEffectExpired);
        NeoForge.EVENT_BUS.addListener(RingAffixHandler::onEffectRemoved);
        // Shift-right-click a totem of undying to feed it into the worn raid ring (the recipe still works).
        NeoForge.EVENT_BUS.addListener(TotemLoadHandler::onRightClick);
        // 重生: one totem-like save; durability-priced, or a cooldown charge on indestructible rings.
        // HIGH priority so an indestructible ring's 重生 fires before 劫掠 can spend a totem charge.
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, RebornHandler::onFatalDamage);
        // 重生: count the indestructible ring's charge down (the component drives the bar on the client).
        NeoForge.EVENT_BUS.addListener(RebornHandler::onPlayerTick);

        // Configs are all loaded by common setup, so this is the first safe point to read our COMMON values
        // (never from ModConfigEvent - see BrokenConfig#snapshotAndLog).
        modEventBus.addListener(FMLCommonSetupEvent.class, event -> BrokenConfig.snapshotAndLog());

        modEventBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(() -> {
            if (ModList.get().isLoaded("curios")) {
                CuriosCompat.register();
                LOGGER.info("[FlightRing] Curios API detected - registered flight ring curio slot");
            } else {
                LOGGER.info("[FlightRing] Curios API not detected - flight rings work from the inventory");
            }
        }));

        // In-game config screen: NeoForge's own menu (ConfigurationScreen). It collects every config of the mod
        // - the HUD options and the broken dimension's options - and opens each of them into sections with
        // breadcrumbs, uses the spec comments as tooltips and offers undo/redo. It replaced the Cloth tab-bar
        // screen (2026-10-13): a tab bar is not a menu, and registering a second Cloth factory silently made
        // the HUD screen unreachable - and Cloth only ever knew the four HUD entries, not the 50+ dimension
        // ones BrokenConfig gained in M2.
        if (FMLEnvironment.getDist().isClient()) {
            // The client types live in ConfigScreens, never here: a lambda mentioning Screen would put a client
            // type into FlightRingMod's method descriptors, which RuntimeDistCleaner cannot strip on a server.
            ModList.get().getModContainerById(MODID).ifPresent(ConfigScreens::register);
        }
    }
}
