package com.aromara.scent;

import com.aromara.ARRegistry;
import com.aromara.item.OilData;
import com.aromara.item.RedolentBundleItem;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;

/** Runs the oil effects data: worn armour on damage taken, held tools on a hit or when they would break. */
public final class OilEvents {
    private OilEvents() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(OilEvents::onIncomingDamage);
        bus.addListener(OilEvents::onToolBreak);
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
        if (hand == null || player.level().isClientSide() || broken.isEmpty()) {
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
            player.getFoodData().setFoodLevel(player.getFoodData().getFoodLevel() - (int) cost);
            ItemStack restored = broken.copyWithCount(1);
            restored.setDamageValue(restored.getMaxDamage() - 1);
            player.setItemInHand(hand, restored);
            return;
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
