package fr.beltaria.commons.testutil;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;

/**
 * ItemMeta reelle pour les tests (MockBukkit n'a pas de 1.8.8) : nom, lore,
 * flags, incassable et surtout un PDC a etat — ce que le marquage des items
 * d'affichage et les items custom BeltariaContent exigent. Copie de celle de BeltariaCrates.
 */
public final class FakeMeta implements ItemMeta {

    private String displayName;
    private List<String> lore;
    private final Map<Enchantment, Integer> enchants = new LinkedHashMap<>();
    private final Set<ItemFlag> flags = EnumSet.noneOf(ItemFlag.class);
    private boolean unbreakable;
    private FakePdc pdc = new FakePdc();

    @Override
    public boolean hasDisplayName() {
        return displayName != null;
    }

    @Override
    public String getDisplayName() {
        return displayName;
    }

    @Override
    public void setDisplayName(String name) {
        this.displayName = name;
    }

    @Override
    public boolean hasLore() {
        return lore != null && !lore.isEmpty();
    }

    @Override
    public List<String> getLore() {
        return lore == null ? null : new ArrayList<>(lore);
    }

    @Override
    public void setLore(List<String> lore) {
        this.lore = lore == null ? null : new ArrayList<>(lore);
    }

    @Override
    public boolean hasEnchants() {
        return !enchants.isEmpty();
    }

    @Override
    public boolean hasEnchant(Enchantment ench) {
        return enchants.containsKey(ench);
    }

    @Override
    public int getEnchantLevel(Enchantment ench) {
        return enchants.getOrDefault(ench, 0);
    }

    @Override
    public Map<Enchantment, Integer> getEnchants() {
        return Map.copyOf(enchants);
    }

    @Override
    public boolean addEnchant(Enchantment ench, int level, boolean ignoreLevelRestriction) {
        enchants.put(ench, level);
        return true;
    }

    @Override
    public boolean removeEnchant(Enchantment ench) {
        return enchants.remove(ench) != null;
    }

    @Override
    public boolean hasConflictingEnchant(Enchantment ench) {
        return false;
    }

    @Override
    public void addItemFlags(ItemFlag... itemFlags) {
        flags.addAll(List.of(itemFlags));
    }

    @Override
    public void removeItemFlags(ItemFlag... itemFlags) {
        List.of(itemFlags).forEach(flags::remove);
    }

    @Override
    public Set<ItemFlag> getItemFlags() {
        return Set.copyOf(flags);
    }

    @Override
    public boolean hasItemFlag(ItemFlag flag) {
        return flags.contains(flag);
    }

    public boolean unbreakable() {
        return unbreakable;
    }

    /** Meta sans rien dedans : CraftBukkit la traite comme « pas de meta » (hasItemMeta faux, empilable). */
    public boolean isBlank() {
        return displayName == null && (lore == null || lore.isEmpty()) && enchants.isEmpty() && flags.isEmpty()
                && !unbreakable && pdc.isEmpty();
    }

    @Override
    public FakeMeta clone() {
        FakeMeta copy = new FakeMeta();
        copy.displayName = displayName;
        copy.lore = lore == null ? null : new ArrayList<>(lore);
        copy.enchants.putAll(enchants);
        copy.flags.addAll(flags);
        copy.unbreakable = unbreakable;
        copy.pdc = pdc.copy();
        return copy;
    }

    @Override
    public Spigot spigot() {
        return new Spigot() {
            @Override
            public void setUnbreakable(boolean value) {
                unbreakable = value;
            }

            @Override
            public boolean isUnbreakable() {
                return unbreakable;
            }
        };
    }

    @Override
    public Map<String, Object> serialize() {
        return Map.of();
    }

    @Override
    public PersistentDataContainer getPersistentDataContainer() {
        return pdc;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof FakeMeta other && Objects.equals(displayName, other.displayName)
                && Objects.equals(lore, other.lore) && enchants.equals(other.enchants) && flags.equals(other.flags)
                && unbreakable == other.unbreakable && pdc.equals(other.pdc);
    }

    @Override
    public int hashCode() {
        return Objects.hash(displayName, lore, enchants, flags, unbreakable, pdc);
    }
}
