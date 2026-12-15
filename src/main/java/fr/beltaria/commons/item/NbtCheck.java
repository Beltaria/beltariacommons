package fr.beltaria.commons.item;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import org.bukkit.Bukkit;

/**
 * Si le serveur sait lire un NBT d'icone, demande au chargement. Necessaire parce que la seule entree NBT de 1.8,
 * {@code UnsafeValues.modifyItemStack}, avale une erreur de lecture (CraftMagicNumbers la journalise et rend l'item sans
 * son tag) : un {@code nbt} invalide ne pourrait jamais etre refuse par elle. L'analyseur du serveur,
 * {@code net.minecraft.server[.<version>].MojangsonParser.parse}, est appele par reflexion : ce qu'il accepte est
 * exactement ce que l'icone portera.
 */
final class NbtCheck {

    private static volatile Method parser;

    private NbtCheck() {
    }

    /** Null quand {@code nbt} se lit, sinon la raison donnee par l'analyseur (ou l'absence d'analyseur). */
    static String error(String nbt) {
        Method method;
        try {
            method = parser();
        } catch (IllegalStateException unavailable) {
            return unavailable.getMessage();
        }
        try {
            method.invoke(null, nbt);
            return null;
        } catch (InvocationTargetException refused) {
            Throwable cause = refused.getCause();
            return cause == null || cause.getMessage() == null ? String.valueOf(cause) : cause.getMessage();
        } catch (IllegalAccessException inaccessible) {
            return "verification impossible : analyseur NBT du serveur inaccessible (" + inaccessible.getMessage() + ")";
        }
    }

    private static Method parser() {
        Method found = parser;
        if (found == null) {
            found = locate();
            parser = found;
        }
        return found;
    }

    /**
     * L'analyseur de ce serveur : {@code net.minecraft.server.v1_8_R3} a cote de {@code org.bukkit.craftbukkit.v1_8_R3},
     * sinon sans version. Introuvable : la verification ne peut pas repondre, et une icone avec {@code nbt} est
     * refusee plutot que dessinee avec un NBT que personne n'a verifie.
     */
    private static Method locate() {
        String serverPackage = Bukkit.getServer() == null ? "" : Bukkit.getServer().getClass().getPackage().getName();
        String version = serverPackage.startsWith("org.bukkit.craftbukkit.v")
                ? serverPackage.substring("org.bukkit.craftbukkit.".length()) : "";
        String[] names = version.isEmpty()
                ? new String[] {"net.minecraft.server.MojangsonParser"}
                : new String[] {"net.minecraft.server." + version + ".MojangsonParser",
                    "net.minecraft.server.MojangsonParser"};
        for (String name : names) {
            try {
                return Class.forName(name).getMethod("parse", String.class);
            } catch (ClassNotFoundException | NoSuchMethodException next) {
                // le nom suivant
            }
        }
        throw new IllegalStateException("verification impossible : le serveur n'a pas d'analyseur NBT"
                + " (MojangsonParser)");
    }
}
