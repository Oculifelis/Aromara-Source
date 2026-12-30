package com.aromara.validation.audit;

import com.aromara.entity.BrazierCart;
import com.aromara.recipe.ImbueRecipe;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.minecraft.world.item.crafting.CraftingBookCategory;

final class PlatformChecks {
    static LivingEntity cow(ServerLevel level) {
        return EntityType.COW.create(level);
    }

    static ItemStack imbue(CraftingInput grid, ServerLevel level) {
        var recipe = new ImbueRecipe(CraftingBookCategory.MISC);
        return recipe.matches(grid, level) ? recipe.assemble(grid, level.registryAccess()) : ItemStack.EMPTY;
    }

    static void cart(BrazierCart cart) {
        var input = cart.getCapability(Capabilities.ItemHandler.ENTITY_AUTOMATION, null);
        AuditChecks.check(input != null, "cart automation capability");
        AuditChecks.check(input.insertItem(0, new ItemStack(Items.COAL, 4), false).isEmpty(), "insert cart fuel");
        AuditChecks.check(input.extractItem(0, 2, true).isEmpty() && input.extractItem(0, 2, false).isEmpty(), "cart denies simulated and actual extraction");
        AuditChecks.check(cart.getItem(0).getCount() == 4, "cart retains fuel");
    }

    static void useOn(ServerPlayer player, net.minecraft.world.entity.Entity frame) {
        player.interactOn(frame, InteractionHand.MAIN_HAND);
    }

    /** The Brazier Cart douses like the block. */
    static void cartDouse(BrazierCart cart, ServerPlayer player, ItemStack bundle) {
        cart.core().insert(new ItemStack(Items.COAL, 2));
        cart.core().insert(bundle);
        cart.core().ignite();
        AuditChecks.check(cart.core().isLit(), "cart lights");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        cart.interact(player, InteractionHand.MAIN_HAND);
        AuditChecks.check(!cart.core().isLit() && player.getMainHandItem().is(Items.BUCKET) && cart.getItem(0).getCount() == 2,
                "water bucket puts the cart out and keeps its coal");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }
}
