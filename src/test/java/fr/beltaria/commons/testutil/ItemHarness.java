package fr.beltaria.commons.testutil;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.UnsafeValues;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

/**
 * Le peu de serveur 1.8.8 qu'un item demande (MockBukkit n'a pas de 1.8.8) : static-mock de {@link Bukkit} avec une
 * fabrique de meta reelle ({@link FakeMeta}, PDC a etat) et un {@code modifyItemStack} qui note chaque NBT applique.
 * Reprise du BukkitHarness de BeltariaCrates. Try-with-resources obligatoire (le mock est lie au thread).
 */
@SuppressWarnings("deprecation") // UnsafeValues.modifyItemStack : seule entree NBT en 1.8
public final class ItemHarness implements AutoCloseable {

    public final MockedStatic<Bukkit> bukkit;
    public final ItemFactory itemFactory = mock(ItemFactory.class);
    public final UnsafeValues unsafe = mock(UnsafeValues.class);
    /** Chaque NBT passe a {@code modifyItemStack}, dans l'ordre. */
    public final List<String> appliedNbt = new ArrayList<>();

    public ItemHarness() {
        TestEnchantments.register();
        bukkit = Mockito.mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getItemFactory).thenReturn(itemFactory);
        bukkit.when(Bukkit::getUnsafe).thenReturn(unsafe);
        lenient().when(itemFactory.getItemMeta(any())).thenAnswer(inv -> new FakeMeta());
        lenient().when(itemFactory.isApplicable(any(ItemMeta.class), any(Material.class))).thenReturn(true);
        lenient().when(itemFactory.asMetaFor(any(ItemMeta.class), any(Material.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        // Comme CraftItemFactory : une meta vide vaut « pas de meta ».
        lenient().when(itemFactory.equals(any(), any()))
                .thenAnswer(inv -> Objects.equals(blankToNull(inv.getArgument(0)), blankToNull(inv.getArgument(1))));
        // Comme CraftMagicNumbers.modifyItemStack : le NBT REMPLACE tout le tag (setTag), il ne s'y ajoute pas. Le
        // tag analyse n'est pas modelise : l'item ressort sans rien de ce qu'il portait.
        lenient().when(unsafe.modifyItemStack(any(ItemStack.class), anyString())).thenAnswer(inv -> {
            ItemStack stack = inv.getArgument(0);
            appliedNbt.add(inv.getArgument(1));
            stack.setItemMeta(new FakeMeta());
            return stack;
        });
    }

    private static ItemMeta blankToNull(ItemMeta meta) {
        return meta instanceof FakeMeta fake && fake.isBlank() ? null : meta;
    }

    @Override
    public void close() {
        bukkit.close();
    }
}
