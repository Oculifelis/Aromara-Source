package com.aromara.mixin;

import com.aromara.scent.OilEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the oils that a held item wore out. PlayerDestroyItemEvent alone also fires when an item is only handed over. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "onEquippedItemBroken", at = @At("HEAD"))
    private void aromara$noteBrokenItem(Item item, EquipmentSlot slot, CallbackInfo ci) {
        if ((Object) this instanceof Player player && !player.level().isClientSide()) {
            OilEvents.noteBroken(player, item, slot);
        }
    }
}
