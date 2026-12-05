package com.aromara.validation.audit;

import com.aromara.entity.BrazierCart;
import com.aromara.recipe.ImbueRecipe;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

final class PlatformChecks {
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
}
