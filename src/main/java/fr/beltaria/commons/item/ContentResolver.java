package fr.beltaria.commons.item;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;

/**
 * Les items de BeltariaContent, vus par Commons sans dependre de content-api a la compilation. Chaque plugin
 * l'implemente sur {@code ContentItems} de content-api ; seul BeltariaContent ecrit la cle d'identifiant, et Commons
 * ne l'ecrit ni ne la connait en dur.
 *
 * <p>Thread principal, comme {@code ContentItems}.
 */
public interface ContentResolver {

    /** BeltariaContent absent : aucun item n'existe, aucun stack n'a d'identifiant. */
    ContentResolver ABSENT = new ContentResolver() {
        @Override
        public ItemStack build(String id, int amount) {
            return null;
        }

        @Override
        public String idOf(ItemStack stack) {
            return null;
        }

        @Override
        public boolean exists(String id) {
            return false;
        }

        @Override
        public NamespacedKey idKey() {
            return null;
        }
    };

    /**
     * Un nouveau stack de l'item {@code id}, celui que {@code /content give} donne.
     *
     * @param amount au moins 1 ; BeltariaContent le plafonne a la taille de pile de la matiere
     * @return un stack neuf, ou null si aucun item n'a cet identifiant
     */
    ItemStack build(String id, int amount);

    /** @return l'identifiant BeltariaContent de {@code stack}, ou null (aucun, air, null) */
    String idOf(ItemStack stack);

    /** @return si un item porte cet identifiant */
    boolean exists(String id);

    /**
     * La cle PDC de l'identifiant ({@code markerKey()} de content-api), pour que nul autre ne l'ecrive : un
     * {@code pdc:} de configuration qui la vise est refuse. Null quand BeltariaContent est absent.
     */
    NamespacedKey idKey();
}
