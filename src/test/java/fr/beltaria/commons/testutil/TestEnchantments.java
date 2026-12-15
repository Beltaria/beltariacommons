package fr.beltaria.commons.testutil;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import org.bukkit.enchantments.Enchantment;
import org.bukkit.enchantments.EnchantmentTarget;
import org.bukkit.inventory.ItemStack;

/**
 * Les noms d'enchantements 1.8 ({@code Enchantment.getByName("DAMAGE_ALL")}), enregistres comme le fait
 * {@code CraftServer} au demarrage : sans serveur, les constantes d'{@link Enchantment} ne sont que des
 * enveloppes d'identifiant et aucun nom ne se resout. Chaque enchantement enregistre a l'identifiant de sa
 * constante, donc lui est {@code equals} : un item enchante par nom est similaire au meme item enchante
 * par constante. Enregistrement unique pour la JVM (le registre de Bukkit est statique et definitif). Copie de
 * celle de BeltariaCrates.
 */
public final class TestEnchantments {

    private static boolean registered;

    private TestEnchantments() {
    }

    @SuppressWarnings("deprecation") // identifiants numeriques : seule cle du registre d'enchantements 1.8
    public static synchronized void register() {
        if (registered) {
            return;
        }
        for (Field field : Enchantment.class.getFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != Enchantment.class) {
                continue;
            }
            try {
                Enchantment constant = (Enchantment) field.get(null);
                if (Enchantment.getById(constant.getId()) == null) {
                    Enchantment.registerEnchantment(new Named(constant.getId(), field.getName()));
                }
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("constante d'enchantement illisible : " + field.getName(), e);
            }
        }
        registered = true;
    }

    private static final class Named extends Enchantment {

        private final String name;

        Named(int id, String name) {
            super(id);
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public int getMaxLevel() {
            return 5;
        }

        @Override
        public int getStartLevel() {
            return 1;
        }

        @Override
        public EnchantmentTarget getItemTarget() {
            return EnchantmentTarget.ALL;
        }

        @Override
        public boolean conflictsWith(Enchantment other) {
            return false;
        }

        @Override
        public boolean canEnchantItem(ItemStack item) {
            return true;
        }
    }
}
