package world.bentobox.level.util;

import java.util.Optional;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;

import dev.lone.itemsadder.api.CustomStack;
import dev.lone.itemsadder.api.ItemsAdder;
import world.bentobox.bentobox.hooks.ItemsAdderHook;

public final class ItemsAdderItems {

    private ItemsAdderItems() {
    }

    public static boolean isRegistered(String id) {
        return ItemsAdderHook.isInRegistry(id) || CustomStack.isInRegistry(id);
    }

    public static boolean isAwaitingRegistry(String id) {
        return id.indexOf(':') > 0 && NamespacedKey.fromString(id) != null && !ItemsAdder.areItemsLoaded();
    }

    public static Optional<ItemStack> getItemStack(String id) {
        return ItemsAdderHook.getItemStack(id)
                .or(() -> Optional.ofNullable(CustomStack.getInstance(id)).map(CustomStack::getItemStack));
    }
}
