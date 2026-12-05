package com.aromara.validation.audit;

import com.aromara.entity.BrazierCart;
import com.aromara.recipe.ImbueRecipe;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.minecraft.world.item.crafting.CraftingBookCategory;

final class PlatformChecks {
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
}
