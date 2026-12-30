package com.aromara.scent;

import com.aromara.ARRegistry;
import com.aromara.item.OilData;
import com.aromara.item.RedolentBundleItem;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Runs the oil effects data: worn armour on damage taken, held tools on a hit or when they would break. */
public final class OilEvents {
    private OilEvents() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(OilEvents::onIncomingDamage);
        bus.addListener(OilEvents::onToolBreak);
        bus.addListener(OilEvents::onPlayerTick);
        bus.addListener(OilEvents::onLogout);
        bus.addListener(OilEvents::onServerStopped);
        bus.addListener(OilEvents::onTooltip);
    }

    private static boolean triggered(String trigger, DamageSource source) {
        return switch (trigger) {
            case "mob_hit" -> source.getEntity() instanceof LivingEntity;
            case "fire_damage" -> source.is(DamageTypeTags.IS_FIRE);
            case "fall_damage" -> source.is(DamageTypeTags.IS_FALL);
            case "any_damage" -> true;
            default -> false;
        };
    }

    private static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) {
            return;
        }
        DamageSource source = event.getSource();
        // Worn armour, when the wearer is a player. Effects that cancel the hit go first, as the shipped ones always did.
        if (victim instanceof Player player) {
            Map<ResourceLocation, Integer> worn = OilEffects.wornPieces(player);
            List<ResourceLocation> order = new ArrayList<>();
            for (ResourceLocation id : worn.keySet()) {
                OilEffects.Def d = OilEffects.get(id);
                if (d != null && d.hasAction("cancel_damage")) {
                    order.add(id);
                }
            }
            for (ResourceLocation id : worn.keySet()) {
                if (!order.contains(id)) {
                    order.add(id);
                }
            }
            for (ResourceLocation id : order) {
                OilEffects.Def d = OilEffects.get(id);
                if (d == null || !triggered(d.trigger(), source)) {
                    continue;
                }
                int pieces = worn.get(id);
                if (!roll(d, pieces, player)) {
                    continue;
                }
                for (Action a : d.actions()) {
                    if (a.type().equals("cancel_damage")) {
                        event.setCanceled(true);
                    } else {
                        run(a, d, pieces, player, source.getEntity() instanceof LivingEntity l ? l : null, player);
                    }
                }
                if (event.isCanceled()) {
                    return;
                }
            }
        }
        // Held tool, when a player lands the hit.
        if (source.getEntity() instanceof Player attacker) {
            ItemStack held = attacker.getMainHandItem();
            ResourceLocation id = OilEffects.effectOf(held);
            OilEffects.Def d = id == null ? null : OilEffects.get(id);
            if (d != null && d.trigger().equals("tool_hit") && held.is(d.target()) && roll(d, 1, attacker)) {
                for (Action a : d.actions()) {
                    run(a, d, 1, attacker, victim, attacker);
                }
            }
        }
    }

    private static boolean roll(OilEffects.Def d, int pieces, LivingEntity owner) {
        double chance = Action.num(d.chance(), 1) * (d.perPiece() ? pieces : 1);
        return chance >= 1 || owner.getRandom().nextDouble() < chance;
    }

    /** Actions that need a wearer: set things alight or put an effect on someone near the fight. */
    private static void run(Action a, OilEffects.Def d, int pieces, Player owner, LivingEntity other, LivingEntity self) {
        double scale = d.perPiece() ? pieces : 1;
        switch (a.type()) {
            case "ignite" -> {
                float seconds = (float) (Action.num(a.seconds(), 0) * scale);
                for (LivingEntity e : targets(a.entities().orElse("hostile"), a, owner, other)) {
                    e.igniteForSeconds(seconds);
                }
            }
            case "apply_effect" -> {
                if (a.effect().isEmpty()) {
                    return;
                }
                int ticks = (int) (Action.num(a.seconds(), 5) * scale * 20);
                int amp = (int) Action.num(a.amplifier(), 0);
                BuiltInRegistries.MOB_EFFECT.getHolder(a.effect().get()).ifPresent(holder -> {
                    for (LivingEntity e : targets(a.entities().orElse("self"), a, owner, other)) {
                        e.addEffect(new MobEffectInstance(holder, ticks, amp, true, true));
                    }
                });
            }
            default -> {
            }
        }
    }

    private static List<LivingEntity> targets(String selector, Action a, Player owner, LivingEntity other) {
        List<LivingEntity> out = new ArrayList<>();
        switch (selector) {
            case "self" -> out.add(owner);
            case "attacker", "target" -> {
                if (other != null && other != owner) {
                    out.add(other);
                }
            }
            case "hostile" -> {
                double r = Action.num(a.radius(), 10);
                out.addAll(owner.level().getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(r), m -> m instanceof Enemy));
            }
            default -> {
            }
        }
        return out;
    }

    /** A tool about to break can keep its last point of durability and take the cost from its wielder. */
    private static void onToolBreak(PlayerDestroyItemEvent event) {
        Player player = event.getEntity();
        ItemStack broken = event.getOriginal();
        InteractionHand hand = event.getHand();
        if (hand == null || player.level().isClientSide() || broken.isEmpty() || !woreOut(player, broken, hand)) {
            return;
        }
        ResourceLocation id = OilEffects.effectOf(broken);
        OilEffects.Def d = id == null ? null : OilEffects.get(id);
        if (d == null || !d.trigger().equals("tool_break") || !broken.is(d.target()) || !roll(d, 1, player)) {
            return;
        }
        for (Action a : d.actions()) {
            if (!a.type().equals("save_tool")) {
                continue;
            }
            long cost = Math.max(0L, Math.round(Action.num(a.amount(), 0)));
            if (player.getFoodData().getFoodLevel() < cost) {
                return;
            }
            // Combat must finish clearing the broken stack before the replacement goes into a player's hand.
            ItemStack restored = broken.copyWithCount(1);
            restored.setDamageValue(restored.getMaxDamage() - 1);
            Pending pending = new Pending(hand, restored, (int) cost);
            if (player instanceof FakePlayer && !FAKE_ATTACKERS.contains(player.getUUID())) {
                // Non-combat automation can empty its fake player's hands as soon as the action returns.
                restore(player, pending);
            } else {
                PENDING.computeIfAbsent(player.getUUID(), u -> new ArrayList<>()).add(pending);
            }
            return;
        }
    }

    private record Broken(Item item, EquipmentSlot slot, long time) {
    }

    private record Pending(InteractionHand hand, ItemStack tool, int cost) {
    }

    private static final Map<UUID, Broken> BROKEN = new HashMap<>();
    private static final Map<UUID, List<Pending>> PENDING = new HashMap<>();
    private static final Set<UUID> FAKE_ATTACKERS = new HashSet<>();

    /** Fake players do not tick, so restore a weapon as soon as the outer attack has finished its hand cleanup. */
    public static void duringFakeAttack(FakePlayer player, Runnable attack) {
        UUID id = player.getUUID();
        boolean outer = FAKE_ATTACKERS.add(id);
        try {
            attack.run();
        } finally {
            if (outer) {
                FAKE_ATTACKERS.remove(id);
                restorePending(player);
            }
        }
    }

    /** An item in {@code slot} just wore out; see {@code LivingEntityMixin}. */
    public static void noteBroken(Player player, Item item, EquipmentSlot slot) {
        if (slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND) {
            BROKEN.put(player.getUUID(), new Broken(item, slot, player.level().getGameTime()));
        }
    }

    /** True once for an item that wore out this tick, false for one that was given away or used up. */
    private static boolean woreOut(Player player, ItemStack stack, InteractionHand hand) {
        Broken b = BROKEN.remove(player.getUUID());
        return b != null && b.time() == player.level().getGameTime() && stack.is(b.item())
                && b.slot() == (hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!event.getEntity().level().isClientSide()) {
            restorePending(event.getEntity());
        }
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        restorePending(event.getEntity());
        BROKEN.remove(event.getEntity().getUUID());
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        BROKEN.clear();
        PENDING.clear();
    }

    /** Puts back the tools the oil saved this tick and takes their food cost. */
    private static void restorePending(Player player) {
        List<Pending> saved = PENDING.isEmpty() ? null : PENDING.remove(player.getUUID());
        if (saved != null) {
            saved.forEach(p -> restore(player, p));
        }
    }

    private static void restore(Player player, Pending p) {
        int food = player.getFoodData().getFoodLevel();
        if (food < p.cost()) {
            return;
        }
        player.getFoodData().setFoodLevel(food - p.cost());
        if (!player.isAlive()) {
            player.drop(p.tool(), false);
        } else if (player.getItemInHand(p.hand()).isEmpty()) {
            player.setItemInHand(p.hand(), p.tool());
        } else if (!player.getInventory().add(p.tool())) {
            player.drop(p.tool(), false);
        }
    }

    private static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        OilData oil = stack.get(ARRegistry.OIL.get());
        if (oil == null || stack.is(ARRegistry.SCENT_PHIAL.get())) {
            return;
        }
        event.getToolTip().add(oil.rancid()
                ? Component.translatable("tooltip.aromara.oil.rancid").withStyle(ChatFormatting.DARK_GRAY)
                : Component.translatable("tooltip.aromara.oil.base", RedolentBundleItem.scentName(oil.scent())).withStyle(ChatFormatting.DARK_PURPLE));
    }
}
