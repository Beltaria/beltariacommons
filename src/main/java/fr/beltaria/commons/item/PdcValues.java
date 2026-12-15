package fr.beltaria.commons.item;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.persistence.PersistentDataContainer;

import fr.beltaria.commons.config.ConfigError;

/**
 * Les valeurs PDC typees d'un item, dans l'ordre de la configuration, immuables. Lues d'un bloc
 * {@code pdc: { "ns:key": scalaire | {type: string|int|long|double|byte|boolean, value: ...} }} :
 *
 * <ul>
 *   <li>un scalaire prend le type de sa valeur YAML : texte {@code string}, entier {@code int} (ou {@code long} au-dela
 *       de {@code int}), decimal {@code double}, {@code true}/{@code false} {@code boolean} ;</li>
 *   <li>{@code {type, value}} force le type ; la valeur doit en etre (un texte pour {@code string}, un entier dans les
 *       bornes pour {@code int}, {@code long}, {@code byte}, un nombre fini pour {@code double}).</li>
 * </ul>
 *
 * <p>Les cles sont {@code namespace:cle} en minuscules ({@code [a-z0-9._-]} puis {@code [a-z0-9/._-]}).
 */
public final class PdcValues {

    public static final PdcValues EMPTY = new PdcValues(Map.of());

    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9._-]+");
    private static final Pattern KEY = Pattern.compile("[a-z0-9/._-]+");
    private static final Set<String> TYPED_FIELDS = Set.of("type", "value");

    private final Map<NamespacedKey, PdcValue> values;

    private PdcValues(Map<NamespacedKey, PdcValue> values) {
        this.values = values;
    }

    /** Copie de {@code values}, ordre conserve. */
    public static PdcValues of(Map<NamespacedKey, PdcValue> values) {
        if (values.isEmpty()) {
            return EMPTY;
        }
        Map<NamespacedKey, PdcValue> copy = new LinkedHashMap<>();
        values.forEach((key, value) -> copy.put(java.util.Objects.requireNonNull(key, "key"),
                java.util.Objects.requireNonNull(value, "value")));
        return new PdcValues(Collections.unmodifiableMap(copy));
    }

    /** Les valeurs, dans l'ordre ; non modifiable. */
    public Map<NamespacedKey, PdcValue> asMap() {
        return values;
    }

    public boolean isEmpty() {
        return values.isEmpty();
    }

    /** Ecrit chaque valeur dans {@code container}, en remplacant une valeur deja presente sous la meme cle. */
    public void writeTo(PersistentDataContainer container) {
        values.forEach((key, value) -> value.writeTo(container, key));
    }

    /**
     * Le bloc tel que {@link #parse} le relit a l'identique : scalaire pour {@code string}, {@code int},
     * {@code double} et {@code boolean}, {@code {type, value}} pour {@code long} et {@code byte}.
     */
    public Map<String, Object> describe() {
        Map<String, Object> out = new LinkedHashMap<>();
        values.forEach((key, value) -> out.put(key.toString(), describe(value)));
        return out;
    }

    private static Object describe(PdcValue value) {
        return switch (value.type()) {
            case STRING, INT, DOUBLE, BOOLEAN -> value.value();
            case LONG, BYTE -> {
                Map<String, Object> typed = new LinkedHashMap<>();
                typed.put("type", value.type().configName());
                typed.put("value", value.value() instanceof Byte b ? Integer.valueOf(b) : value.value());
                yield typed;
            }
        };
    }

    /**
     * Lit un bloc {@code pdc:}. Chaque erreur est ajoutee a {@code errors}, jamais levee ; une entree fautive est
     * omise du resultat.
     *
     * @param reserved pour une cle qu'aucune configuration n'ecrit (cle d'un autre proprietaire), la raison a
     *                 afficher ; {@code null} pour une cle libre
     */
    static PdcValues parse(Object raw, String path, Function<NamespacedKey, String> reserved,
            List<ConfigError> errors) {
        Map<String, Object> block = ItemSpec.asBlock(raw);
        if (block == null) {
            errors.add(new ConfigError(path, raw instanceof List
                    ? "bloc { \"namespace:cle\": valeur } attendu, pas une liste de {key, value}, recu : " + raw
                    : "bloc { \"namespace:cle\": valeur } attendu, recu : " + raw));
            return EMPTY;
        }
        Map<NamespacedKey, PdcValue> values = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : block.entrySet()) {
            String entryPath = path + "." + entry.getKey();
            NamespacedKey key = key(entry.getKey());
            if (key == null) {
                errors.add(new ConfigError(entryPath, "cle invalide, attendu namespace:cle en minuscules"
                        + " (ex : beltaria_shop:prix)"));
                continue;
            }
            String why = reserved.apply(key);
            if (why != null) {
                errors.add(new ConfigError(entryPath, why));
                continue;
            }
            PdcValue value = value(entry.getValue(), entryPath, errors);
            if (value != null) {
                values.put(key, value);
            }
        }
        return of(values);
    }

    /** {@code namespace:cle} en minuscules, ou null. */
    static NamespacedKey key(String text) {
        int colon = text.indexOf(':');
        if (colon <= 0 || colon == text.length() - 1) {
            return null;
        }
        String namespace = text.substring(0, colon);
        String name = text.substring(colon + 1);
        if (!NAMESPACE.matcher(namespace).matches() || !KEY.matcher(name).matches()) {
            return null;
        }
        return new NamespacedKey(namespace, name);
    }

    private static PdcValue value(Object raw, String path, List<ConfigError> errors) {
        if (raw instanceof ConfigurationSection || raw instanceof Map) {
            return typed(ItemSpec.asBlock(raw), path, errors);
        }
        if (raw instanceof String text) {
            return PdcValue.of(text);
        }
        if (raw instanceof Integer number) {
            return PdcValue.of(number.intValue());
        }
        if (raw instanceof Long number) {
            return PdcValue.of(number.longValue());
        }
        if (raw instanceof Double || raw instanceof Float) {
            double number = ((Number) raw).doubleValue();
            if (Double.isNaN(number) || Double.isInfinite(number)) {
                errors.add(new ConfigError(path, "nombre fini attendu, recu : " + raw));
                return null;
            }
            return PdcValue.of(number);
        }
        if (raw instanceof Boolean flag) {
            return PdcValue.of(flag.booleanValue());
        }
        errors.add(new ConfigError(path, "texte, nombre, true/false ou {type, value} attendu, recu : " + raw));
        return null;
    }

    private static PdcValue typed(Map<String, Object> block, String path, List<ConfigError> errors) {
        int before = errors.size();
        for (String field : block.keySet()) {
            if (!TYPED_FIELDS.contains(field)) {
                errors.add(new ConfigError(path + "." + field, "champ inconnu, attendu {type, value}"));
            }
        }
        Object rawType = block.get("type");
        Object raw = block.get("value");
        PdcValue.Type type = rawType instanceof String name ? PdcValue.Type.byConfigName(name) : null;
        if (type == null) {
            errors.add(new ConfigError(path + ".type", "type attendu parmi string, int, long, double, byte, boolean,"
                    + " recu : " + rawType));
        }
        if (raw == null) {
            errors.add(new ConfigError(path + ".value", "valeur absente"));
        }
        if (errors.size() > before) {
            return null;
        }
        String valuePath = path + ".value";
        switch (type) {
            case STRING -> {
                if (raw instanceof String text) {
                    return PdcValue.of(text);
                }
                errors.add(new ConfigError(valuePath, "texte attendu (entre guillemets), recu : " + raw));
            }
            case INT, LONG, BYTE -> {
                Long whole = raw instanceof Integer || raw instanceof Long || raw instanceof Short
                        || raw instanceof Byte ? ((Number) raw).longValue() : null;
                long min = type == PdcValue.Type.INT ? Integer.MIN_VALUE
                        : type == PdcValue.Type.BYTE ? Byte.MIN_VALUE : Long.MIN_VALUE;
                long max = type == PdcValue.Type.INT ? Integer.MAX_VALUE
                        : type == PdcValue.Type.BYTE ? Byte.MAX_VALUE : Long.MAX_VALUE;
                if (whole == null || whole < min || whole > max) {
                    errors.add(new ConfigError(valuePath, "entier entre " + min + " et " + max + " attendu, recu : "
                            + raw));
                } else if (type == PdcValue.Type.INT) {
                    return PdcValue.of(whole.intValue());
                } else if (type == PdcValue.Type.BYTE) {
                    return PdcValue.of(whole.byteValue());
                } else {
                    return PdcValue.of(whole.longValue());
                }
            }
            case DOUBLE -> {
                if (raw instanceof Number number && !(raw instanceof java.math.BigInteger)
                        && !(raw instanceof java.math.BigDecimal)
                        && Double.isFinite(number.doubleValue())) {
                    return PdcValue.of(number.doubleValue());
                }
                errors.add(new ConfigError(valuePath, "nombre fini attendu, recu : " + raw));
            }
            case BOOLEAN -> {
                if (raw instanceof Boolean flag) {
                    return PdcValue.of(flag.booleanValue());
                }
                errors.add(new ConfigError(valuePath, "true ou false attendu, recu : " + raw));
            }
        }
        return null;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PdcValues that && values.equals(that.values);
    }

    @Override
    public int hashCode() {
        return values.hashCode();
    }

    @Override
    public String toString() {
        return values.toString();
    }
}
