package fr.beltaria.commons.item;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import fr.beltaria.commons.config.ConfigError;
import fr.beltaria.commons.config.ConfigException;
import fr.beltaria.commons.config.ConfigValues;

/**
 * "Un item" dans la configuration de tout plugin Beltaria : une seule ecriture, lue ici, qui donne toutes ses erreurs
 * d'un coup.
 *
 * <pre>
 * reward:
 *   content-id: hunter_sword        # un item de BeltariaContent ; OU
 *   material: DIAMOND_SWORD         # une matiere Bukkit 1.8, avec
 *   data: 0                         #   sa valeur de donnee (material seulement)
 *   amount: 1                       # ou "2-5" (tire a chaque construction), dans la taille de pile
 *   name: "&amp;fLame du chasseur"      # codes &amp; traduits
 *   glow: false                     # lueur (Unbreaking I cache), pas avec enchantments
 *   enchantments: { DAMAGE_ALL: 3 } # noms Bukkit
 *   pdc:
 *     "beltaria_shop:prix": 12      # scalaire : type de la valeur YAML
 *     "beltaria_shop:rang": { type: byte, value: 2 }
 *   display: true                   # icone : marque d'affichage (Display), seule a accepter
 *   lore: ["&amp;7Ligne"]               #   lore
 *   nbt: '{HideFlags:63}'           #   et NBT brut
 * </pre>
 *
 * <p>{@code content-id} et {@code material} s'excluent ; l'un des deux est obligatoire. Refuses, avec l'ecriture a
 * utiliser : {@code item:}, {@code id:}, {@code enchants:}, un identifiant seul a la place du bloc, un {@code pdc:} en
 * liste de {@code {key, value}}, un {@code pdc:} qui ecrit la marque d'affichage ou la cle d'identifiant de
 * BeltariaContent. Le lore et le NBT ne vont que sur une icone : le lore d'un vrai item vient de ses LoreSections.
 * Un item de BeltariaContent garde ce qu'il porte : pas de {@code nbt} (il remplacerait tout son tag), pas de
 * {@code glow} s'il est deja enchante, pas d'enchantement qu'il porte deja. Une cle inconnue est un avertissement, pas
 * une erreur.
 *
 * <p>Immuable. {@link #describe()} rend le bloc que {@link #parse} relit a l'identique.
 *
 * @param contentId    identifiant BeltariaContent, ou null pour un item de matiere
 * @param material     la matiere, ou null pour un item de BeltariaContent
 * @param data         valeur de donnee, 0 pour un item de BeltariaContent
 * @param amount       quantite, fixe ou tiree
 * @param name         nom avec ses codes {@code &}, ou null (le nom de l'item)
 * @param lore         lignes avec leurs codes {@code &}, vide sauf sur une icone
 * @param glow         lueur d'enchantement
 * @param enchantments enchantements et niveaux, non modifiable
 * @param pdc          valeurs PDC ecrites sur l'item
 * @param nbt          NBT brut, null sauf sur une icone
 * @param display      icone : porte la marque {@link Display}
 */
public record ItemSpec(String contentId, Material material, short data, Amount amount, String name,
        List<String> lore, boolean glow, Map<Enchantment, Integer> enchantments, PdcValues pdc, String nbt,
        boolean display) {

    /** Les champs de la syntaxe. */
    public static final Set<String> FIELDS = Set.of("content-id", "material", "data", "amount", "name", "lore",
            "glow", "enchantments", "pdc", "nbt", "display");

    /** Anciennes ecritures refusees, avec celle qui les remplace. */
    private static final Map<String, String> REPLACED = Map.of(
            "item", "ecrire content-id: <id> (item de BeltariaContent) ou material: <MATIERE>",
            "id", "ecrire content-id: <id>",
            "enchants", "ecrire enchantments: { NOM: niveau }");

    private static final Pattern RANGE = Pattern.compile("\\s*(\\d{1,3})\\s*-\\s*(\\d{1,3})\\s*");
    private static final int MAX_STACK = 64;
    /** Espace de cles de BeltariaContent par la convention beltaria_&lt;plugin&gt;, reserve quand il est absent. */
    private static final String CONTENT_NAMESPACE = "beltaria_content";
    private static final Pattern NUMERIC_ID = Pattern.compile("\\s*\\d+\\s*");

    /**
     * Quantite d'un item : {@code min == max} pour une quantite fixe.
     *
     * @param min au moins 1
     * @param max au moins {@code min}, au plus 64
     */
    public record Amount(int min, int max) {

        public static final Amount ONE = new Amount(1, 1);

        public Amount {
            if (min < 1 || max < min || max > MAX_STACK) {
                throw new IllegalArgumentException("quantite " + min + "-" + max + " hors de 1-" + MAX_STACK);
            }
        }

        public boolean fixed() {
            return min == max;
        }

        /** Une quantite tiree uniformement entre {@code min} et {@code max} inclus. */
        public int roll(RandomGenerator random) {
            return fixed() ? min : random.nextInt(min, max + 1);
        }

        /** {@code 3} ou {@code "2-5"}, tel que la configuration l'ecrit. */
        Object describe() {
            return fixed() ? (Object) min : min + "-" + max;
        }
    }

    /**
     * Resultat d'une lecture : la spec, ou toutes les erreurs.
     *
     * @param path     chemin du bloc lu
     * @param spec     la spec ; null si {@code errors} n'est pas vide
     * @param errors   chaque refus, chemin et raison ; vide si la spec est valide
     * @param warnings cles inconnues (fautes de frappe), qui n'empechent pas la lecture
     */
    public record Parsed(String path, ItemSpec spec, List<ConfigError> errors, List<ConfigError> warnings) {

        public Parsed {
            errors = List.copyOf(errors);
            warnings = List.copyOf(warnings);
            if ((spec == null) == errors.isEmpty()) {
                throw new IllegalArgumentException("une spec sans erreur, ou des erreurs sans spec");
            }
        }

        public boolean ok() {
            return spec != null;
        }

        /**
         * La spec.
         *
         * @throws ConfigException portant toutes les erreurs, une par ligne, si la lecture a echoue
         */
        public ItemSpec orThrow() {
            if (spec != null) {
                return spec;
            }
            throw new ConfigException(path, errors.size() == 1 ? errors.get(0).toString()
                    : errors.size() + " erreurs :\n" + errors.stream().map(ConfigError::toString)
                            .collect(Collectors.joining("\n")));
        }
    }

    public ItemSpec {
        if ((contentId == null) == (material == null)) {
            throw new IllegalArgumentException("content-id ou material, exactement un des deux");
        }
        if (material == Material.AIR) {
            throw new IllegalArgumentException("material AIR");
        }
        if (contentId != null && data != 0) {
            throw new IllegalArgumentException("data avec content-id");
        }
        if (contentId != null && nbt != null) {
            throw new IllegalArgumentException("nbt avec content-id : il remplacerait le tag de l'item");
        }
        if (data < 0) {
            throw new IllegalArgumentException("data negative : " + data);
        }
        Objects.requireNonNull(amount, "amount");
        lore = List.copyOf(lore);
        enchantments = Map.copyOf(enchantments);
        Objects.requireNonNull(pdc, "pdc");
        if (!display && (!lore.isEmpty() || nbt != null)) {
            throw new IllegalArgumentException("lore et nbt seulement sur une icone (display)");
        }
        if (glow && !enchantments.isEmpty()) {
            throw new IllegalArgumentException("glow avec des enchantements");
        }
        enchantments.values().forEach(level -> {
            if (level < 1 || level > Short.MAX_VALUE) {
                throw new IllegalArgumentException("niveau d'enchantement hors de 1-" + Short.MAX_VALUE + " : " + level);
            }
        });
    }

    // ---- lecture

    /** {@link #parse(Object, String, ContentResolver, Set)} sans autre cle admise dans le bloc. */
    public static Parsed parse(Object raw, String path, ContentResolver content) {
        return parse(raw, path, content, Set.of());
    }

    /**
     * Lit un item : une {@link ConfigurationSection} ou une {@code Map} (element de liste YAML). Ne leve jamais pour une
     * entree invalide : chaque refus est dans {@link Parsed#errors()}.
     *
     * @param path      chemin du bloc, prefixe de chaque erreur
     * @param content   BeltariaContent ({@link ContentResolver#ABSENT} sans lui : tout {@code content-id} est refuse)
     * @param otherKeys cles du plugin dans le meme bloc, ni lues ni signalees ({@code slot}, {@code price})
     */
    public static Parsed parse(Object raw, String path, ContentResolver content, Set<String> otherKeys) {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(content, "content");
        Objects.requireNonNull(otherKeys, "otherKeys");
        List<ConfigError> errors = new ArrayList<>();
        List<ConfigError> warnings = new ArrayList<>();
        Map<String, Object> block = asBlock(raw);
        if (block == null) {
            errors.add(new ConfigError(path, raw instanceof String id
                    ? "un identifiant seul n'est pas un item : ecrire content-id: " + id + " (ou material: <MATIERE>)"
                    : "bloc d'item attendu (content-id: ... ou material: ...), recu : " + raw));
            return new Parsed(path, null, errors, warnings);
        }
        for (String key : block.keySet()) {
            String replacement = REPLACED.get(key);
            if (replacement != null) {
                errors.add(new ConfigError(at(path, key), "ecriture refusee : " + replacement));
            } else if (!FIELDS.contains(key) && !otherKeys.contains(key)) {
                warnings.add(new ConfigError(at(path, key), "cle inconnue, ignoree (champs : content-id, material,"
                        + " data, amount, name, lore, glow, enchantments, pdc, nbt, display)"));
            }
        }

        boolean display = bool(block, "display", path, errors);
        Object rawId = block.get("content-id");
        Object rawMaterial = block.get("material");
        String contentId = null;
        Material material = null;
        int maxStack = MAX_STACK;
        Map<Enchantment, Integer> contentEnchantments = Map.of();
        if (rawId != null && rawMaterial != null) {
            errors.add(new ConfigError(path, "content-id et material s'excluent : un item de BeltariaContent a sa"
                    + " propre matiere"));
        } else if (rawId == null && rawMaterial == null) {
            errors.add(new ConfigError(path, "content-id: <id> ou material: <MATIERE> attendu"));
        } else if (rawId != null) {
            contentId = contentId(rawId, at(path, "content-id"), content, errors);
            if (contentId != null) {
                ItemStack probe = content.build(contentId, 1);
                if (probe == null) {
                    errors.add(new ConfigError(at(path, "content-id"), "BeltariaContent ne construit pas " + contentId));
                    contentId = null;
                } else {
                    maxStack = Math.min(MAX_STACK, probe.getMaxStackSize());
                    contentEnchantments = probe.getEnchantments();
                }
            }
        } else {
            material = material(rawMaterial, at(path, "material"), errors);
            if (material != null) {
                maxStack = Math.min(MAX_STACK, material.getMaxStackSize());
            }
        }

        short data = 0;
        Object rawData = block.get("data");
        if (rawData != null) {
            if (rawId != null) {
                errors.add(new ConfigError(at(path, "data"), "rien attendu avec content-id : la donnee est celle de"
                        + " l'item de BeltariaContent"));
            } else {
                Integer value = whole(rawData, at(path, "data"), 0, Short.MAX_VALUE, errors);
                data = value == null ? 0 : value.shortValue();
            }
        }

        Amount amount = amount(block.get("amount"), at(path, "amount"), maxStack, errors);
        String name = text(block.get("name"), at(path, "name"), errors);
        List<String> lore = lore(block.get("lore"), at(path, "lore"), display, errors);
        boolean glow = bool(block, "glow", path, errors);
        Map<Enchantment, Integer> enchantments = enchantments(block.get("enchantments"), at(path, "enchantments"),
                errors);
        if (glow && !enchantments.isEmpty()) {
            errors.add(new ConfigError(at(path, "glow"), "inutile avec enchantments : l'item brille deja"));
        }
        // Un item de BeltariaContent garde ses enchantements : la lueur (Unbreaking I) ou un niveau ecrit ici les
        // remplacerait en silence.
        if (glow && !contentEnchantments.isEmpty()) {
            errors.add(new ConfigError(at(path, "glow"), "inutile : l'item de BeltariaContent est deja enchante"));
        }
        for (Enchantment enchantment : enchantments.keySet()) {
            if (contentEnchantments.containsKey(enchantment)) {
                errors.add(new ConfigError(at(at(path, "enchantments"), enchantment.getName()), "l'item de"
                        + " BeltariaContent porte deja " + enchantment.getName() + " : son niveau se change dans"
                        + " BeltariaContent"));
            }
        }

        PdcValues pdc = PdcValues.EMPTY;
        Object rawPdc = block.get("pdc");
        if (rawPdc != null) {
            // Une cle a un seul proprietaire : tout l'espace de BeltariaContent est a lui (son identifiant compris,
            // meme quand il est absent : sinon une config forgerait des items qu'il reconnaitrait a son retour).
            NamespacedKey idKey = content.idKey();
            String contentSpace = idKey != null ? idKey.getNamespace() : CONTENT_NAMESPACE;
            pdc = PdcValues.parse(rawPdc, at(path, "pdc"), key -> {
                if (key.equals(Display.KEY)) {
                    return "marque d'affichage de Commons : ecrire display: true";
                }
                if (key.getNamespace().equals(contentSpace)) {
                    return "cle de BeltariaContent, ecrite par lui seul (identifiant : ecrire content-id: <id>)";
                }
                return null;
            }, errors);
        }

        String nbt = nbt(block.get("nbt"), at(path, "nbt"), display, errors);
        if (nbt != null && rawId != null) {
            // modifyItemStack remplace tout le tag : identifiant, nom et PDC de BeltariaContent seraient effaces
            errors.add(new ConfigError(at(path, "nbt"), "pas avec content-id : le NBT remplacerait celui de l'item de"
                    + " BeltariaContent"));
            nbt = null;
        }

        if (!errors.isEmpty()) {
            return new Parsed(path, null, errors, warnings);
        }
        return new Parsed(path, new ItemSpec(contentId, material, data, amount, name, lore, glow, enchantments, pdc,
                nbt, display), errors, warnings);
    }

    private static String at(String path, String key) {
        return ConfigValues.path(path, key);
    }

    /** Une section ou une Map en table ordonnee a cles textes ; null pour tout le reste. */
    static Map<String, Object> asBlock(Object raw) {
        if (raw instanceof ConfigurationSection section) {
            return new LinkedHashMap<>(section.getValues(false));
        }
        if (raw instanceof Map<?, ?> map) {
            Map<String, Object> block = new LinkedHashMap<>();
            map.forEach((key, value) -> block.put(String.valueOf(key), value));
            return block;
        }
        return null;
    }

    private static boolean bool(Map<String, Object> block, String key, String path, List<ConfigError> errors) {
        Object raw = block.get(key);
        if (raw == null) {
            return false;
        }
        if (raw instanceof Boolean flag) {
            return flag;
        }
        errors.add(new ConfigError(at(path, key), "true ou false attendu, recu : " + raw));
        return false;
    }

    private static String contentId(Object raw, String path, ContentResolver content, List<ConfigError> errors) {
        if (!(raw instanceof String text) || text.isBlank()) {
            errors.add(new ConfigError(path, "identifiant BeltariaContent attendu (texte), recu : " + raw));
            return null;
        }
        String id = text.trim();
        if (!content.exists(id)) {
            errors.add(new ConfigError(path, content == ContentResolver.ABSENT
                    ? "BeltariaContent absent : " + id + " ne peut pas etre construit"
                    : "item inconnu de BeltariaContent : " + id));
            return null;
        }
        return id;
    }

    private static Material material(Object raw, String path, List<ConfigError> errors) {
        if (!(raw instanceof String text)) {
            errors.add(new ConfigError(path, "nom de matiere Bukkit 1.8 attendu (ex : DIAMOND_SWORD), recu : " + raw));
            return null;
        }
        if (NUMERIC_ID.matcher(text).matches()) {
            // matchMaterial accepte les identifiants numeriques 1.8 ; la convention n'ecrit que les noms
            errors.add(new ConfigError(path, "nom de matiere Bukkit attendu, pas un identifiant numerique : " + text));
            return null;
        }
        try {
            Material material = ConfigValues.material(text, path);
            if (material == Material.AIR) {
                errors.add(new ConfigError(path, "AIR n'est pas un item"));
                return null;
            }
            return material;
        } catch (ConfigException refused) {
            errors.add(new ConfigError(refused.path(), refused.problem()));
            return null;
        }
    }

    private static Integer whole(Object raw, String path, int min, int max, List<ConfigError> errors) {
        int value;
        try {
            value = ConfigValues.integer(raw, path);
        } catch (ConfigException refused) {
            errors.add(new ConfigError(refused.path(), refused.problem()));
            return null;
        }
        if (value < min || value > max) {
            errors.add(new ConfigError(path, "entier entre " + min + " et " + max + " attendu, recu " + value));
            return null;
        }
        return value;
    }

    private static Amount amount(Object raw, String path, int maxStack, List<ConfigError> errors) {
        if (raw == null) {
            return Amount.ONE;
        }
        int min;
        int max;
        if (raw instanceof String text) {
            Matcher range = RANGE.matcher(text);
            if (!range.matches()) {
                errors.add(new ConfigError(path, "nombre ou intervalle \"min-max\" attendu (ex : 3, \"2-5\"), recu : "
                        + raw));
                return Amount.ONE;
            }
            min = Integer.parseInt(range.group(1));
            max = Integer.parseInt(range.group(2));
            if (min > max) {
                errors.add(new ConfigError(path, "intervalle a l'envers, ecrire \"" + max + "-" + min + "\""));
                return Amount.ONE;
            }
        } else {
            Integer value = whole(raw, path, Integer.MIN_VALUE, Integer.MAX_VALUE, errors);
            if (value == null) {
                return Amount.ONE;
            }
            min = value;
            max = value;
        }
        if (min < 1 || max > maxStack) {
            errors.add(new ConfigError(path, "quantite entre 1 et " + maxStack + " (taille de pile de l'item)"
                    + " attendue, recu : " + raw));
            return Amount.ONE;
        }
        return new Amount(min, max);
    }

    private static String text(Object raw, String path, List<ConfigError> errors) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof String || raw instanceof Number) {
            return String.valueOf(raw);
        }
        errors.add(new ConfigError(path, "texte attendu, recu : " + raw));
        return null;
    }

    private static List<String> lore(Object raw, String path, boolean display, List<ConfigError> errors) {
        if (raw == null) {
            return List.of();
        }
        if (!display) {
            errors.add(new ConfigError(path, "lore seulement sur une icone (display: true) : le lore d'un vrai item"
                    + " vient de ses LoreSections"));
            return List.of();
        }
        if (!(raw instanceof List<?> lines)) {
            errors.add(new ConfigError(path, "liste de lignes attendue, recu : " + raw));
            return List.of();
        }
        List<String> lore = new ArrayList<>(lines.size());
        for (int i = 0; i < lines.size(); i++) {
            String line = text(lines.get(i), path + "[" + i + "]", errors);
            if (line != null) {
                lore.add(line);
            } else if (lines.get(i) == null) {
                errors.add(new ConfigError(path + "[" + i + "]", "ligne vide : ecrire \"\""));
            }
        }
        return lore;
    }

    private static Map<Enchantment, Integer> enchantments(Object raw, String path, List<ConfigError> errors) {
        if (raw == null) {
            return Map.of();
        }
        Map<String, Object> block = asBlock(raw);
        if (block == null) {
            errors.add(new ConfigError(path, "bloc { NOM: niveau } attendu, recu : " + raw));
            return Map.of();
        }
        Map<Enchantment, Integer> enchantments = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : block.entrySet()) {
            String entryPath = at(path, entry.getKey());
            Enchantment enchantment;
            try {
                enchantment = ConfigValues.enchantment(entry.getKey(), entryPath);
            } catch (ConfigException refused) {
                errors.add(new ConfigError(refused.path(), refused.problem()));
                continue;
            }
            Integer level = whole(entry.getValue(), entryPath, 1, Short.MAX_VALUE, errors);
            if (level == null) {
                continue;
            }
            if (enchantments.putIfAbsent(enchantment, level) != null) {
                errors.add(new ConfigError(entryPath, "enchantement " + enchantment.getName() + " deja donne"));
            }
        }
        return enchantments;
    }

    private static String nbt(Object raw, String path, boolean display, List<ConfigError> errors) {
        if (raw == null) {
            return null;
        }
        if (!display) {
            errors.add(new ConfigError(path, "nbt seulement sur une icone (display: true)"));
            return null;
        }
        if (!(raw instanceof String text) || text.isBlank()) {
            errors.add(new ConfigError(path, "NBT en texte attendu, ex : '{HideFlags:63}', recu : " + raw));
            return null;
        }
        String error = NbtCheck.error(text);
        if (error != null) {
            errors.add(new ConfigError(path, "NBT que le serveur ne sait pas lire : " + text + " (" + error + ")"));
            return null;
        }
        return text;
    }

    // ---- construction

    /** Un stack neuf, de quantite tiree par {@link ThreadLocalRandom}. */
    public ItemStack build(ContentResolver content) {
        return build(content, amount.roll(ThreadLocalRandom.current()));
    }

    /** Un stack neuf, de quantite tiree par {@code random}. */
    public ItemStack build(ContentResolver content, RandomGenerator random) {
        return build(content, amount.roll(random));
    }

    /**
     * Un stack neuf de {@code count} items : l'item de BeltariaContent, ou la matiere et son NBT, puis le nom, le lore,
     * les enchantements, la lueur, le PDC et, pour une icone, la marque {@link Display} (attributs caches). Thread
     * principal.
     *
     * @param count entre 1 et 64, quelle que soit la quantite de la spec (BeltariaContent plafonne a la pile)
     * @throws IllegalStateException si BeltariaContent ne connait plus {@link #contentId()} (supprime par un
     *         {@code /content reload} depuis la lecture : relire la configuration)
     */
    @SuppressWarnings("deprecation") // UnsafeValues.modifyItemStack : seule entree NBT en 1.8
    public ItemStack build(ContentResolver content, int count) {
        Objects.requireNonNull(content, "content");
        if (count < 1 || count > MAX_STACK) {
            throw new IllegalArgumentException("quantite hors de 1-" + MAX_STACK + " : " + count);
        }
        ItemStack stack;
        if (contentId != null) {
            stack = content.build(contentId, count);
            if (stack == null) {
                throw new IllegalStateException("content-id " + contentId + " inconnu de BeltariaContent depuis la"
                        + " lecture de la configuration : la relire");
            }
        } else {
            stack = new ItemStack(material, count, data);
        }
        if (nbt != null) {
            stack = Bukkit.getUnsafe().modifyItemStack(stack, nbt);
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            throw new IllegalStateException("pas de meta pour " + stack.getType());
        }
        if (name != null) {
            meta.setDisplayName(ConfigValues.colorize(name));
        }
        if (!lore.isEmpty()) {
            meta.setLore(lore.stream().map(ConfigValues::colorize).toList());
        }
        enchantments.forEach((enchantment, level) -> meta.addEnchant(enchantment, level, true));
        if (glow) {
            meta.addEnchant(Enchantment.DURABILITY, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
        pdc.writeTo(meta.getPersistentDataContainer());
        if (display) {
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        }
        if (!stack.setItemMeta(meta)) {
            throw new IllegalStateException("meta refusee par le serveur pour " + stack.getType());
        }
        return display ? Display.mark(stack) : stack;
    }

    // ---- description

    /**
     * Le bloc de configuration de cette spec, que {@link #parse} relit en une spec egale : seuls les champs qui
     * different de l'absence sont ecrits, les enchantements par nom.
     */
    public Map<String, Object> describe() {
        Map<String, Object> out = new LinkedHashMap<>();
        if (contentId != null) {
            out.put("content-id", contentId);
        } else {
            out.put("material", material.name());
            if (data != 0) {
                out.put("data", (int) data);
            }
        }
        if (!amount.equals(Amount.ONE)) {
            out.put("amount", amount.describe());
        }
        if (name != null) {
            out.put("name", name);
        }
        if (!lore.isEmpty()) {
            out.put("lore", lore);
        }
        if (glow) {
            out.put("glow", true);
        }
        if (!enchantments.isEmpty()) {
            Map<String, Object> levels = new LinkedHashMap<>();
            enchantments.entrySet().stream()
                    .sorted(Comparator.comparing(entry -> entry.getKey().getName()))
                    .forEach(entry -> levels.put(entry.getKey().getName(), entry.getValue()));
            out.put("enchantments", levels);
        }
        if (!pdc.isEmpty()) {
            out.put("pdc", pdc.describe());
        }
        if (nbt != null) {
            out.put("nbt", nbt);
        }
        if (display) {
            out.put("display", true);
        }
        return Collections.unmodifiableMap(out);
    }
}
