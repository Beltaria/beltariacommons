package fr.beltaria.commons.testutil;

import java.util.LinkedHashMap;
import java.util.Map;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import fr.beltaria.commons.item.ContentResolver;

/**
 * BeltariaContent en memoire, comme {@code ContentItems} : un catalogue id -> matiere, des stacks qui portent leur
 * identifiant sous {@link #ID_KEY} et dont la quantite est plafonnee a la pile. Demande un {@link ItemHarness} ouvert
 * pour construire.
 */
public final class FakeContent implements ContentResolver {

    public static final NamespacedKey ID_KEY = new NamespacedKey("beltaria_content", "id");

    /** Les enchantements que BeltariaContent pose sur ses items, par identifiant. */
    public static final Map<String, Map<Enchantment, Integer>> ENCHANTED = Map.of(
            "blessed_pick", Map.of(Enchantment.DURABILITY, 3, Enchantment.DIG_SPEED, 2));

    private final Map<String, Material> catalog = new LinkedHashMap<>();

    /**
     * hunter_sword (epee, pile de 1), mana_shard (pile de 64), relic_pearl (perle, pile de 16), blessed_pick (pioche
     * enchantee Unbreaking III et Efficiency II).
     */
    public static FakeContent standard() {
        FakeContent content = new FakeContent();
        content.catalog.put("hunter_sword", Material.DIAMOND_SWORD);
        content.catalog.put("mana_shard", Material.PRISMARINE_SHARD);
        content.catalog.put("relic_pearl", Material.ENDER_PEARL);
        content.catalog.put("blessed_pick", Material.DIAMOND_PICKAXE);
        return content;
    }

    public Map<String, Material> catalog() {
        return catalog;
    }

    @Override
    public ItemStack build(String id, int amount) {
        Material material = catalog.get(id);
        if (material == null) {
            return null;
        }
        ItemStack stack = new ItemStack(material, Math.min(amount, material.getMaxStackSize()));
        ItemMeta meta = stack.getItemMeta();
        meta.getPersistentDataContainer().set(ID_KEY, PersistentDataType.STRING, id);
        ENCHANTED.getOrDefault(id, Map.of()).forEach((enchantment, level) -> meta.addEnchant(enchantment, level, true));
        stack.setItemMeta(meta);
        return stack;
    }

    @Override
    public String idOf(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) {
            return null;
        }
        return stack.getItemMeta().getPersistentDataContainer().get(ID_KEY, PersistentDataType.STRING);
    }

    @Override
    public boolean exists(String id) {
        return catalog.containsKey(id);
    }

    @Override
    public NamespacedKey idKey() {
        return ID_KEY;
    }
}
