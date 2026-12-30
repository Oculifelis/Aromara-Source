package com.aromara.mixin;

import com.aromara.ARRegistry;
import java.util.List;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A ritual offering stays apart from dropped items that are not offerings to the same rituals. */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
    @Inject(method = "tryToMerge", at = @At("HEAD"), cancellable = true)
    private void aromara$keepOfferingsApart(ItemEntity other, CallbackInfo ci) {
        if (!aromara$rituals((ItemEntity) (Object) this).equals(aromara$rituals(other))) {
            ci.cancel();
        }
    }

    @Unique
    private static List<?> aromara$rituals(ItemEntity item) {
        return item.hasData(ARRegistry.ELIGIBLE_RITUALS.get()) ? item.getData(ARRegistry.ELIGIBLE_RITUALS.get()) : List.of();
    }
}
