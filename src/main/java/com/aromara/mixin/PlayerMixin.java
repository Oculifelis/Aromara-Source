package com.aromara.mixin;

import com.aromara.scent.OilEvents;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Player.class)
public abstract class PlayerMixin {
    @WrapMethod(method = "attack", require = 0)
    private void aromara$restoreFakePlayerWeaponAfterAttack(Entity target, Operation<Void> original) {
        if ((Object) this instanceof FakePlayer player) {
            OilEvents.duringFakeAttack(player, () -> original.call(target));
        } else {
            original.call(target);
        }
    }
}
