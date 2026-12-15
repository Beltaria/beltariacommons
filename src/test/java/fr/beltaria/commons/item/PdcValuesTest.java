package fr.beltaria.commons.item;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;

import fr.beltaria.commons.config.ConfigError;
import fr.beltaria.commons.testutil.FakePdc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PdcValuesTest {

    private static final NamespacedKey PRICE = new NamespacedKey("beltaria_shop", "price");

    private final List<ConfigError> errors = new ArrayList<>();

    private PdcValues parse(Object raw) {
        return PdcValues.parse(raw, "items.a.pdc", key -> null, errors);
    }

    private static Map<String, Object> map(Object... pairs) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            out.put((String) pairs[i], pairs[i + 1]);
        }
        return out;
    }

    @Test
    void scalarsTakeTheTypeOfTheYamlValue() {
        PdcValues values = parse(map("a:s", "texte", "a:i", 12, "a:l", 5_000_000_000L, "a:d", 1.5, "a:f", 2.5f,
                "a:b", true));
        assertTrue(errors.isEmpty(), errors::toString);
        Map<NamespacedKey, PdcValue> m = values.asMap();
        assertEquals(PdcValue.of("texte"), m.get(PdcValues.key("a:s")));
        assertEquals(PdcValue.of(12), m.get(PdcValues.key("a:i")));
        assertEquals(PdcValue.of(5_000_000_000L), m.get(PdcValues.key("a:l")));
        assertEquals(PdcValue.of(1.5), m.get(PdcValues.key("a:d")));
        assertEquals(PdcValue.of(2.5), m.get(PdcValues.key("a:f")));
        assertEquals(PdcValue.of(true), m.get(PdcValues.key("a:b")));
    }

    @Test
    void typedFormCoversEveryType() {
        PdcValues values = parse(map(
                "a:s", map("type", "string", "value", "x"),
                "a:i", map("type", "int", "value", -3),
                "a:l", map("type", "long", "value", 7),
                "a:d", map("type", "double", "value", 2),
                "a:y", map("type", "byte", "value", 127),
                "a:b", map("type", "boolean", "value", false)));
        assertTrue(errors.isEmpty(), errors::toString);
        Map<NamespacedKey, PdcValue> m = values.asMap();
        assertEquals(PdcValue.of("x"), m.get(PdcValues.key("a:s")));
        assertEquals(PdcValue.of(-3), m.get(PdcValues.key("a:i")));
        assertEquals(PdcValue.of(7L), m.get(PdcValues.key("a:l")));
        assertEquals(PdcValue.of(2.0), m.get(PdcValues.key("a:d")));
        assertEquals(PdcValue.of((byte) 127), m.get(PdcValues.key("a:y")));
        assertEquals(PdcValue.of(false), m.get(PdcValues.key("a:b")));
    }

    @Test
    void typedValuesOutsideTheirTypeAreRefusedAtTheValuePath() {
        parse(map(
                "a:y", map("type", "byte", "value", 128),
                "a:i", map("type", "int", "value", 3_000_000_000L),
                "a:s", map("type", "string", "value", 3),
                "a:d", map("type", "double", "value", "x"),
                "a:n", map("type", "double", "value", Double.NaN),
                "a:b", map("type", "boolean", "value", "yes"),
                "a:l", map("type", "long", "value", 1.5)));
        assertEquals(List.of("items.a.pdc.a:y.value", "items.a.pdc.a:i.value", "items.a.pdc.a:s.value",
                "items.a.pdc.a:d.value", "items.a.pdc.a:n.value", "items.a.pdc.a:b.value", "items.a.pdc.a:l.value"),
                errors.stream().map(ConfigError::path).toList());
    }

    @Test
    void typedFormNeedsAKnownTypeAValueAndNoOtherField() {
        PdcValues values = parse(map(
                "a:t", map("type", "uuid", "value", "x"),
                "a:v", map("type", "int"),
                "a:x", map("type", "int", "value", 1, "default", 2),
                "a:k", map("key", "a:b", "value", 1)));
        assertTrue(values.isEmpty());
        List<String> paths = errors.stream().map(ConfigError::path).toList();
        assertTrue(paths.contains("items.a.pdc.a:t.type"));
        assertTrue(paths.contains("items.a.pdc.a:v.value"));
        assertTrue(paths.contains("items.a.pdc.a:x.default"));
        assertTrue(paths.contains("items.a.pdc.a:k.key"));
        assertTrue(paths.contains("items.a.pdc.a:k.type"));
    }

    @Test
    void aListOfKeyValueEntriesIsRefusedWithTheBlockForm() {
        assertTrue(parse(List.of(map("key", "a:b", "value", 1))).isEmpty());
        assertEquals(1, errors.size());
        assertEquals("items.a.pdc", errors.get(0).path());
        assertTrue(errors.get(0).reason().contains("pas une liste de {key, value}"), errors.get(0).reason());
    }

    @Test
    void scalarBlockIsRefused() {
        parse("a:b");
        assertEquals("items.a.pdc", errors.get(0).path());
    }

    @Test
    void invalidKeysAreRefusedOneByOne() {
        PdcValues values = parse(map("sanscle", 1, "Maj:cle", 1, "a:", 1, ":b", 1, "a:b c", 1, "a:ok", 1));
        assertEquals(5, errors.size(), errors::toString);
        assertEquals(Map.of(PdcValues.key("a:ok"), PdcValue.of(1)), values.asMap());
    }

    @Test
    void reservedKeysAreRefusedWithTheirReason() {
        PdcValues.parse(map("beltaria_commons:display", 1), "p", Map.of(Display.KEY, "ecrire display: true")::get,
                errors);
        assertEquals(List.of(new ConfigError("p.beltaria_commons:display", "ecrire display: true")), errors);
    }

    @Test
    void unsupportedScalarsAreRefused() {
        parse(map("a:l", List.of(1), "a:n", null));
        assertEquals(2, errors.size(), errors::toString);
    }

    @Test
    void infiniteDoubleIsRefused() {
        parse(map("a:d", Double.POSITIVE_INFINITY));
        assertEquals("items.a.pdc.a:d", errors.get(0).path());
    }

    @Test
    void writeToStoresEachValueWithItsType() {
        FakePdc pdc = new FakePdc();
        PdcValues.of(Map.of(PRICE, PdcValue.of(12), new NamespacedKey("a", "b"), PdcValue.of(true),
                new NamespacedKey("a", "y"), PdcValue.of((byte) 4))).writeTo(pdc);
        assertEquals(12, pdc.get(PRICE, PersistentDataType.INTEGER));
        assertEquals(Boolean.TRUE, pdc.get(new NamespacedKey("a", "b"), PersistentDataType.BOOLEAN));
        assertEquals((byte) 4, pdc.get(new NamespacedKey("a", "y"), PersistentDataType.BYTE));
        assertNull(pdc.get(PRICE, PersistentDataType.STRING));
    }

    @Test
    void describeReparsesToTheSameValues() {
        PdcValues values = PdcValues.of(new LinkedHashMap<>(Map.of(
                PdcValues.key("a:s"), PdcValue.of("x"),
                PdcValues.key("a:l"), PdcValue.of(3L),
                PdcValues.key("a:y"), PdcValue.of((byte) -2),
                PdcValues.key("a:b"), PdcValue.of(true))));
        assertEquals(values, parse(values.describe()));
        assertTrue(errors.isEmpty(), errors::toString);
    }

    @Test
    void pdcValueRefusesAMismatchedOrNonFiniteValue() {
        assertThrows(IllegalArgumentException.class, () -> new PdcValue(PdcValue.Type.INT, "1"));
        assertThrows(IllegalArgumentException.class, () -> PdcValue.of(Double.NaN));
        assertThrows(NullPointerException.class, () -> new PdcValue(null, 1));
    }
}
