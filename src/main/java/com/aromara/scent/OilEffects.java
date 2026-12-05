package com.aromara.scent;

import com.aromara.ARRegistry;
import com.aromara.Aromara;
import com.aromara.data.Scents;
import com.aromara.item.OilData;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The oil effects a scent can name. {@code data/<ns>/aromara/oil_effect/<name>.json} gives the gear tag the oil goes
 * on, the trigger, whether the chance and durations grow with each worn piece, and a list of actions. Triggers:
 * mob_hit, fire_damage, fall_damage, any_damage (worn armour), tool_hit, tool_break (held tool). Behaviour is in
 * {@link OilEvents}. The effects are sent to clients so recipes can check the gear tag.
 */
public final class OilEffects {
    public record Def(TagKey<Item> target, String trigger, boolean perPiece, Optional<Action.Val> chance, List<Action> actions) {
        public static final Codec<Def> CODEC = RecordCodecBuilder.create(i -> i.group(
                TagKey.codec(Registries.ITEM).fieldOf("target").forGetter(Def::target),
                Codec.STRING.fieldOf("trigger").forGetter(Def::trigger),
                Codec.BOOL.optionalFieldOf("per_piece", false).forGetter(Def::perPiece),
                Action.Val.CODEC.optionalFieldOf("chance").forGetter(Def::chance),
                Action.CODEC.listOf().fieldOf("actions").forGetter(Def::actions)
        ).apply(i, Def::new));

        public boolean hasAction(String type) {
            return actions.stream().anyMatch(a -> a.type().equals(type));
        }
    }

    private static volatile Map<Identifier, Def> effects = Map.of();

    private OilEffects() {
    }

    public static Map<Identifier, Def> all() {
        return effects;
    }

    /** Client side: the server's effects, from the data sync. */
    public static void set(Map<Identifier, Def> next) {
        effects = Map.copyOf(next);
    }

    public static @Nullable Def get(Identifier effect) {
        return effects.get(effect);
    }

    public static @Nullable TagKey<Item> target(Identifier effect) {
        Def def = effects.get(effect);
        return def == null ? null : def.target();
    }

    /** The oil effect on a stack, or null for none, rancid oil or an unknown scent. */
    public static @Nullable Identifier effectOf(ItemStack stack) {
        OilData oil = stack.get(ARRegistry.OIL.get());
        if (oil == null || oil.rancid()) {
            return null;
        }
        Scents.Definition def = Scents.get(oil.scent());
        return def == null ? null : def.oilEffect();
    }

    /** How many worn armour pieces carry each oil effect. */
    public static Map<Identifier, Integer> wornPieces(LivingEntity entity) {
        Map<Identifier, Integer> counts = new LinkedHashMap<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
                Identifier e = effectOf(entity.getItemBySlot(slot));
                if (e != null) {
                    counts.merge(e, 1, Integer::sum);
                }
            }
        }
        return counts;
    }

    public static final class Listener extends SimpleJsonResourceReloadListener<Def> {
        public Listener() {
            super(Def.CODEC, FileToIdConverter.json("aromara/oil_effect"));
        }

        @Override
        protected void apply(Map<Identifier, Def> files, ResourceManager rm, ProfilerFiller profiler) {
            effects = Map.copyOf(new LinkedHashMap<>(files));
            Aromara.LOG.info("Aromara oil effects: {}", effects.keySet());
        }
    }
}
