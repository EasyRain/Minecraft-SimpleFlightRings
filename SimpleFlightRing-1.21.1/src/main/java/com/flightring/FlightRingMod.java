package com.flightring;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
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
        ModDataComponents.COMPONENTS.register(modEventBus);
        ModLootFunctions.LOOT_FUNCTIONS.register(modEventBus);
        ModLootConditions.LOOT_CONDITIONS.register(modEventBus);
        ModMobEffects.EFFECTS.register(modEventBus);
        ModAttributes.ATTRIBUTES.register(modEventBus);
        ModParticles.PARTICLES.register(modEventBus);
        ModRecipeSerializers.SERIALIZERS.register(modEventBus);
        ModMenus.MENUS.register(modEventBus);
        ModCreativeTabs.TABS.register(modEventBus);
        // Our dodge attribute has to be part of the player's attribute supplier to be applied.
        modEventBus.addListener(EntityAttributeModificationEvent.class, ModAttributes::onEntityAttributeModification);

        // Client config (HUD flight timer): config/simpleflightring-client.toml
        // Global loot probability config: config/simpleflightring-common.toml (COMMON, editable at main menu).
        ModList.get().getModContainerById(MODID).ifPresent(container -> {
            container.registerConfig(ModConfig.Type.CLIENT, FlightRingConfig.SPEC);
            container.registerConfig(ModConfig.Type.COMMON, FlightRingLootConfig.SPEC, "simpleflightring-common.toml");
        });

        // Client-only: HUD flight timer layer (fires on the mod event bus).
        if (FMLLoader.getDist() == Dist.CLIENT) {
            modEventBus.addListener(RegisterGuiLayersEvent.class, FlightHud::onRegisterGuiLayers);
            // Ring ability key (V by default); the ticking handler lives in ModKeyMappings.
            modEventBus.addListener(RegisterKeyMappingsEvent.class, ModKeyMappings::onRegisterKeyMappings);
            // The mod's own soul fire particle (see ModParticles).
            modEventBus.addListener(RegisterParticleProvidersEvent.class, ClientParticles::onRegisterParticleProviders);
            modEventBus.addListener(RegisterMenuScreensEvent.class, ClientScreens::onRegisterMenuScreens);
        }

        // Network payloads (server -> client flight time sync).
        modEventBus.addListener(RegisterPayloadHandlersEvent.class, ModPayloads::onRegisterPayloadHandlers);

        // Game bus: the eternal soul fire's recorded damage factors are per loaded world, so they
        // are dropped when the server shuts down.
        NeoForge.EVENT_BUS.addListener(EternalSoulFireEffect::onServerStopping);

        // /simpleflightring reforge [prefix] [rarity] - put a random affix on the held ring (see RingReforgeCommand).
        NeoForge.EVENT_BUS.addListener(RingReforgeCommand::register);
        // Anvil reforge (ring + reforge stone): the preview hides the roll, taking the result applies it.
        NeoForge.EVENT_BUS.addListener(RingAnvilHandler::onUpdate);
        NeoForge.EVENT_BUS.addListener(RingAnvilHandler::onTaken);
        // Fallback: the anvil drops the ring when the inventory is full, so settle it on pickup.
        NeoForge.EVENT_BUS.addListener(RingAnvilHandler::onPickup);
        // Keep the affix when a ring is upgraded into another ring.
        NeoForge.EVENT_BUS.addListener(RingUpgradeHandler::onCrafted);
        // Event-driven affix prefixes, batch 1: 精准 / 凋零 / 荼毒 / 荆棘.
        NeoForge.EVENT_BUS.addListener(RingAffixHandler::onIncomingDamage);
        // 吸血 (post-damage heal), 学者 (mob XP) and 贪婪 (extra drop roll).
        NeoForge.EVENT_BUS.addListener(RingAffixHandler::onLivingDamagePost);
        NeoForge.EVENT_BUS.addListener(RingAffixHandler::onExperienceDrop);
        NeoForge.EVENT_BUS.addListener(RingAffixHandler::onLivingDrops);
        // 燃烧: after each living tick, re-ignite a target whose burning window is still open.
        NeoForge.EVENT_BUS.addListener(IgnitingHandler::onEntityTick);
        // Settle a reforged ring that is sitting on the player's cursor (normal click in the anvil).
        NeoForge.EVENT_BUS.addListener(RingAffixHandler::onPlayerTick);
        // 敛息: reduce mobs' perception range against flying wearers (never to zero).
        NeoForge.EVENT_BUS.addListener(HushedHandler::onLivingChangeTarget);
        NeoForge.EVENT_BUS.addListener(HushedHandler::onPlayerTick);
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

        modEventBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(() -> {
            if (ModList.get().isLoaded("curios")) {                CuriosCompat.register();
                LOGGER.info("[FlightRing] Curios API detected - registered flight ring curio slot");
            } else {
                LOGGER.info("[FlightRing] Curios API not detected - flight rings work from the inventory");
            }
        }));

        // In-game config screen: NeoForge's own menu (ConfigurationScreen). It collects every config of the mod
        // and opens it into sections with breadcrumbs, uses the spec comments as tooltips and offers undo/redo.
        // It replaced the Cloth tab-bar screen (2026-10-13): a tab bar is not a menu, and registering a second
        // Cloth factory silently made the HUD screen unreachable.
        if (FMLLoader.getDist() == Dist.CLIENT) {
            // The client types live in ConfigScreens, never here: a lambda mentioning Screen would put a client
            // type into FlightRingMod's method descriptors, which RuntimeDistCleaner cannot strip on a server.
            ModList.get().getModContainerById(MODID).ifPresent(ConfigScreens::register);
        }
    }
}
