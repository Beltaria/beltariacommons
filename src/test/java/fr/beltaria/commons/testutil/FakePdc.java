package fr.beltaria.commons.testutil;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataAdapterContext;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * Conteneur persistant en memoire (copie de celui de BeltariaCrates). Comme celui de CraftBukkit, il range la forme
 * primitive : un BOOLEAN est un octet, relu aussi par BYTE.
 */
public final class FakePdc implements PersistentDataContainer {

    final Map<NamespacedKey, Object> values = new LinkedHashMap<>();

    @Override
    public <T, Z> void set(NamespacedKey key, PersistentDataType<T, Z> type, Z value) {
        values.put(key, type.toPrimitive(value, null));
    }

    @Override
    public <T, Z> boolean has(NamespacedKey key, PersistentDataType<T, Z> type) {
        Object v = values.get(key);
        return v != null && type.getPrimitiveType().isInstance(v);
    }

    @Override
    public boolean has(NamespacedKey key) {
        return values.containsKey(key);
    }

    @Override
    public <T, Z> Z get(NamespacedKey key, PersistentDataType<T, Z> type) {
        Object v = values.get(key);
        return v != null && type.getPrimitiveType().isInstance(v)
                ? type.fromPrimitive(type.getPrimitiveType().cast(v), null) : null;
    }

    /** La valeur primitive rangee sous {@code key}, ou null. */
    public Object raw(NamespacedKey key) {
        return values.get(key);
    }

    @Override
    public <T, Z> Z getOrDefault(NamespacedKey key, PersistentDataType<T, Z> type, Z defaultValue) {
        Z v = get(key, type);
        return v == null ? defaultValue : v;
    }

    @Override
    public Set<NamespacedKey> getKeys() {
        return Set.copyOf(values.keySet());
    }

    @Override
    public void remove(NamespacedKey key) {
        values.remove(key);
    }

    @Override
    public boolean isEmpty() {
        return values.isEmpty();
    }

    @Override
    public void copyTo(PersistentDataContainer other, boolean replace) {
        if (other instanceof FakePdc fake) {
            for (Map.Entry<NamespacedKey, Object> e : values.entrySet()) {
                if (replace || !fake.values.containsKey(e.getKey())) {
                    fake.values.put(e.getKey(), e.getValue());
                }
            }
        }
    }

    @Override
    public PersistentDataAdapterContext getAdapterContext() {
        throw new UnsupportedOperationException();
    }

    FakePdc copy() {
        FakePdc copy = new FakePdc();
        copy.values.putAll(values);
        return copy;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof FakePdc other && values.equals(other.values);
    }

    @Override
    public int hashCode() {
        return values.hashCode();
    }
}
