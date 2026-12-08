package world.bentobox.level.util;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import dev.lone.itemsadder.api.CustomStack;
import world.bentobox.bentobox.hooks.ItemsAdderHook;

class ItemsAdderItemsIconTest {

    @Test
    void itemOnlyIdNeverReachesTheBlockFactory() {
        String id = "test:token";
        ItemStack icon = mock(ItemStack.class);
        CustomStack custom = mock(CustomStack.class);
        when(custom.getItemStack()).thenReturn(icon);
        try (var blocks = mockStatic(ItemsAdderHook.class); var items = mockStatic(CustomStack.class)) {
            blocks.when(() -> ItemsAdderHook.isInRegistry(id)).thenReturn(false);
            blocks.when(() -> ItemsAdderHook.getItemStack(id)).thenThrow(new NullPointerException("not a block"));
            items.when(() -> CustomStack.getInstance(id)).thenReturn(custom);

            assertSame(icon, ItemsAdderItems.getItemStack(id).orElseThrow());
            blocks.verify(() -> ItemsAdderHook.isInRegistry(id));
            blocks.verifyNoMoreInteractions();
        }
    }

    @Test
    void registeredBlockKeepsItsExistingIcon() {
        String id = "test:block";
        ItemStack icon = mock(ItemStack.class);
        try (var blocks = mockStatic(ItemsAdderHook.class); var items = mockStatic(CustomStack.class)) {
            blocks.when(() -> ItemsAdderHook.isInRegistry(id)).thenReturn(true);
            blocks.when(() -> ItemsAdderHook.getItemStack(id)).thenReturn(Optional.of(icon));

            assertSame(icon, ItemsAdderItems.getItemStack(id).orElseThrow());
            items.verifyNoInteractions();
        }
    }

    @Test
    void registeredBlockWithNoIconFallsBackToItsItem() {
        String id = "test:block_without_icon";
        ItemStack icon = mock(ItemStack.class);
        CustomStack custom = mock(CustomStack.class);
        when(custom.getItemStack()).thenReturn(icon);
        try (var blocks = mockStatic(ItemsAdderHook.class); var items = mockStatic(CustomStack.class)) {
            blocks.when(() -> ItemsAdderHook.isInRegistry(id)).thenReturn(true);
            blocks.when(() -> ItemsAdderHook.getItemStack(id)).thenReturn(Optional.empty());
            items.when(() -> CustomStack.getInstance(id)).thenReturn(custom);

            assertSame(icon, ItemsAdderItems.getItemStack(id).orElseThrow());
        }
    }

    @Test
    void unregisteredIdProducesNoIconWithoutCallingTheBlockFactory() {
        String id = "test:missing";
        try (var blocks = mockStatic(ItemsAdderHook.class); var items = mockStatic(CustomStack.class)) {
            blocks.when(() -> ItemsAdderHook.isInRegistry(id)).thenReturn(false);
            blocks.when(() -> ItemsAdderHook.getItemStack(id)).thenThrow(new NullPointerException("not a block"));
            items.when(() -> CustomStack.getInstance(id)).thenReturn(null);

            assertTrue(ItemsAdderItems.getItemStack(id).isEmpty());
            blocks.verify(() -> ItemsAdderHook.isInRegistry(id));
            blocks.verifyNoMoreInteractions();
        }
    }
}
