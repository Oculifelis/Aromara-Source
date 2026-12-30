package com.aromara;

import com.aromara.entity.BrazierCart;
import com.aromara.item.BrazierCartItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The Brazier Cart group ({@code features.brazier_cart}). Its fields add to the shared registers when the class loads,
 * which {@link Aromara} only does while the group is on, so a switched-off group registers nothing.
 */
public final class ARCart {
    public static final DeferredItem<BrazierCartItem> BRAZIER_CART = ARRegistry.item("brazier_cart", BrazierCartItem::new, p -> p.stacksTo(1));
    public static final DeferredHolder<EntityType<?>, EntityType<BrazierCart>> BRAZIER_CART_TYPE = ARRegistry.ENTITY_TYPES.register("brazier_cart",
            id -> EntityType.Builder.<BrazierCart>of(BrazierCart::new, MobCategory.MISC).noLootTable().sized(0.98f, 0.7f)
                    .passengerAttachments(0.1875f).clientTrackingRange(8).build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    private ARCart() {
    }

    /** Loads the class (so its fields register) and hooks the cart's coal slot up for hoppers and cart loaders. */
    static void init(net.neoforged.bus.api.IEventBus modBus) {
        modBus.addListener(ARCart::registerCapabilities);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        // The cart refuses to give coal back.
        event.registerEntity(Capabilities.Item.ENTITY, BRAZIER_CART_TYPE.get(), (cart, ctx) -> cart.fuelInput());
        event.registerEntity(Capabilities.Item.ENTITY_AUTOMATION, BRAZIER_CART_TYPE.get(), (cart, side) -> cart.fuelInput());
    }
}
