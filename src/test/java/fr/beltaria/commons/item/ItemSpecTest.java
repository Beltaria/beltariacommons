package fr.beltaria.commons.item;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import fr.beltaria.commons.config.ConfigError;
import fr.beltaria.commons.config.ConfigException;
import fr.beltaria.commons.testutil.FakeContent;
import fr.beltaria.commons.testutil.ItemHarness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemSpecTest {

    private static final String PATH = "items.a";

    private ItemHarness server;
    private FakeContent content;

    @BeforeEach
    void open() {
        server = new ItemHarness();
        content = FakeContent.standard();
    }

    @AfterEach
    void close() {
        server.close();
    }

    static Map<String, Object> map(Object... pairs) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            out.put((String) pairs[i], pairs[i + 1]);
        }
        return out;
    }

    private ItemSpec.Parsed parse(Object raw) {
        return ItemSpec.parse(raw, PATH, content);
    }

    private ItemSpec ok(Object raw) {
        ItemSpec.Parsed parsed = parse(raw);
        assertTrue(parsed.ok(), parsed.errors()::toString);
        return parsed.spec();
    }

    /** La seule erreur de la lecture, dont le chemin est {@code path}. */
    private ConfigError onlyError(Object raw, String path) {
        ItemSpec.Parsed parsed = parse(raw);
        assertFalse(parsed.ok());
        assertNull(parsed.spec());
        assertEquals(1, parsed.errors().size(), parsed.errors()::toString);
        assertEquals(path, parsed.errors().get(0).path(), parsed.errors()::toString);
        return parsed.errors().get(0);
    }

    @Nested
    class Source {

        @Test
        void materialAloneGivesOneItemOfIt() {
            ItemSpec spec = ok(map("material", "stone"));
            assertEquals(Material.STONE, spec.material());
            assertNull(spec.contentId());
            assertEquals(ItemSpec.Amount.ONE, spec.amount());
            assertEquals(0, spec.data());
            assertFalse(spec.display());
            assertTrue(parse(map("material", "STONE")).warnings().isEmpty());
        }

        @Test
        void contentIdNamesABeltariaContentItem() {
            ItemSpec spec = ok(map("content-id", " hunter_sword "));
            assertEquals("hunter_sword", spec.contentId());
            assertNull(spec.material());
        }

        @Test
        void unknownContentIdIsRefused() {
            assertTrue(onlyError(map("content-id", "nope"), PATH + ".content-id").reason().contains("inconnu"));
        }

        @Test
        void contentIdWithoutBeltariaContentIsRefused() {
            ItemSpec.Parsed parsed = ItemSpec.parse(map("content-id", "hunter_sword"), PATH, ContentResolver.ABSENT);
            assertEquals(1, parsed.errors().size());
            assertTrue(parsed.errors().get(0).reason().contains("BeltariaContent absent"));
        }

        @Test
        void contentIdThatExistsButDoesNotBuildIsRefused() {
            ContentResolver broken = new ContentResolver() {
                @Override
                public ItemStack build(String id, int amount) {
                    return null;
                }

                @Override
                public String idOf(ItemStack stack) {
                    return null;
                }

                @Override
                public boolean exists(String id) {
                    return true;
                }

                @Override
                public NamespacedKey idKey() {
                    return FakeContent.ID_KEY;
                }
            };
            assertFalse(ItemSpec.parse(map("content-id", "x"), PATH, broken).ok());
        }

        @Test
        void contentIdMustBeText() {
            onlyError(map("content-id", 12), PATH + ".content-id");
            onlyError(map("content-id", " "), PATH + ".content-id");
        }

        @Test
        void contentIdAndMaterialExcludeEachOther() {
            onlyError(map("content-id", "hunter_sword", "material", "STONE"), PATH);
        }

        @Test
        void oneOfContentIdOrMaterialIsRequired() {
            onlyError(map("name", "x"), PATH);
            onlyError(map(), PATH);
        }

        @Test
        void unknownMaterialAirAndNonTextAreRefused() {
            onlyError(map("material", "DIAMOND_SWORDD"), PATH + ".material");
            onlyError(map("material", "AIR"), PATH + ".material");
            onlyError(map("material", List.of("STONE")), PATH + ".material");
            onlyError(map("material", "276"), PATH + ".material");
        }

        @Test
        void bareIdIsRefusedWithTheBlockToWrite() {
            ConfigError error = onlyError("hunter_sword", PATH);
            assertTrue(error.reason().contains("content-id: hunter_sword"), error.reason());
        }

        @Test
        void nullAndListsAreNotItems() {
            onlyError(null, PATH);
            onlyError(List.of("STONE"), PATH);
            onlyError(42, PATH);
        }

        @Test
        void yamlSectionIsReadLikeAMap() throws InvalidConfigurationException {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString("""
                    icon:
                      material: PAPER
                      data: 3
                      amount: "2-4"
                      name: "&aIcone"
                      lore: ["&7a", "b"]
                      enchantments:
                        DURABILITY: 2
                      pdc:
                        "beltaria_shop:price": 12
                        "beltaria_shop:rank": { type: byte, value: 2 }
                      nbt: '{HideFlags:63}'
                      display: true
                      slot: 4
                    """);
            ItemSpec.Parsed parsed = ItemSpec.parse(yaml.getConfigurationSection("icon"), "icon", content,
                    Set.of("slot"));
            assertTrue(parsed.ok(), parsed.errors()::toString);
            assertTrue(parsed.warnings().isEmpty(), parsed.warnings()::toString);
            ItemSpec spec = parsed.spec();
            assertEquals(Material.PAPER, spec.material());
            assertEquals(3, spec.data());
            assertEquals(new ItemSpec.Amount(2, 4), spec.amount());
            assertEquals("&aIcone", spec.name());
            assertEquals(List.of("&7a", "b"), spec.lore());
            assertEquals(Map.of(Enchantment.DURABILITY, 2), spec.enchantments());
            assertEquals(PdcValue.of(12), spec.pdc().asMap().get(PdcValues.key("beltaria_shop:price")));
            assertEquals(PdcValue.of((byte) 2), spec.pdc().asMap().get(PdcValues.key("beltaria_shop:rank")));
            assertEquals("{HideFlags:63}", spec.nbt());
            assertTrue(spec.display());
        }
    }

    @Nested
    class Keys {

        @Test
        void legacyKeysAreErrorsWithTheirReplacement() {
            ItemSpec.Parsed parsed = parse(map("material", "STONE", "item", "beltaria:x", "id", "x",
                    "enchants", map("DURABILITY", 1)));
            assertEquals(List.of(PATH + ".item", PATH + ".id", PATH + ".enchants"),
                    parsed.errors().stream().map(ConfigError::path).toList());
            assertTrue(parsed.errors().get(2).reason().contains("enchantments"));
        }

        @Test
        void unknownKeysAreWarningsNotErrors() {
            ItemSpec.Parsed parsed = parse(map("material", "STONE", "nmae", "x"));
            assertTrue(parsed.ok());
            assertEquals(List.of(PATH + ".nmae"), parsed.warnings().stream().map(ConfigError::path).toList());
        }

        @Test
        void otherKeysOfThePluginAreNeitherReadNorWarned() {
            ItemSpec.Parsed parsed = ItemSpec.parse(map("material", "STONE", "price", 3), PATH, content,
                    Set.of("price"));
            assertTrue(parsed.ok());
            assertTrue(parsed.warnings().isEmpty());
        }

        @Test
        void everyErrorIsReturnedAtOnce() {
            ItemSpec.Parsed parsed = parse(map("material", "NOPE", "amount", 0, "glow", "oui",
                    "enchantments", map("NOPE", 1), "lore", List.of("x"), "pdc", List.of()));
            assertEquals(6, parsed.errors().size(), parsed.errors()::toString);
            ConfigException thrown = assertThrows(ConfigException.class, parsed::orThrow);
            for (ConfigError error : parsed.errors()) {
                assertTrue(thrown.getMessage().contains(error.toString()), thrown.getMessage());
            }
        }

        @Test
        void orThrowGivesTheSpecWhenValid() {
            ItemSpec.Parsed parsed = parse(map("material", "STONE"));
            assertSame(parsed.spec(), parsed.orThrow());
        }
    }

    @Nested
    class Fields {

        @Test
        void dataIsAShortForMaterialsOnly() {
            assertEquals(5, ok(map("material", "WOOL", "data", 5)).data());
            onlyError(map("material", "WOOL", "data", -1), PATH + ".data");
            onlyError(map("material", "WOOL", "data", 40_000), PATH + ".data");
            onlyError(map("material", "WOOL", "data", "rouge"), PATH + ".data");
            onlyError(map("content-id", "mana_shard", "data", 1), PATH + ".data");
        }

        @Test
        void amountIsFixedOrARange() {
            assertEquals(new ItemSpec.Amount(3, 3), ok(map("material", "STONE", "amount", 3)).amount());
            assertEquals(new ItemSpec.Amount(2, 5), ok(map("material", "STONE", "amount", "2-5")).amount());
            assertEquals(new ItemSpec.Amount(2, 5), ok(map("material", "STONE", "amount", " 2 - 5 ")).amount());
            assertEquals(new ItemSpec.Amount(64, 64), ok(map("content-id", "mana_shard", "amount", 64)).amount());
        }

        @Test
        void amountOutsideTheStackIsRefused() {
            onlyError(map("material", "STONE", "amount", 0), PATH + ".amount");
            onlyError(map("material", "STONE", "amount", 65), PATH + ".amount");
            onlyError(map("material", "STONE", "amount", "0-3"), PATH + ".amount");
            onlyError(map("material", "DIAMOND_SWORD", "amount", 2), PATH + ".amount");
            onlyError(map("material", "ENDER_PEARL", "amount", "1-17"), PATH + ".amount");
            onlyError(map("content-id", "hunter_sword", "amount", 2), PATH + ".amount");
            onlyError(map("content-id", "relic_pearl", "amount", 17), PATH + ".amount");
        }

        @Test
        void malformedAmountsAreRefused() {
            assertTrue(onlyError(map("material", "STONE", "amount", "5-2"), PATH + ".amount").reason()
                    .contains("2-5"));
            onlyError(map("material", "STONE", "amount", "abc"), PATH + ".amount");
            onlyError(map("material", "STONE", "amount", "3"), PATH + ".amount");
            onlyError(map("material", "STONE", "amount", 1.5), PATH + ".amount");
            onlyError(map("material", "STONE", "amount", 5_000_000_000L), PATH + ".amount");
        }

        @Test
        void nameIsTextOrANumber() {
            assertEquals("&cX", ok(map("material", "STONE", "name", "&cX")).name());
            assertEquals("12", ok(map("material", "STONE", "name", 12)).name());
            onlyError(map("material", "STONE", "name", List.of("x")), PATH + ".name");
            onlyError(map("material", "STONE", "name", true), PATH + ".name");
        }

        @Test
        void loreIsForIconsOnly() {
            assertTrue(onlyError(map("material", "STONE", "lore", List.of("x")), PATH + ".lore").reason()
                    .contains("display: true"));
            assertEquals(List.of("a", "2"), ok(map("material", "STONE", "display", true, "lore", List.of("a", 2)))
                    .lore());
            onlyError(map("material", "STONE", "display", true, "lore", "x"), PATH + ".lore");
            List<Object> withNull = new java.util.ArrayList<>();
            withNull.add("a");
            withNull.add(null);
            onlyError(map("material", "STONE", "display", true, "lore", withNull), PATH + ".lore[1]");
            onlyError(map("material", "STONE", "display", true, "lore", List.of(List.of("x"))), PATH + ".lore[0]");
        }

        @Test
        void glowIsABooleanAndExcludesEnchantments() {
            assertTrue(ok(map("material", "STONE", "glow", true)).glow());
            onlyError(map("material", "STONE", "glow", "yes"), PATH + ".glow");
            onlyError(map("material", "STONE", "glow", true, "enchantments", map("DURABILITY", 1)), PATH + ".glow");
        }

        @Test
        void enchantmentsByBukkitName() {
            assertEquals(Map.of(Enchantment.DAMAGE_ALL, 3, Enchantment.DURABILITY, 10),
                    ok(map("material", "STONE", "enchantments", map("damage_all", 3, "DURABILITY", 10)))
                            .enchantments());
        }

        @Test
        void badEnchantmentsAreRefusedOneByOne() {
            onlyError(map("material", "STONE", "enchantments", map("SHARPNESS", 1)), PATH + ".enchantments.SHARPNESS");
            onlyError(map("material", "STONE", "enchantments", map("DURABILITY", 0)), PATH + ".enchantments.DURABILITY");
            onlyError(map("material", "STONE", "enchantments", map("DURABILITY", 40_000)),
                    PATH + ".enchantments.DURABILITY");
            onlyError(map("material", "STONE", "enchantments", map("DURABILITY", "3")),
                    PATH + ".enchantments.DURABILITY");
            onlyError(map("material", "STONE", "enchantments", map("DURABILITY", 1, "durability", 2)),
                    PATH + ".enchantments.durability");
            onlyError(map("material", "STONE", "enchantments", List.of("DURABILITY")), PATH + ".enchantments");
        }

        @Test
        void pdcRefusesTheDisplayMarkAndTheContentIdKey() {
            assertTrue(onlyError(map("material", "STONE", "pdc", map("beltaria_commons:display", 1)),
                    PATH + ".pdc.beltaria_commons:display").reason().contains("display: true"));
            assertTrue(onlyError(map("material", "STONE", "pdc", map("beltaria_content:id", "hunter_sword")),
                    PATH + ".pdc.beltaria_content:id").reason().contains("content-id"));
        }

        @Test
        void pdcRefusesTheWholeContentNamespaceEvenWhenContentIsAbsent() {
            onlyError(map("material", "STONE", "pdc", map("beltaria_content:tier", 2)),
                    PATH + ".pdc.beltaria_content:tier");
            ItemSpec.Parsed absent = ItemSpec.parse(map("material", "STONE", "pdc", map("beltaria_content:id", "x")),
                    PATH, ContentResolver.ABSENT);
            assertEquals(List.of(PATH + ".pdc.beltaria_content:id"),
                    absent.errors().stream().map(ConfigError::path).toList());
        }

        @Test
        void nbtIsForIconsOnlyAndMustParse() {
            assertEquals("{HideFlags:63}", ok(map("material", "STONE", "display", true, "nbt", "{HideFlags:63}"))
                    .nbt());
            onlyError(map("material", "STONE", "nbt", "{HideFlags:63}"), PATH + ".nbt");
            onlyError(map("material", "STONE", "display", true, "nbt", "{HideFlags:63"), PATH + ".nbt");
            onlyError(map("material", "STONE", "display", true, "nbt", "HideFlags:63"), PATH + ".nbt");
            onlyError(map("material", "STONE", "display", true, "nbt", 63), PATH + ".nbt");
            onlyError(map("material", "STONE", "display", true, "nbt", " "), PATH + ".nbt");
        }

        @Test
        void nbtIsRefusedOnAContentItem() {
            // modifyItemStack remplace tout le tag : l'icone perdrait l'identifiant et le PDC de BeltariaContent
            onlyError(map("content-id", "hunter_sword", "display", true, "nbt", "{HideFlags:63}"), PATH + ".nbt");
        }

        @Test
        void contentItemKeepsWhatItIsEnchantedWith() {
            onlyError(map("content-id", "blessed_pick", "glow", true), PATH + ".glow");
            onlyError(map("content-id", "blessed_pick", "enchantments", map("DURABILITY", 1)),
                    PATH + ".enchantments.DURABILITY");
            assertTrue(ok(map("content-id", "hunter_sword", "glow", true)).glow());
            assertEquals(Map.of(Enchantment.DAMAGE_ALL, 4),
                    ok(map("content-id", "blessed_pick", "enchantments", map("DAMAGE_ALL", 4))).enchantments());
        }

        @Test
        void displayIsABoolean() {
            assertTrue(ok(map("material", "STONE", "display", true)).display());
            onlyError(map("material", "STONE", "display", "oui"), PATH + ".display");
        }
    }

    @Nested
    class Build {

        @Test
        void materialItemCarriesEveryField() {
            ItemSpec spec = ok(map("material", "WOOL", "data", 14, "amount", 7, "name", "&cRouge",
                    "enchantments", map("DURABILITY", 2), "pdc", map("beltaria_shop:price", 12)));
            ItemStack stack = spec.build(content);
            assertEquals(Material.WOOL, stack.getType());
            assertEquals(7, stack.getAmount());
            assertEquals(14, stack.getDurability());
            ItemMeta meta = stack.getItemMeta();
            assertEquals(ChatColor.RED + "Rouge", meta.getDisplayName());
            assertEquals(Map.of(Enchantment.DURABILITY, 2), meta.getEnchants());
            assertEquals(12, meta.getPersistentDataContainer().get(PdcValues.key("beltaria_shop:price"),
                    PersistentDataType.INTEGER));
            assertFalse(Display.isDisplay(stack));
            assertTrue(meta.getItemFlags().isEmpty());
            assertTrue(server.appliedNbt.isEmpty());
        }

        @Test
        void contentItemKeepsItsIdAndGetsTheConfiguredExtras() {
            ItemSpec spec = ok(map("content-id", "mana_shard", "amount", 5, "name", "Eclat",
                    "pdc", map("beltaria_crates:tier", "rare")));
            ItemStack stack = spec.build(content);
            assertEquals(Material.PRISMARINE_SHARD, stack.getType());
            assertEquals(5, stack.getAmount());
            assertEquals("mana_shard", content.idOf(stack));
            assertEquals("Eclat", stack.getItemMeta().getDisplayName());
            assertEquals("rare", stack.getItemMeta().getPersistentDataContainer()
                    .get(PdcValues.key("beltaria_crates:tier"), PersistentDataType.STRING));
        }

        @Test
        void glowIsAHiddenEnchantment() {
            ItemMeta meta = ok(map("material", "STONE", "glow", true)).build(content).getItemMeta();
            assertEquals(Map.of(Enchantment.DURABILITY, 1), meta.getEnchants());
            assertEquals(Set.of(ItemFlag.HIDE_ENCHANTS), meta.getItemFlags());
        }

        @Test
        void iconIsMarkedHidesAttributesAndAppliesNbtAndLore() {
            ItemSpec spec = ok(map("material", "DIAMOND_SWORD", "display", true, "lore", List.of("&7a"),
                    "nbt", "{HideFlags:63}"));
            ItemStack stack = spec.build(content);
            assertTrue(Display.isDisplay(stack));
            PersistentDataContainer pdc = stack.getItemMeta().getPersistentDataContainer();
            assertEquals((byte) 1, pdc.get(Display.KEY, PersistentDataType.BYTE));
            assertTrue(stack.getItemMeta().getItemFlags().contains(ItemFlag.HIDE_ATTRIBUTES));
            assertEquals(List.of(ChatColor.GRAY + "a"), stack.getItemMeta().getLore());
            assertEquals(List.of("{HideFlags:63}"), server.appliedNbt);
        }

        @Test
        void contentIconIsTheContentItemWithTheMark() {
            ItemStack stack = ok(map("content-id", "hunter_sword", "display", true)).build(content);
            assertTrue(Display.isDisplay(stack));
            assertEquals("hunter_sword", content.idOf(stack));
        }

        @Test
        void contentItemKeepsItsOwnEnchantmentsAndGetsNewOnes() {
            ItemStack stack = ok(map("content-id", "blessed_pick", "enchantments", map("DAMAGE_ALL", 4)))
                    .build(content);
            assertEquals(Map.of(Enchantment.DURABILITY, 3, Enchantment.DIG_SPEED, 2, Enchantment.DAMAGE_ALL, 4),
                    stack.getItemMeta().getEnchants());
            assertEquals("blessed_pick", content.idOf(stack));
        }

        @Test
        void nbtReplacesTheWholeTagLikeTheServer() {
            // le faux serveur remplace la meta comme CraftMagicNumbers : un NBT sur un item de BeltariaContent
            // effacerait son identifiant, d'ou le refus a la lecture
            ItemStack stack = content.build("hunter_sword", 1);
            @SuppressWarnings("deprecation")
            ItemStack after = org.bukkit.Bukkit.getUnsafe().modifyItemStack(stack, "{HideFlags:63}");
            assertEquals(Material.DIAMOND_SWORD, after.getType());
            assertNull(content.idOf(stack));
        }

        @Test
        void eachBuildIsANewStack() {
            ItemSpec spec = ok(map("material", "STONE", "name", "x"));
            ItemStack first = spec.build(content);
            ItemStack second = spec.build(content);
            assertFalse(first == second);
            first.setAmount(9);
            assertEquals(1, second.getAmount());
        }

        @Test
        void rangeIsRolledWithinItsBounds() {
            ItemSpec spec = ok(map("material", "STONE", "amount", "2-4"));
            Random random = new Random(7);
            boolean[] seen = new boolean[5];
            for (int i = 0; i < 200; i++) {
                int amount = spec.build(content, random).getAmount();
                assertTrue(amount >= 2 && amount <= 4, "quantite " + amount);
                seen[amount] = true;
            }
            assertTrue(seen[2] && seen[3] && seen[4]);
        }

        @Test
        void explicitCountIsBounded() {
            ItemSpec spec = ok(map("material", "STONE"));
            assertEquals(10, spec.build(content, 10).getAmount());
            assertThrows(IllegalArgumentException.class, () -> spec.build(content, 0));
            assertThrows(IllegalArgumentException.class, () -> spec.build(content, 65));
        }

        @Test
        void contentItemRemovedSinceTheReadFailsLoudly() {
            ItemSpec spec = ok(map("content-id", "hunter_sword"));
            content.catalog().remove("hunter_sword");
            IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> spec.build(content));
            assertTrue(thrown.getMessage().contains("hunter_sword"));
        }
    }

    @Nested
    class Invariants {

        @Test
        void invariantsHoldWithoutTheParser() {
            ItemSpec.Amount one = ItemSpec.Amount.ONE;
            assertThrows(IllegalArgumentException.class, () -> new ItemSpec(null, null, (short) 0, one, null,
                    List.of(), false, Map.of(), PdcValues.EMPTY, null, false));
            assertThrows(IllegalArgumentException.class, () -> new ItemSpec("a", Material.STONE, (short) 0, one,
                    null, List.of(), false, Map.of(), PdcValues.EMPTY, null, false));
            assertThrows(IllegalArgumentException.class, () -> new ItemSpec("a", null, (short) 1, one, null,
                    List.of(), false, Map.of(), PdcValues.EMPTY, null, false));
            assertThrows(IllegalArgumentException.class, () -> new ItemSpec(null, Material.AIR, (short) 0, one,
                    null, List.of(), false, Map.of(), PdcValues.EMPTY, null, false));
            assertThrows(IllegalArgumentException.class, () -> new ItemSpec(null, Material.STONE, (short) 0, one,
                    null, List.of("x"), false, Map.of(), PdcValues.EMPTY, null, false));
            assertThrows(IllegalArgumentException.class, () -> new ItemSpec(null, Material.STONE, (short) 0, one,
                    null, List.of(), false, Map.of(), PdcValues.EMPTY, "{}", false));
            assertThrows(IllegalArgumentException.class, () -> new ItemSpec(null, Material.STONE, (short) 0, one,
                    null, List.of(), true, Map.of(Enchantment.DURABILITY, 1), PdcValues.EMPTY, null, false));
            assertThrows(IllegalArgumentException.class, () -> new ItemSpec(null, Material.STONE, (short) 0, one,
                    null, List.of(), false, Map.of(Enchantment.DURABILITY, 0), PdcValues.EMPTY, null, false));
        }

        @Test
        void amountBounds() {
            assertThrows(IllegalArgumentException.class, () -> new ItemSpec.Amount(0, 1));
            assertThrows(IllegalArgumentException.class, () -> new ItemSpec.Amount(3, 2));
            assertThrows(IllegalArgumentException.class, () -> new ItemSpec.Amount(1, 65));
        }

        @Test
        void describeIsTheCanonicalBlock() {
            ItemSpec spec = ok(map("material", "wool", "data", 2, "amount", "1-3", "glow", false,
                    "enchantments", map("DURABILITY", 1, "DAMAGE_ALL", 2), "display", false));
            assertEquals(map("material", "WOOL", "data", 2, "amount", "1-3",
                    "enchantments", map("DAMAGE_ALL", 2, "DURABILITY", 1)), spec.describe());
            assertEquals(spec, ok(spec.describe()));
        }
    }
}
