package fr.beltaria.commons.item;

import java.util.Locale;
import java.util.Objects;

import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * Une valeur de PDC typee, telle qu'un {@code pdc:} de configuration la decrit et telle qu'elle est ecrite : le type
 * choisit le {@link PersistentDataType}, la valeur est deja de la classe Java de ce type.
 *
 * @param type  le type ecrit
 * @param value une valeur de la classe de {@link Type#javaType()}, jamais null ; un double est fini
 */
public record PdcValue(Type type, Object value) {

    /** Les types qu'un {@code pdc:} de configuration sait ecrire, par leur nom de configuration. */
    public enum Type {
        STRING(String.class),
        INT(Integer.class),
        LONG(Long.class),
        DOUBLE(Double.class),
        BYTE(Byte.class),
        BOOLEAN(Boolean.class);

        private final Class<?> javaType;

        Type(Class<?> javaType) {
            this.javaType = javaType;
        }

        /** La classe Java de la valeur. */
        public Class<?> javaType() {
            return javaType;
        }

        /** Le nom ecrit dans la configuration : {@code string}, {@code int}, ... */
        public String configName() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** Le type par son nom de configuration, casse et espaces autour ignores ; null si inconnu. */
        public static Type byConfigName(String name) {
            String wanted = name.trim().toLowerCase(Locale.ROOT);
            for (Type type : values()) {
                if (type.configName().equals(wanted)) {
                    return type;
                }
            }
            return null;
        }
    }

    public PdcValue {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(value, "value");
        if (!type.javaType().isInstance(value)) {
            throw new IllegalArgumentException("valeur " + value + " (" + value.getClass().getSimpleName()
                    + ") pour le type " + type.configName());
        }
        if (value instanceof Double number && (number.isNaN() || number.isInfinite())) {
            throw new IllegalArgumentException("double non fini : " + value);
        }
    }

    public static PdcValue of(String value) {
        return new PdcValue(Type.STRING, value);
    }

    public static PdcValue of(int value) {
        return new PdcValue(Type.INT, value);
    }

    public static PdcValue of(long value) {
        return new PdcValue(Type.LONG, value);
    }

    public static PdcValue of(double value) {
        return new PdcValue(Type.DOUBLE, value);
    }

    public static PdcValue of(byte value) {
        return new PdcValue(Type.BYTE, value);
    }

    public static PdcValue of(boolean value) {
        return new PdcValue(Type.BOOLEAN, value);
    }

    /** Ecrit la valeur sous {@code key}, avec le {@link PersistentDataType} de son type. */
    public void writeTo(PersistentDataContainer container, NamespacedKey key) {
        switch (type) {
            case STRING -> container.set(key, PersistentDataType.STRING, (String) value);
            case INT -> container.set(key, PersistentDataType.INTEGER, (Integer) value);
            case LONG -> container.set(key, PersistentDataType.LONG, (Long) value);
            case DOUBLE -> container.set(key, PersistentDataType.DOUBLE, (Double) value);
            case BYTE -> container.set(key, PersistentDataType.BYTE, (Byte) value);
            case BOOLEAN -> container.set(key, PersistentDataType.BOOLEAN, (Boolean) value);
        }
    }
}
