package fr.beltaria.commons.config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.potion.PotionEffectType;

import fr.beltaria.commons.time.Durations;

/**
 * Lecture typee et stricte de la configuration, commune aux plugins Beltaria (convention "Configuration cassee" du
 * wiki).
 *
 * <p>Chaque accesseur recoit le chemin du bloc lu ({@code parent}) et la cle : l'erreur nomme le chemin complet et
 * la valeur recue. Une cle absente prend la valeur de repli ; une cle presente mais du mauvais type
 * ({@code enabled: oui}, {@code duration: 16}, {@code amount: 1.5}) est refusee par une {@link ConfigException},
 * jamais remplacee en silence par le repli. Les valeurs sont lues par {@code section.get(key)}, qui consulte aussi les
 * valeurs du jar attachees en defauts : le repli ne sert que si ni le fichier ni le jar n'ont la cle.
 *
 * <p>Sans etat, utilisable depuis n'importe quel thread sur une section qu'aucun autre thread ne modifie.
 */
public final class ConfigValues {

    /** Ticks par seconde du serveur. */
    public static final int TICKS_PER_SECOND = 20;

    /** Le caractere que l'administrateur ecrit dans le fichier, traduit en {@code §} au chargement. */
    public static final char COLOR_CODE = '&';

    /** Au-dela, {@link Durations#compact} ne sait plus ecrire la duree (999 jours). */
    private static final long MAX_TEXT_TICKS = Durations.toTicks(Duration.ofDays(999));
    private static final long MILLIS_PER_SECOND = 1000L;

    private ConfigValues() {
    }

    /** {@code parent.key}, ou {@code key} seule a la racine ({@code parent} vide ou null). */
    public static String path(String parent, String key) {
        return parent == null || parent.isEmpty() ? key : parent + "." + key;
    }

    // ---- sections

    /**
     * Sous-section, ou une section vide si la cle est absente : une configuration partielle reste utilisable.
     * Le chemin de l'erreur est celui de {@code parent}.
     *
     * @throws ConfigException si la cle porte une valeur qui n'est pas une section
     */
    public static ConfigurationSection section(ConfigurationSection parent, String key) {
        if (parent == null) {
            return new MemoryConfiguration();
        }
        Object raw = parent.get(key);
        if (raw != null && !(raw instanceof ConfigurationSection)) {
            throw new ConfigException(path(parent.getCurrentPath(), key), "section (cle: valeur) attendue, recu : "
                    + raw);
        }
        ConfigurationSection child = parent.getConfigurationSection(key);
        return child != null ? child : new MemoryConfiguration();
    }

    /**
     * Bloc {@code cle: valeur} optionnel, section ou {@code Map} (element de liste YAML), cles preservees telles
     * quelles. Absent : une section vide.
     *
     * @throws ConfigException si la valeur n'est pas un bloc (une liste, un scalaire)
     */
    public static ConfigurationSection block(ConfigurationSection section, String parent, String key) {
        Object raw = section.get(key);
        if (raw == null) {
            return new MemoryConfiguration();
        }
        if (raw instanceof ConfigurationSection child) {
            return child;
        }
        if (!(raw instanceof Map<?, ?> map)) {
            throw new ConfigException(path(parent, key), "bloc attendu (cle: valeur), recu : " + raw);
        }
        MemoryConfiguration holder = new MemoryConfiguration();
        for (Map.Entry<?, ?> field : map.entrySet()) {
            holder.set(String.valueOf(field.getKey()), field.getValue());
        }
        return holder;
    }

    /**
     * Reprojette un element de liste YAML en section, cles en minuscules. Les elements d'une liste arrivent en
     * {@code Map}, jamais en section : cette conversion permet de reutiliser les accesseurs ci-dessus.
     *
     * @param path chemin de l'element ({@code rewards[2]}), pour l'erreur
     * @throws ConfigException si l'element n'est pas un bloc
     */
    public static ConfigurationSection sectionFromListEntry(Object entry, String path) {
        if (entry instanceof ConfigurationSection section) {
            return section;
        }
        if (!(entry instanceof Map<?, ?> map)) {
            throw new ConfigException(path, "bloc attendu (cle: valeur), recu : " + entry);
        }
        MemoryConfiguration holder = new MemoryConfiguration();
        for (Map.Entry<?, ?> field : map.entrySet()) {
            holder.set(String.valueOf(field.getKey()).toLowerCase(Locale.ROOT), field.getValue());
        }
        return holder;
    }

    // ---- scalaires

    /** {@code true} ou {@code false} ; toute autre valeur ({@code oui}, {@code 1}) est refusee. */
    public static boolean bool(ConfigurationSection section, String parent, String key, boolean fallback) {
        Object raw = section.get(key);
        if (raw == null) {
            return fallback;
        }
        if (!(raw instanceof Boolean value)) {
            throw new ConfigException(path(parent, key), "true ou false attendu, recu : " + raw);
        }
        return value;
    }

    /** Texte, nombre ou booleen lu comme texte ; une liste ou une section est refusee. */
    public static String string(ConfigurationSection section, String parent, String key, String fallback) {
        Object raw = section.get(key);
        if (raw == null) {
            return fallback;
        }
        if (raw instanceof ConfigurationSection || raw instanceof List || raw instanceof Map) {
            throw new ConfigException(path(parent, key), "texte attendu, recu : " + raw);
        }
        return String.valueOf(raw);
    }

    /** Texte dont les codes {@code &} sont traduits : un message, un nom, une ligne de lore. */
    public static String text(ConfigurationSection section, String parent, String key, String fallback) {
        return colorize(string(section, parent, key, fallback));
    }

    /** Traduit les codes {@code &} ; null donne le texte vide. */
    public static String colorize(String raw) {
        return raw == null ? "" : ChatColor.translateAlternateColorCodes(COLOR_CODE, raw);
    }

    /**
     * Suite de codes couleur et rien d'autre ({@code "&c"}, {@code "&6&l"}), traduite. Ce qui n'est pas un code
     * valide survivrait a la traduction et s'afficherait tel quel : {@code "&z"} ou {@code "rouge"} sont refuses.
     */
    public static String color(ConfigurationSection section, String parent, String key, String fallback) {
        String raw = string(section, parent, key, fallback);
        String translated = colorize(raw);
        if (!ChatColor.stripColor(translated).isEmpty()) {
            throw new ConfigException(path(parent, key), "codes couleur attendus (ex : \"&c\", \"&6&l\"), recu : "
                    + raw);
        }
        return translated;
    }

    /** Entier quelconque ; un decimal ou un texte est refuse. */
    public static int integer(ConfigurationSection section, String parent, String key, int fallback) {
        return integer(section, parent, key, fallback, Integer.MIN_VALUE, Integer.MAX_VALUE);
    }

    /**
     * Entier entre {@code min} et {@code max} inclus ; un decimal ou un texte est refuse. Le repli passe la meme
     * borne.
     */
    public static int integer(ConfigurationSection section, String parent, String key, int fallback, int min,
            int max) {
        Object raw = section.get(key);
        int value = raw == null ? fallback : integer(raw, path(parent, key));
        if (value < min || value > max) {
            throw new ConfigException(path(parent, key), "valeur entre " + min + " et " + max + " attendue, recu "
                    + value);
        }
        return value;
    }

    /** Entier strictement positif. */
    public static int positiveInt(ConfigurationSection section, String parent, String key, int fallback) {
        return integer(section, parent, key, fallback, 1, Integer.MAX_VALUE);
    }

    /** Entier nul ou positif (amplificateur d'effet de potion). */
    public static int amplifier(ConfigurationSection section, String parent, String key, int fallback) {
        return integer(section, parent, key, fallback, 0, Integer.MAX_VALUE);
    }

    /**
     * Un entier lu directement, sans repli : la valeur d'une table dont la cle est la donnee
     * ({@code EFFET: niveau}). Un decimal ({@code 1.5}), un texte ou un entier hors de {@code int} est refuse.
     */
    public static int integer(Object raw, String path) {
        if (!(raw instanceof Integer || raw instanceof Long || raw instanceof Short || raw instanceof Byte)) {
            throw new ConfigException(path, "nombre entier attendu, recu : " + raw);
        }
        long value = ((Number) raw).longValue();
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            throw new ConfigException(path, "nombre entier hors bornes : " + raw);
        }
        return (int) value;
    }

    /** Entier strictement positif lu directement ({@code ENCHANTEMENT: niveau}). */
    public static int positiveInt(Object raw, String path) {
        int value = integer(raw, path);
        if (value <= 0) {
            throw new ConfigException(path, "valeur strictement positive attendue, recu " + value);
        }
        return value;
    }

    /** Nombre fini, entier ou decimal ; un texte, NaN ou l'infini est refuse. */
    public static double number(ConfigurationSection section, String parent, String key, double fallback) {
        Object raw = section.get(key);
        if (raw == null) {
            return fallback;
        }
        if (!(raw instanceof Number number)) {
            throw new ConfigException(path(parent, key), "nombre attendu, recu : " + raw);
        }
        double value = number.doubleValue();
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new ConfigException(path(parent, key), "nombre fini attendu, recu " + raw);
        }
        return value;
    }

    // ---- durees

    /**
     * Duree au format de {@link Durations} ({@code 30s}, {@code 1.5s}, {@code 5m}, {@code 1h30m}, {@code 2d}),
     * entre {@code min} et {@code max} inclus. Un nombre nu ({@code 16}) est refuse : l'unite est obligatoire.
     *
     * @param fallback duree de repli, au meme format
     */
    public static Duration duration(ConfigurationSection section, String parent, String key, String fallback,
            Duration min, Duration max) {
        return bounded(readDuration(section, parent, key, Durations.parse(fallback)), parent, key, min, max);
    }

    /** Duree au format de {@link Durations}, sans borne autre que celles du format. */
    public static Duration duration(ConfigurationSection section, String parent, String key, Duration fallback) {
        return readDuration(section, parent, key, fallback);
    }

    /** Duree d'au moins une seconde (intervalle de tache, delai) : zero n'a pas de sens. */
    public static Duration positiveDuration(ConfigurationSection section, String parent, String key,
            String fallback) {
        return duration(section, parent, key, fallback, Duration.ofSeconds(1), Duration.ofDays(999));
    }

    /** Duree nulle ou positive (une recharge a {@code 0s} est coupee). */
    public static Duration anyDuration(ConfigurationSection section, String parent, String key, String fallback) {
        return duration(section, parent, key, fallback, Duration.ZERO, Duration.ofDays(999));
    }

    private static Duration readDuration(ConfigurationSection section, String parent, String key,
            Duration fallback) {
        Object raw = section.get(key);
        if (raw == null) {
            return fallback;
        }
        if (!(raw instanceof String text)) {
            throw new ConfigException(path(parent, key), "duree attendue (exemples : 30s, 1.5s, 5m, 1h30m, 2d), recu : "
                    + raw);
        }
        try {
            return Durations.parse(text);
        } catch (IllegalArgumentException invalid) {
            throw new ConfigException(path(parent, key), invalid.getMessage());
        }
    }

    private static Duration bounded(Duration value, String parent, String key, Duration min, Duration max) {
        if (value.compareTo(min) < 0 || value.compareTo(max) > 0) {
            throw new ConfigException(path(parent, key), "duree entre " + Durations.compact(min) + " et "
                    + Durations.compact(max) + " attendue, recu " + Durations.compact(value));
        }
        return value;
    }

    /**
     * Une duree en ticks ecrite selon la convention : en texte des la seconde ({@code textKey: 1.5s}), en ticks
     * seulement sous la seconde ({@code textKey-ticks: 6}). Le texte est lu par {@link Durations#parse} puis converti
     * par {@link Durations#toTicks}, qui refuse une duree entre deux ticks en proposant les deux ecritures les plus
     * proches.
     *
     * <p>Les deux cles ne sont comparees que dans le fichier lui-meme : une cle du jar n'entre pas en conflit avec
     * celle que l'administrateur a ecrite.
     *
     * @return la duree en ticks ; {@code fallback} si aucune des deux cles n'est donnee
     * @throws ConfigException si les deux cles sont donnees, si le texte est invalide, sous la seconde ou hors du
     *         tick, ou si les ticks atteignent la seconde
     */
    public static int ticks(ConfigurationSection section, String parent, String textKey, int fallback) {
        String ticksKey = textKey + "-ticks";
        Object ownText = section.get(textKey, null);
        Object ownTicks = section.get(ticksKey, null);
        if (ownText != null && ownTicks != null) {
            throw new ConfigException(path(parent, textKey), textKey + " ou " + ticksKey + ", pas les deux");
        }
        Object text = ownText != null ? ownText : ownTicks != null ? null : section.get(textKey);
        if (text == null) {
            Object rawTicks = ownTicks != null ? ownTicks : section.get(ticksKey);
            if (rawTicks == null) {
                return fallback;
            }
            String ticksPath = path(parent, ticksKey);
            int ticks = integer(rawTicks, ticksPath);
            if (ticks < 0) {
                throw new ConfigException(ticksPath, "nombre de ticks negatif : " + ticks);
            }
            if (ticks >= TICKS_PER_SECOND) {
                throw new ConfigException(ticksPath, "en ticks seulement sous la seconde (19 au plus), recu " + ticks
                        + (ticks < MAX_TEXT_TICKS ? " : ecris " + textKey + ": " + seconds(ticks)
                                : " : duree trop longue"));
            }
            return ticks;
        }
        String textPath = path(parent, textKey);
        if (!(text instanceof String written)) {
            throw new ConfigException(textPath, "duree en texte attendue (1s, 1.5s, 2s), recu : " + text);
        }
        long ticks;
        try {
            ticks = Durations.toTicks(Durations.parse(written));
        } catch (IllegalArgumentException invalid) {
            throw new ConfigException(textPath, invalid.getMessage());
        }
        if (ticks < TICKS_PER_SECOND) {
            throw new ConfigException(textPath, "sous la seconde, la duree s'ecrit en ticks : ecris " + ticksKey + ": "
                    + ticks);
        }
        if (ticks > Integer.MAX_VALUE) {
            throw new ConfigException(textPath, "duree trop longue, recu : " + text);
        }
        return (int) ticks;
    }

    private static String seconds(int ticks) {
        return Durations.compact(Durations.TICK.multipliedBy(ticks));
    }

    /**
     * Ancienne ecriture d'une duree en secondes ({@code 2.5}), en millisecondes arrondies ; zero est accepte. Les
     * nouvelles cles s'ecrivent en texte ({@link #duration}).
     */
    public static long millisFromSeconds(ConfigurationSection section, String parent, String key,
            double fallback) {
        double value = number(section, parent, key, fallback);
        if (value < 0.0D || value > Long.MAX_VALUE / MILLIS_PER_SECOND) {
            throw new ConfigException(path(parent, key), "duree en secondes entre 0 et "
                    + Long.MAX_VALUE / MILLIS_PER_SECOND + " attendue, recu " + value);
        }
        return Math.round(value * MILLIS_PER_SECOND);
    }

    // ---- listes

    /** Liste de textes simples ; une valeur qui n'est pas une liste, ou un element liste ou bloc, est refuse. */
    public static List<String> stringList(ConfigurationSection section, String parent, String key,
            List<String> fallback) {
        Object raw = section.get(key);
        if (raw == null) {
            return fallback;
        }
        if (!(raw instanceof List<?> list)) {
            throw new ConfigException(path(parent, key), "liste attendue, recu : " + raw);
        }
        List<String> values = new ArrayList<>(list.size());
        for (Object entry : list) {
            if (entry == null || entry instanceof List || entry instanceof Map
                    || entry instanceof ConfigurationSection) {
                throw new ConfigException(path(parent, key), "liste de textes attendue, element recu : " + entry);
            }
            values.add(String.valueOf(entry));
        }
        return Collections.unmodifiableList(values);
    }

    /** {@link #stringList} dont les codes {@code &} sont traduits (lignes de lore, de message). */
    public static List<String> textList(ConfigurationSection section, String parent, String key,
            List<String> fallback) {
        Object raw = section.get(key);
        if (raw == null) {
            return fallback;
        }
        List<String> lines = stringList(section, parent, key, List.of());
        List<String> translated = new ArrayList<>(lines.size());
        for (String line : lines) {
            translated.add(colorize(line));
        }
        return Collections.unmodifiableList(translated);
    }

    // ---- noms Bukkit

    /** Matiere Bukkit 1.8 par son nom ({@code DIAMOND_SWORD}, casse et espaces autour ignores). */
    public static Material material(String raw, String path) {
        if (raw == null) {
            throw new ConfigException(path, "matiere absente");
        }
        Material material = Material.matchMaterial(raw.trim());
        if (material == null) {
            throw new ConfigException(path, "matiere inconnue : " + raw
                    + " (utiliser les noms Bukkit 1.8.8, ex : PAPER, FEATHER, NETHER_STAR)");
        }
        return material;
    }

    /** Matiere optionnelle ; absente, le repli. */
    public static Material material(ConfigurationSection section, String parent, String key, Material fallback) {
        String raw = string(section, parent, key, null);
        return raw == null ? fallback : material(raw, path(parent, key));
    }

    public static PotionEffectType potionEffect(String raw, String path) {
        if (raw == null) {
            throw new ConfigException(path, "effet de potion absent");
        }
        PotionEffectType type = PotionEffectType.getByName(raw.trim());
        if (type == null) {
            throw new ConfigException(path, "effet de potion inconnu : " + raw
                    + " (utiliser les noms Bukkit, ex : INCREASE_DAMAGE, JUMP, INVISIBILITY)");
        }
        return type;
    }

    public static Enchantment enchantment(String raw, String path) {
        if (raw == null) {
            throw new ConfigException(path, "enchantement absent");
        }
        Enchantment enchantment = Enchantment.getByName(raw.trim().toUpperCase(Locale.ROOT));
        if (enchantment == null) {
            throw new ConfigException(path, "enchantement inconnu : " + raw
                    + " (utiliser les noms Bukkit, ex : PROTECTION_ENVIRONMENTAL, DURABILITY, ARROW_DAMAGE)");
        }
        return enchantment;
    }

    /** Constante d'une enum par son nom, casse et espaces autour ignores. */
    public static <E extends Enum<E>> E enumValue(Class<E> type, String raw, String path) {
        if (raw == null) {
            throw new ConfigException(path, "valeur absente");
        }
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            throw new ConfigException(path, "valeur inconnue pour " + type.getSimpleName() + " : " + raw);
        }
    }
}
