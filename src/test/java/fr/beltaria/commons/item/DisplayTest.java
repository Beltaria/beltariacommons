package fr.beltaria.commons.item;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import fr.beltaria.commons.testutil.FakeMeta;
import fr.beltaria.commons.testutil.ItemHarness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class DisplayTest {

    private ItemHarness server;

    @BeforeEach
    void open() {
        server = new ItemHarness();
    }

    @AfterEach
    void close() {
        server.close();
    }

    @Test
    void keyIsTheSharedCommonsKey() {
        assertEquals("beltaria_commons:display", Display.KEY.toString());
    }

    @Test
    void markWritesByteOneInPlaceAndReturnsTheSameStack() {
        ItemStack stack = new ItemStack(Material.PAPER, 3);
        assertSame(stack, Display.mark(stack));
        assertEquals((byte) 1, stack.getItemMeta().getPersistentDataContainer().get(Display.KEY,
                PersistentDataType.BYTE));
        assertEquals(3, stack.getAmount());
        assertTrue(Display.isDisplay(stack));
    }

    @Test
    void markKeepsWhatTheMetaAlreadyHad() {
        ItemStack stack = new ItemStack(Material.PAPER);
        ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName("icone");
        stack.setItemMeta(meta);
        Display.mark(stack);
        assertEquals("icone", stack.getItemMeta().getDisplayName());
    }

    @Test
    void markIsIdempotent() {
        ItemStack stack = Display.mark(new ItemStack(Material.STONE));
        Display.mark(stack);
        assertTrue(Display.isDisplay(stack));
    }

    @Test
    void markRefusesNullAndAir() {
        assertThrows(IllegalArgumentException.class, () -> Display.mark(null));
        assertThrows(IllegalArgumentException.class, () -> Display.mark(new ItemStack(Material.AIR)));
    }

    @Test
    void markRefusesAStackWithoutMeta() {
        when(server.itemFactory.getItemMeta(any())).thenReturn(null);
        assertThrows(IllegalArgumentException.class, () -> Display.mark(new ItemStack(Material.STONE)));
    }

    @Test
    void markFailsLoudlyWhenTheServerRefusesTheMeta() {
        when(server.itemFactory.isApplicable(any(ItemMeta.class), any(Material.class))).thenReturn(false);
        assertThrows(IllegalArgumentException.class, () -> Display.mark(new ItemStack(Material.STONE)));
    }

    @Test
    void unmarkedItemsAreNotDisplay() {
        assertFalse(Display.isDisplay(null));
        assertFalse(Display.isDisplay(new ItemStack(Material.AIR)));
        assertFalse(Display.isDisplay(new ItemStack(Material.STONE)));
        ItemStack named = new ItemStack(Material.STONE);
        ItemMeta meta = named.getItemMeta();
        meta.setDisplayName("x");
        named.setItemMeta(meta);
        assertFalse(Display.isDisplay(named));
    }

    @Test
    void aForgedMarkOfAnotherTypeStillCounts() {
        ItemStack stack = new ItemStack(Material.STONE);
        FakeMeta meta = (FakeMeta) stack.getItemMeta();
        meta.getPersistentDataContainer().set(Display.KEY, PersistentDataType.STRING, "oui");
        stack.setItemMeta(meta);
        assertTrue(Display.isDisplay(stack));
    }
}
