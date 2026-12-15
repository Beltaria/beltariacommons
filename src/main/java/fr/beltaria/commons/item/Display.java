package fr.beltaria.commons.item;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * La marque des items d'affichage (icones de menu, apercus, vitrines), commune a tous les plugins Beltaria : un item
 * marque n'est jamais un vrai item, et chaque plugin le refuse a la vente, au craft, au depot et a l'echange.
 *
 * <p>La cle est une chaine fixe, {@code beltaria_commons:display} (BYTE 1) : la relocalisation de Commons dans chaque
 * plugin ne la change pas, un plugin reconnait donc la marque posee par un autre.
 *
 * <p>Thread principal, comme toute lecture d'ItemMeta.
 */
public final class Display {

    /** {@code beltaria_commons:display}. */
    public static final NamespacedKey KEY = new NamespacedKey("beltaria_commons", "display");

    private static final byte MARKED = 1;

    private Display() {
    }

    /**
     * Pose la marque sur {@code stack}, en place.
     *
     * @return {@code stack}, pour enchainer
     * @throws IllegalArgumentException si {@code stack} est null ou de l'air (pas de meta ou porter la marque)
     */
    public static ItemStack mark(ItemStack stack) {
        if (stack == null || stack.getType() == Material.AIR) {
            throw new IllegalArgumentException("marque d'affichage impossible sur un item vide : " + stack);
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            throw new IllegalArgumentException("marque d'affichage impossible, pas de meta : " + stack.getType());
        }
        meta.getPersistentDataContainer().set(KEY, PersistentDataType.BYTE, MARKED);
        if (!stack.setItemMeta(meta)) {
            throw new IllegalArgumentException("marque d'affichage refusee par le serveur pour " + stack.getType());
        }
        return stack;
    }

    /**
     * Si {@code stack} porte la marque, quel que soit le type de sa valeur : une cle forgee avec un autre type compte
     * aussi comme affichage, pour etre refusee.
     *
     * @return false pour null, l'air et un item sans meta
     */
    public static boolean isDisplay(ItemStack stack) {
        if (stack == null || stack.getType() == Material.AIR || !stack.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = stack.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(KEY);
    }
}
