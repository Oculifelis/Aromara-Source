package com.aromara.validation.audit;

import com.aromara.entity.BrazierCart;
import com.aromara.recipe.ImbueRecipe;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

final class PlatformChecks {
    static LivingEntity cow(ServerLevel level) {
        return EntityType.COW.create(level, EntitySpawnReason.COMMAND);
    }

    static ItemStack imbue(CraftingInput grid, ServerLevel level) {
        var recipe = ImbueRecipe.INSTANCE;
        return recipe.matches(grid, level) ? recipe.assemble(grid) : ItemStack.EMPTY;
    }

    static void cart(BrazierCart cart) {
        var input = cart.getCapability(Capabilities.Item.ENTITY_AUTOMATION, null);
        AuditChecks.check(input != null, "cart automation capability");
        var coal = ItemResource.of(Items.COAL);
        try (var tx = Transaction.openRoot()) {
            AuditChecks.check(input.insert(0, coal, 4, tx) == 4, "insert cart fuel");
            tx.commit();
        }
        try (var tx = Transaction.openRoot()) {
            AuditChecks.check(input.extract(0, coal, 2, tx) == 0 && input.extract(coal, 2, tx) == 0, "cart denies slot and bulk extraction");
            tx.commit();
        }
        AuditChecks.check(cart.getItem(0).getCount() == 4, "cart retains fuel");
    }

    static void useOn(ServerPlayer player, net.minecraft.world.entity.Entity frame) {
        player.interactOn(frame, InteractionHand.MAIN_HAND, frame.position());
    }

    /** The Brazier Cart douses like the block. */
    static void cartDouse(BrazierCart cart, ServerPlayer player, ItemStack bundle) {
        cart.core().insert(new ItemStack(Items.COAL, 2));
        cart.core().insert(bundle);
        cart.core().ignite();
        AuditChecks.check(cart.core().isLit(), "cart lights");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        cart.interact(player, InteractionHand.MAIN_HAND, cart.position());
        AuditChecks.check(!cart.core().isLit() && player.getMainHandItem().is(Items.BUCKET) && cart.getItem(0).getCount() == 2,
                "water bucket puts the cart out and keeps its coal");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }
}
