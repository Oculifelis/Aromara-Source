package com.aromara.scent;

import com.aromara.Aromara;
import com.aromara.data.AromaraTuning;
import com.leclowndu93150.thaumaturge.api.aura.AuraHelper;
import com.leclowndu93150.thaumaturge.api.entity.ThaumaturgeEntityTypeTags;
import com.leclowndu93150.thaumaturge.api.taint.TaintApi;
import com.leclowndu93150.thaumaturge.api.warp.WarpHelper;
import com.leclowndu93150.thaumaturge.api.warp.WarpType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * What a burning scent does around an Arcane Brazier, once per coal. {@code data/<ns>/aromara/brazier_effect/<name>.json}
 * is a list of actions run in order over the brazier area ({@code brazier.radius}). Action types: drain_flux,
 * drain_vis, clean_pressure, ignite, place_block, feed, confuse, warp, apply_effect.
 */
public final class BrazierEffects {
    public record Def(List<Action> actions) {
        public static final Codec<Def> CODEC = RecordCodecBuilder.create(i -> i.group(
                Action.CODEC.listOf().fieldOf("actions").forGetter(Def::actions)).apply(i, Def::new));
    }

    private static volatile Map<Identifier, Def> effects = Map.of();

    private BrazierEffects() {
    }

    public static Map<Identifier, Def> all() {
        return effects;
    }

    public static void apply(Identifier effect, ServerLevel level, BlockPos pos) {
        Def def = effects.get(effect);
        if (def == null) {
            Aromara.LOG.warn("Unknown brazier effect {} at {}", effect, pos);
            return;
        }
        apply(def, level, pos);
    }

    static void apply(Def def, ServerLevel level, BlockPos pos) {
        AABB area = new AABB(pos).inflate(AromaraTuning.get("brazier.radius"));
        for (Action a : def.actions()) {
            run(a, level, pos, area);
        }
    }

    public static List<LivingEntity> select(String selector, ServerLevel level, AABB area) {
        String s = selector == null ? "hostile" : selector;
        List<LivingEntity> out = new ArrayList<>();
        switch (s) {
            case "players" -> out.addAll(level.getEntitiesOfClass(ServerPlayer.class, area));
            case "hostile" -> out.addAll(level.getEntitiesOfClass(Mob.class, area, m -> m instanceof Enemy && m.isAlive()));
            case "tainted" -> out.addAll(level.getEntitiesOfClass(LivingEntity.class, area, e -> e.getType().builtInRegistryHolder().is(ThaumaturgeEntityTypeTags.TAINTED)));
            case "living" -> out.addAll(level.getEntitiesOfClass(LivingEntity.class, area));
            default -> {
                Identifier tagId = s.startsWith("#") ? Identifier.tryParse(s.substring(1)) : null;
                if (tagId != null) {
                    TagKey<EntityType<?>> tag = TagKey.create(Registries.ENTITY_TYPE, tagId);
                    out.addAll(level.getEntitiesOfClass(LivingEntity.class, area, e -> e.getType().builtInRegistryHolder().is(tag)));
                } else {
                    Aromara.LOG.warn("Unknown entity selector {}", s);
                }
            }
        }
        return out;
    }

    private static void run(Action a, ServerLevel level, BlockPos pos, AABB area) {
        RandomSource random = level.getRandom();
        switch (a.type()) {
            case "drain_flux" -> AuraHelper.drainFlux(level, pos, (float) Action.num(a.amount(), 0), false);
            case "drain_vis" -> AuraHelper.drainVis(level, pos, (float) Action.num(a.amount(), 0), false);
            case "clean_pressure" -> {
                float pressure = (float) Action.num(a.amount(), 0);
                if (pressure > 0) {
                    TaintApi.cleanEcologicalPressure(level, pos, pressure);
                }
            }
            case "ignite" -> {
                float seconds = (float) Action.num(a.seconds(), 0);
                for (LivingEntity e : select(a.entities().orElse("hostile"), level, area)) {
                    e.igniteForSeconds(seconds);
                }
            }
            case "apply_effect" -> {
                if (a.effect().isEmpty() || random.nextDouble() >= Action.num(a.chance(), 1)) {
                    return;
                }
                int ticks = (int) (Action.num(a.seconds(), 5) * 20);
                int amp = (int) Action.num(a.amplifier(), 0);
                BuiltInRegistries.MOB_EFFECT.get(a.effect().get()).ifPresent(holder -> {
                    for (LivingEntity e : select(a.entities().orElse("players"), level, area)) {
                        e.addEffect(new MobEffectInstance(holder, ticks, amp, true, true));
                    }
                });
            }
            case "place_block" -> placeBlock(a, level, pos, random);
            case "feed" -> {
                int food = (int) Math.round(Action.num(a.amount(), 1));
                float vis = (float) Action.num(a.cost(), 0);
                for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, area)) {
                    if (player.getFoodData().needsFood()) {
                        player.getFoodData().eat(food, 0);
                        AuraHelper.drainVis(level, pos, vis, false);
                    }
                }
            }
            case "confuse" -> {
                List<LivingEntity> hostile = select("hostile", level, area);
                int pairs = (int) Math.round(Action.num(a.pairs(), 1));
                for (int i = 0; i < pairs && hostile.size() >= 2; i++) {
                    Mob attacker = (Mob) hostile.remove(random.nextInt(hostile.size()));
                    Mob target = (Mob) hostile.get(random.nextInt(hostile.size()));
                    attacker.setTarget(target);
                }
            }
            case "warp" -> {
                WarpType type = switch ((int) Math.round(Action.num(a.warpType(), 2))) {
                    case 0 -> WarpType.PERMANENT;
                    case 1 -> WarpType.NORMAL;
                    default -> WarpType.TEMPORARY;
                };
                int warp = (int) Math.round(Action.num(a.amount(), 1));
                for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, area)) {
                    if (warp > 0 && random.nextDouble() < Action.num(a.chance(), 1)) {
                        WarpHelper.addWarp(player, warp, type);
                    }
                }
            }
            default -> Aromara.LOG.warn("Unknown brazier action {}", a.type());
        }
    }

    /** Rain (if required) and a roll, then a few tries to set the block on open ground near the brazier. */
    private static void placeBlock(Action a, ServerLevel level, BlockPos pos, RandomSource random) {
        if (a.block().isEmpty() || (a.rain() && !level.isRainingAt(pos.above())) || random.nextDouble() >= Action.num(a.chance(), 1)) {
            return;
        }
        Block block = BuiltInRegistries.BLOCK.getValue(a.block().get());
        if (block == Blocks.AIR) {
            return;
        }
        int tries = (int) Math.round(Action.num(a.tries(), 1));
        for (int i = 0; i < tries; i++) {
            if (!random.nextBoolean()) {
                continue;
            }
            int dx = (int) ((random.nextFloat() - random.nextFloat()) * 4);
            int dz = (int) ((random.nextFloat() - random.nextFloat()) * 4);
            for (BlockPos p : List.of(pos.offset(dx, 0, dz), pos.offset(dx, -1, dz))) {
                if (level.getBlockState(p).canBeReplaced() && level.canSeeSky(p)
                        && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) {
                    level.setBlock(p, block.defaultBlockState(), 3);
                    break;
                }
            }
        }
    }

    public static final class Listener extends SimpleJsonResourceReloadListener<Def> {
        public Listener() {
            super(Def.CODEC, FileToIdConverter.json("aromara/brazier_effect"));
        }

        @Override
        protected void apply(Map<Identifier, Def> files, ResourceManager rm, ProfilerFiller profiler) {
            effects = Map.copyOf(new LinkedHashMap<>(files));
            Aromara.LOG.info("Aromara brazier effects: {}", effects.keySet());
        }
    }
}
