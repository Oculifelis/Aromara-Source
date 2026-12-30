package com.aromara.research;

import com.aromara.ARRegistry;
import com.aromara.Aromara;
import com.aromara.util.TTSounds;
import com.leclowndu93150.thaumaturge.api.capability.KnowledgeAccess;
import com.leclowndu93150.thaumaturge.api.capability.ResearchStatus;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.TreeMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Portal rituals ({@code data/<ns>/aromara/portal_ritual/<name>.json}): a player who knows {@code research} throws
 * each of the {@code offerings} into a {@code portal} creature; the portal remembers every offering it swallowed
 * (the {@code aromara:ritual_progress} attachment), crackles once it has them all, and drops {@code drop} when it
 * dies. Aromara ships one: brain, scribing tools and an ender pearl into a lesser cultist portal for the
 * Servoscrivener. Only items the right player threw count (the {@code aromara:eligible_rituals} attachment).
 */
public final class PortalRituals {
    public record Ritual(EntityType<?> portal, Identifier research, List<Item> offerings, Item drop) {
        public static final Codec<Ritual> CODEC = RecordCodecBuilder.create(i -> i.group(
                BuiltInRegistries.ENTITY_TYPE.byNameCodec().fieldOf("portal").forGetter(Ritual::portal),
                Identifier.CODEC.fieldOf("research").forGetter(Ritual::research),
                BuiltInRegistries.ITEM.byNameCodec().listOf().fieldOf("offerings").forGetter(Ritual::offerings),
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("drop").forGetter(Ritual::drop)
        ).apply(i, Ritual::new));

        boolean completeOn(Entity entity, Identifier id) {
            List<Item> paid = entity.getData(ARRegistry.RITUAL_PROGRESS.get()).get(id);
            return entity.getType() == portal && paid != null && includesOfferings(paid, offerings);
        }
    }

    private static boolean includesOfferings(List<Item> available, List<Item> required) {
        return required.stream().distinct().allMatch(item ->
                Collections.frequency(available, item) >= Collections.frequency(required, item));
    }

    private static volatile Map<Identifier, Ritual> rituals = Map.of();

    private PortalRituals() {
    }

    public static Map<Identifier, Ritual> all() {
        return rituals;
    }

    /** Client side: the server's rituals, for JEI (see {@code AromaraDataSync}). */
    public static void set(Map<Identifier, Ritual> next) {
        rituals = Collections.unmodifiableMap(new TreeMap<>(next));
    }

    public static void register(IEventBus bus) {
        bus.addListener(PortalRituals::onToss);
        bus.addListener(PortalRituals::onEntityTick);
        bus.addListener(PortalRituals::onDrops);
    }

    private static boolean knows(Player player, Identifier research) {
        return KnowledgeAccess.of(player).researchStatus(research) != ResearchStatus.UNKNOWN;
    }

    private static void onToss(ItemTossEvent event) {
        Player player = event.getPlayer();
        if (player.level().isClientSide()) {
            return;
        }
        ItemStack stack = event.getEntity().getItem();
        List<Identifier> eligible = rituals.entrySet().stream()
                .filter(e -> e.getValue().offerings().contains(stack.getItem()) && knows(player, e.getValue().research()))
                .map(Map.Entry::getKey).toList();
        if (!eligible.isEmpty()) {
            event.getEntity().setData(ARRegistry.ELIGIBLE_RITUALS.get(), eligible);
        }
    }

    private static void onEntityTick(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level) || rituals.isEmpty()) {
            return;
        }
        if (entity.tickCount % 10 == 0 && (entity.hasData(ARRegistry.SCHOLAR_TOSS.get()) || entity.hasData(ARRegistry.PORTAL_OFFERINGS.get()))) {
            migrateLegacy(entity);
        }
        if (entity instanceof ItemEntity item) {
            if (item.tickCount % 10 == 0 && item.hasData(ARRegistry.ELIGIBLE_RITUALS.get())) {
                feed(level, item);
            }
        } else if (entity instanceof LivingEntity && entity.tickCount % 4 == 0 && entity.hasData(ARRegistry.RITUAL_PROGRESS.get())) {
            for (var entry : rituals.entrySet()) {
                if (entry.getValue().completeOn(entity, entry.getKey())) {
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK, entity.getX(), entity.getY() + level.getRandom().nextDouble() * entity.getBbHeight(),
                            entity.getZ(), 3, entity.getBbWidth() * 0.4, 0.2, entity.getBbWidth() * 0.4, 0.05);
                    if (level.getRandom().nextInt(40) == 0) {
                        level.playSound(null, entity.blockPosition(), TTSounds.JACOBS, SoundSource.HOSTILE, 1.0f, 1.0f);
                    }
                    break;
                }
            }
        }
    }

    /** Old saves have no ritual IDs. Carry credit forward only when the recipe is unambiguous. */
    private static void migrateLegacy(Entity entity) {
        if (entity instanceof ItemEntity item && item.hasData(ARRegistry.SCHOLAR_TOSS.get())) {
            if (Boolean.TRUE.equals(item.removeData(ARRegistry.SCHOLAR_TOSS.get()))) {
                var matches = rituals.entrySet().stream().filter(e -> e.getValue().offerings().contains(item.getItem().getItem()))
                        .map(Map.Entry::getKey).toList();
                if (matches.size() == 1) {
                    item.setData(ARRegistry.ELIGIBLE_RITUALS.get(), matches);
                }
            }
        }
        if (entity.hasData(ARRegistry.PORTAL_OFFERINGS.get())) {
            List<Item> paid = entity.removeData(ARRegistry.PORTAL_OFFERINGS.get());
            if (paid != null && !paid.isEmpty()) {
                var matches = rituals.entrySet().stream().filter(e -> e.getValue().portal() == entity.getType()
                        && includesOfferings(e.getValue().offerings(), paid)).map(Map.Entry::getKey).toList();
                if (matches.size() == 1) {
                    entity.setData(ARRegistry.RITUAL_PROGRESS.get(), Map.of(matches.getFirst(), List.copyOf(paid)));
                } else {
                    // The old save cannot identify a recipe. Return its ingredients for a new offering.
                    for (Item ingredient : paid) {
                        entity.level().addFreshEntity(new ItemEntity(entity.level(), entity.getX(), entity.getY(),
                                entity.getZ(), new ItemStack(ingredient)));
                    }
                }
            }
        }
    }

    /** A scholar's offering that touches a ritual portal is swallowed, one item at a time. */
    private static void feed(ServerLevel level, ItemEntity item) {
        Item offered = item.getItem().getItem();
        for (LivingEntity portal : level.getEntitiesOfClass(LivingEntity.class, item.getBoundingBox().inflate(0.25), LivingEntity::isAlive)) {
            if (portal.hasData(ARRegistry.PORTAL_OFFERINGS.get())) {
                migrateLegacy(portal);
            }
            for (var id : item.getData(ARRegistry.ELIGIBLE_RITUALS.get())) {
                Ritual r = rituals.get(id);
                if (r == null || portal.getType() != r.portal() || !r.offerings().contains(offered)) {
                    continue;
                }
                var progress = portal.getData(ARRegistry.RITUAL_PROGRESS.get());
                List<Item> have = progress.getOrDefault(id, List.of());
                if (Collections.frequency(have, offered) >= Collections.frequency(r.offerings(), offered)) {
                    continue;
                }
                List<Item> now = new ArrayList<>(have);
                now.add(offered);
                var updated = new HashMap<>(progress);
                updated.put(id, List.copyOf(now));
                portal.setData(ARRegistry.RITUAL_PROGRESS.get(), Map.copyOf(updated));
                ItemStack stack = item.getItem();
                if (stack.getCount() == 1) {
                    item.discard();
                } else {
                    item.setItem(stack.copyWithCount(stack.getCount() - 1));
                }
                level.sendParticles(ParticleTypes.PORTAL, item.getX(), item.getY(), item.getZ(), 20, 0.2, 0.2, 0.2, 0.3);
                level.playSound(null, portal.blockPosition(), TTSounds.ZAP, SoundSource.HOSTILE, 1.0f, 0.8f);
                return;
            }
        }
    }

    private static void onDrops(LivingDropsEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        if (entity.hasData(ARRegistry.PORTAL_OFFERINGS.get())) {
            migrateLegacy(entity);
        }
        if (!entity.hasData(ARRegistry.RITUAL_PROGRESS.get())) {
            return;
        }
        for (var entry : rituals.entrySet()) {
            Ritual r = entry.getValue();
            if (r.completeOn(entity, entry.getKey())) {
                event.getDrops().add(new ItemEntity(level, entity.getX(), entity.getY() + 0.5, entity.getZ(), new ItemStack(r.drop())));
                level.playSound(null, entity.blockPosition(), TTSounds.EGSCREECH, SoundSource.HOSTILE, 1.0f, 1.0f);
            }
        }
    }

    public static final class Listener extends SimpleJsonResourceReloadListener<Ritual> {
        public Listener() {
            super(Ritual.CODEC, FileToIdConverter.json("aromara/portal_ritual"));
        }

        @Override
        protected void apply(Map<Identifier, Ritual> files, ResourceManager rm, ProfilerFiller profiler) {
            set(files);
            Aromara.LOG.info("Aromara portal rituals: {}", files.keySet());
        }
    }
}
