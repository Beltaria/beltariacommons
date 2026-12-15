package fr.beltaria.commons.item;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import fr.beltaria.commons.config.ConfigError;
import fr.beltaria.commons.config.ConfigValues;
import fr.beltaria.commons.testutil.FakeContent;
import fr.beltaria.commons.testutil.ItemHarness;
import fr.beltaria.commons.testutil.TestEnchantments;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.lifecycle.AfterTry;
import net.jqwik.api.lifecycle.BeforeTry;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Invariants de la syntaxe d'item : une spec valide se decrit et se relit a l'identique et se construit telle qu'elle
 * est ecrite ; toute entree, meme absurde, donne une erreur et jamais une exception ; un champ invalide est signale a
 * son chemin.
 */
class ItemSpecProperties {

    private static final String PATH = "loot.items[3]";
    private static final List<Material> MATERIALS = List.of(Material.STONE, Material.WOOL, Material.DIAMOND_SWORD,
            Material.ENDER_PEARL, Material.PAPER, Material.GOLD_INGOT, Material.SKULL_ITEM);
    private static final List<Enchantment> ENCHANTMENTS = List.of(Enchantment.DURABILITY, Enchantment.DAMAGE_ALL,
            Enchantment.DIG_SPEED, Enchantment.LOOT_BONUS_BLOCKS, Enchantment.PROTECTION_ENVIRONMENTAL);

    static {
        TestEnchantments.register();
    }

    private ItemHarness server;
    private FakeContent content;

    @BeforeTry
    void open() {
        server = new ItemHarness();
        content = FakeContent.standard();
    }

    @AfterTry
    void close() {
        server.close();
    }

    // ---- proprietes

    @Property
    void describeThenParseGivesTheSameSpec(@ForAll("specs") ItemSpec spec) {
        ItemSpec.Parsed parsed = ItemSpec.parse(spec.describe(), PATH, content);
        assertTrue(parsed.ok(), parsed.errors()::toString);
        assertTrue(parsed.warnings().isEmpty(), parsed.warnings()::toString);
        assertEquals(spec, parsed.spec());
        assertEquals(spec.describe(), parsed.spec().describe());
    }

    @Property
    void buildGivesWhatTheSpecSays(@ForAll("specs") ItemSpec spec, @ForAll long seed) {
        ItemStack stack = spec.build(content, new Random(seed));
        int max = spec.contentId() != null ? content.catalog().get(spec.contentId()).getMaxStackSize() : 64;
        assertTrue(stack.getAmount() >= spec.amount().min() && stack.getAmount() <= Math.min(spec.amount().max(), max),
                "quantite " + stack.getAmount() + " pour " + spec.amount());
        if (spec.contentId() != null) {
            assertEquals(spec.contentId(), content.idOf(stack));
        } else {
            assertEquals(spec.material(), stack.getType());
            assertEquals(spec.data(), stack.getDurability());
            assertNull(content.idOf(stack));
        }
        ItemMeta meta = stack.getItemMeta();
        assertEquals(spec.name() == null ? null : ConfigValues.colorize(spec.name()), meta.getDisplayName());
        if (!spec.lore().isEmpty()) {
            assertEquals(spec.lore().stream().map(ConfigValues::colorize).toList(), meta.getLore());
        }
        // les enchantements de l'item de BeltariaContent restent tels quels, ceux du bloc s'y ajoutent
        Map<Enchantment, Integer> expected = new LinkedHashMap<>(spec.contentId() == null ? Map.of()
                : FakeContent.ENCHANTED.getOrDefault(spec.contentId(), Map.of()));
        expected.putAll(spec.glow() ? Map.of(Enchantment.DURABILITY, 1) : spec.enchantments());
        assertEquals(expected, meta.getEnchants());
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        spec.pdc().asMap().forEach((key, value) -> assertEquals(value.value(), read(pdc, key, value.type()), key::toString));
        assertEquals(spec.display(), Display.isDisplay(stack));
        assertEquals(spec.nbt() == null ? List.of() : List.of(spec.nbt()), server.appliedNbt);
    }

    @Property
    void anyInputGivesErrorsNeverAnException(@ForAll("junkBlocks") Object raw) {
        ItemSpec.Parsed parsed = assertDoesNotThrow(() -> ItemSpec.parse(raw, PATH, content));
        assertEquals(parsed.ok(), parsed.errors().isEmpty());
        assertEquals(parsed.ok(), parsed.spec() != null);
        for (ConfigError error : parsed.errors()) {
            assertTrue(error.path().startsWith(PATH), error::toString);
        }
        if (parsed.ok()) {
            assertNotNull(assertDoesNotThrow(() -> parsed.spec().build(content)));
        }
    }

    @Property
    void anyInputWithoutContentNeverThrows(@ForAll("junkBlocks") Object raw) {
        ItemSpec.Parsed parsed = assertDoesNotThrow(() -> ItemSpec.parse(raw, PATH, ContentResolver.ABSENT));
        assertEquals(parsed.ok(), parsed.errors().isEmpty());
    }

    @Property
    void anInvalidFieldIsReportedAtItsPath(@ForAll("specs") ItemSpec spec, @ForAll("invalidFields") Map.Entry<String,
            Object> field) {
        Map<String, Object> block = new LinkedHashMap<>(spec.describe());
        if (field.getKey().equals("material") || field.getKey().equals("content-id")) {
            // une seule source, l'invalide : les deux ensemble sont une autre erreur, au chemin du bloc
            block.remove("material");
            block.remove("content-id");
            block.remove("data");
        }
        block.put(field.getKey(), field.getValue());
        ItemSpec.Parsed parsed = assertDoesNotThrow(() -> ItemSpec.parse(block, PATH, content));
        assertFalse(parsed.ok(), () -> "accepte : " + block);
        String at = PATH + "." + field.getKey();
        assertTrue(parsed.errors().stream().anyMatch(error -> error.path().equals(at)
                || error.path().startsWith(at + ".") || error.path().startsWith(at + "[")),
                () -> at + " absent de " + parsed.errors());
    }

    private static Object read(PersistentDataContainer pdc, NamespacedKey key, PdcValue.Type type) {
        return switch (type) {
            case STRING -> pdc.get(key, PersistentDataType.STRING);
            case INT -> pdc.get(key, PersistentDataType.INTEGER);
            case LONG -> pdc.get(key, PersistentDataType.LONG);
            case DOUBLE -> pdc.get(key, PersistentDataType.DOUBLE);
            case BYTE -> pdc.get(key, PersistentDataType.BYTE);
            case BOOLEAN -> pdc.get(key, PersistentDataType.BOOLEAN);
        };
    }

    // ---- generateurs

    private record Source(String contentId, Material material, short data, int maxStack) {
    }

    private record Looks(String name, boolean glow, Map<Enchantment, Integer> enchantments) {
    }

    private record Icon(boolean display, List<String> lore, String nbt) {
    }

    @Provide
    Arbitrary<ItemSpec> specs() {
        Map<String, Material> catalog = FakeContent.standard().catalog();
        Arbitrary<Source> fromContent = Arbitraries.of(catalog.keySet())
                .map(id -> new Source(id, null, (short) 0, catalog.get(id).getMaxStackSize()));
        Arbitrary<Source> fromMaterial = Combinators.combine(Arbitraries.of(MATERIALS),
                        Arbitraries.frequencyOf(
                                net.jqwik.api.Tuple.of(3, Arbitraries.just((short) 0)),
                                net.jqwik.api.Tuple.of(1, Arbitraries.shorts().between((short) 0, Short.MAX_VALUE))))
                .as((material, data) -> new Source(null, material, data, material.getMaxStackSize()));
        Arbitrary<Source> sources = Arbitraries.oneOf(fromContent, fromMaterial);
        Arbitrary<Looks> looks = Combinators.combine(texts().injectNull(0.4), Arbitraries.of(true, false),
                enchantments()).as((name, glow, enchantments) -> new Looks(name, glow && enchantments.isEmpty(),
                        enchantments));
        Arbitrary<Icon> icons = Arbitraries.of(true, false).flatMap(display -> display
                ? Combinators.combine(texts().list().ofMaxSize(4),
                        Arbitraries.integers().between(0, 999).map(n -> "{HideFlags:" + n + "}").injectNull(0.5))
                        .as((lore, nbt) -> new Icon(true, lore, nbt))
                : Arbitraries.just(new Icon(false, List.of(), null)));
        return Combinators.combine(sources, looks, icons, pdcs(), Arbitraries.integers().between(1, 64),
                Arbitraries.integers().between(1, 64)).as((source, look, icon, pdc, a, b) -> {
                    int min = Math.min(Math.min(a, b), source.maxStack());
                    int max = Math.min(Math.max(a, b), source.maxStack());
                    // ce que parse refuse sur un item de BeltariaContent : le NBT, la lueur s'il est enchante, un
                    // enchantement qu'il porte deja
                    Map<Enchantment, Integer> own = source.contentId() == null ? Map.of()
                            : FakeContent.ENCHANTED.getOrDefault(source.contentId(), Map.of());
                    Map<Enchantment, Integer> enchantments = new LinkedHashMap<>(look.enchantments());
                    enchantments.keySet().removeAll(own.keySet());
                    return new ItemSpec(source.contentId(), source.material(), source.data(),
                            new ItemSpec.Amount(min, max), look.name(), icon.lore(), look.glow() && own.isEmpty(),
                            enchantments, pdc, source.contentId() == null ? icon.nbt() : null, icon.display());
                });
    }

    private static Arbitrary<String> texts() {
        return Arbitraries.strings().ofMaxLength(16).withCharRange(' ', '~').withChars('é', '§');
    }

    private static Arbitrary<Map<Enchantment, Integer>> enchantments() {
        return Arbitraries.maps(Arbitraries.of(ENCHANTMENTS), Arbitraries.integers().between(1, Short.MAX_VALUE))
                .ofMaxSize(3);
    }

    private static Arbitrary<PdcValues> pdcs() {
        Arbitrary<String> part = Arbitraries.strings().withChars("abcz09._-").ofMinLength(1).ofMaxLength(6);
        Arbitrary<NamespacedKey> keys = Combinators.combine(part, part).as(NamespacedKey::new)
                .filter(key -> !key.equals(Display.KEY) && !key.equals(FakeContent.ID_KEY));
        Arbitrary<PdcValue> values = Arbitraries.oneOf(
                Arbitraries.strings().ofMaxLength(10).map(PdcValue::of),
                Arbitraries.integers().map(PdcValue::of),
                Arbitraries.longs().map(PdcValue::of),
                Arbitraries.doubles().map(PdcValue::of),
                Arbitraries.bytes().map(PdcValue::of),
                Arbitraries.of(true, false).map(PdcValue::of));
        return Arbitraries.maps(keys, values).ofMaxSize(4).map(map -> PdcValues.of(new LinkedHashMap<>(map)));
    }

    @Provide
    Arbitrary<Map.Entry<String, Object>> invalidFields() {
        Map<String, Arbitrary<Object>> invalid = new LinkedHashMap<>();
        invalid.put("material", Arbitraries.of("NOPE", "AIR", 3, List.of(), true, ""));
        invalid.put("content-id", Arbitraries.of("nope", 4, "", List.of("hunter_sword")));
        invalid.put("data", Arbitraries.oneOf(Arbitraries.integers().lessOrEqual(-1).map(n -> n),
                Arbitraries.integers().greaterOrEqual(Short.MAX_VALUE + 1).map(n -> n),
                Arbitraries.of("rouge", 1.5, List.of(1))));
        invalid.put("amount", Arbitraries.oneOf(Arbitraries.integers().lessOrEqual(0).map(n -> n),
                Arbitraries.integers().greaterOrEqual(65).map(n -> n),
                Arbitraries.of("0-3", "5-2", "x", "1-65", 1.5, "3", List.of(2))));
        invalid.put("name", Arbitraries.of(List.of("x"), true, Map.of("a", 1)));
        invalid.put("lore", Arbitraries.of("x", List.of(List.of()), 3));
        invalid.put("glow", Arbitraries.of("yes", 1, List.of(true)));
        invalid.put("enchantments", Arbitraries.of(Map.of("NOPE", 1), Map.of("DURABILITY", 0),
                Map.of("DURABILITY", "2"), List.of("DURABILITY"), "DURABILITY"));
        invalid.put("pdc", Arbitraries.of(List.of(Map.of("key", "a:b", "value", 1)), Map.of("Bad:Key", 1),
                Map.of("beltaria_commons:display", 1), Map.of("beltaria_content:id", "x"),
                Map.of("a:b", Map.of("type", "byte", "value", 300)), "a:b"));
        invalid.put("nbt", Arbitraries.of("{", "HideFlags:1", 5, List.of("{}")));
        invalid.put("display", Arbitraries.of("true", 1, List.of()));
        List<Arbitrary<Map.Entry<String, Object>>> entries = new ArrayList<>();
        invalid.forEach((field, values) -> entries.add(values.map(value -> Map.entry(field, value))));
        return Arbitraries.oneOf(entries);
    }

    @Provide
    Arbitrary<Object> junkBlocks() {
        Arbitrary<String> keys = Arbitraries.oneOf(
                Arbitraries.of(Set.copyOf(List.of("content-id", "material", "data", "amount", "name", "lore", "glow",
                        "enchantments", "pdc", "nbt", "display", "item", "id", "enchants", "type", "value"))),
                Arbitraries.of("a:b", "beltaria_commons:display", "beltaria_content:id", "DURABILITY", "hunter_sword",
                        "STONE", "{HideFlags:1}", "2-5", "5-2"),
                Arbitraries.strings().ofMaxLength(8));
        Arbitrary<Object> junk = junk(keys, 3);
        return Arbitraries.oneOf(junk, Arbitraries.maps(keys, junk).ofMaxSize(8).map(map -> (Object) map));
    }

    private static Arbitrary<Object> junk(Arbitrary<String> keys, int depth) {
        Arbitrary<Object> scalars = Arbitraries.oneOf(
                Arbitraries.strings().ofMaxLength(12).map(s -> (Object) s),
                Arbitraries.of("hunter_sword", "mana_shard", "STONE", "AIR", "DIAMOND_SWORD", "2-5", "64-64", "0-1",
                        "{HideFlags:1}", "{", "int", "byte", "long", "boolean", "double", "string", " ").map(s -> s),
                Arbitraries.integers().map(n -> (Object) n),
                Arbitraries.integers().between(-2, 70).map(n -> (Object) n),
                Arbitraries.longs().map(n -> (Object) n),
                Arbitraries.doubles().map(n -> (Object) n),
                Arbitraries.of(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -0.0, 1.5f)
                        .map(n -> (Object) n),
                Arbitraries.of(true, false).map(b -> (Object) b)).injectNull(0.05);
        if (depth == 0) {
            return scalars;
        }
        Arbitrary<Object> deeper = Arbitraries.lazy(() -> junk(keys, depth - 1));
        return Arbitraries.frequencyOf(
                net.jqwik.api.Tuple.of(4, scalars),
                net.jqwik.api.Tuple.of(1, deeper.list().ofMaxSize(4).map(list -> (Object) list)),
                net.jqwik.api.Tuple.of(2, Arbitraries.maps(keys, deeper).ofMaxSize(4).map(map -> (Object) map)));
    }
}
