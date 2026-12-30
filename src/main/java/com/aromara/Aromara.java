package com.aromara;

import com.aromara.data.AromaraDataSync;
import com.aromara.data.AromaraTuning;
import com.aromara.data.Scents;
import com.aromara.research.PortalRituals;
import com.aromara.research.Riddles;
import com.aromara.research.ScrivenerEvents;
import com.aromara.scent.BrazierBrews;
import com.aromara.scent.OilEvents;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import com.mojang.serialization.MapCodec;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.slf4j.Logger;

/** Aromara - Thaumic Perfumery (kodesque, Thaumcraft 6), rebuilt on Thaumaturge's TC4 mechanics. See docs/COVERAGE.md. */
@Mod(Aromara.MODID)
public final class Aromara {
    public static final String MODID = "aromara";
    public static final Logger LOG = LogUtils.getLogger();

    private static final DeferredRegister<MapCodec<? extends ICondition>> CONDITIONS =
            DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, MODID);

    public Aromara(IEventBus modBus, ModContainer container) {
        // The startup config is read here, before anything registers, so the group switches hold for the whole run.
        container.registerConfig(ModConfig.Type.STARTUP, AromaraConfig.SPEC, AromaraConfig.FILE);
        CONDITIONS.register("feature", () -> FeatureCondition.CODEC);
        CONDITIONS.register(modBus);
        // The cart group adds to the shared registers from its static fields, so it loads before the registers attach.
        // Switched off, its class is never loaded and it registers nothing.
        if (AromaraConfig.Group.BRAZIER_CART.on()) {
            ARCart.init(modBus);
        }
        ARRegistry.register(modBus);
        if (AromaraConfig.Group.BRAZIER_BREWS.on()) {
            BrazierBrews.register(modBus);
        }
        OilEvents.register(NeoForge.EVENT_BUS);
        ScrivenerEvents.register(NeoForge.EVENT_BUS);
        PortalRituals.register(NeoForge.EVENT_BUS);
        AromaraDataSync.register(modBus);
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> {
            e.addListener(new AromaraTuning.Listener());
            e.addListener(new com.aromara.scent.BrazierEffects.Listener());
            e.addListener(new com.aromara.scent.OilEffects.Listener());
            e.addListener(new Scents.Listener());
            e.addListener(new Riddles.Listener());
            e.addListener(new PortalRituals.Listener());
        });
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
