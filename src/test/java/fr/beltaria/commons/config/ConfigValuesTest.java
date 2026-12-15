package fr.beltaria.commons.config;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import fr.beltaria.commons.testutil.TestEnchantments;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigValuesTest {

    static YamlConfiguration yaml(String text) {
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.loadFromString(text);
        } catch (InvalidConfigurationException e) {
            throw new IllegalStateException(e);
        }
        return config;
    }

    /** La configuration refuse avec ce chemin exact. */
    static ConfigException refused(String path, Executable read) {
        ConfigException thrown = assertThrows(ConfigException.class, read);
        assertEquals(path, thrown.path(), thrown.getMessage());
        return thrown;
    }

    @Nested
    class Exceptions {

        @Test
        void messageIsPathThenProblem() {
            ConfigException e = new ConfigException("a.b", "nombre attendu");
            assertEquals("a.b : nombre attendu", e.getMessage());
            assertEquals("a.b", e.path());
            assertEquals("nombre attendu", e.problem());
        }

        @Test
        void inFilePrefixesTheFile() {
            ConfigException e = new ConfigException("a.b", "x").inFile(ConfigException.CONFIG_FILE);
            assertEquals("config.yml : a.b : x", e.getMessage());
            assertEquals("a.b", e.path());
            assertEquals("x", e.problem());
        }

        @Test
        void configErrorPrintsLikeTheException() {
            assertEquals("a.b : x", new ConfigError("a.b", "x").toString());
            assertThrows(NullPointerException.class, () -> new ConfigError(null, "x"));
            assertThrows(NullPointerException.class, () -> new ConfigError("a", null));
        }
    }

    @Nested
    class Paths {

        @Test
        void pathJoinsWithADotExceptAtTheRoot() {
            assertEquals("a.b", ConfigValues.path("a", "b"));
            assertEquals("b", ConfigValues.path("", "b"));
            assertEquals("b", ConfigValues.path(null, "b"));
        }

        @Test
        void sectionIsEmptyWhenAbsentAndRefusedWhenScalar() {
            YamlConfiguration c = yaml("a:\n  x: 1\nb: 2\n");
            assertEquals(1, ConfigValues.section(c, "a").getInt("x"));
            assertTrue(ConfigValues.section(c, "z").getKeys(false).isEmpty());
            assertTrue(ConfigValues.section(null, "z").getKeys(false).isEmpty());
            refused("b", () -> ConfigValues.section(c, "b"));
        }

        @Test
        void blockAcceptsASectionOrAMap() {
            YamlConfiguration c = yaml("a:\n  X: 1\nl:\n  - {K: 2}\ns: 3\n");
            assertEquals(1, ConfigValues.block(c, "root", "a").getInt("X"));
            MemoryConfiguration m = new MemoryConfiguration();
            m.set("b", Map.of("Key", 4));
            assertEquals(4, ConfigValues.block(m, "root", "b").getInt("Key"));
            assertTrue(ConfigValues.block(c, "root", "none").getKeys(false).isEmpty());
            refused("root.s", () -> ConfigValues.block(c, "root", "s"));
        }

        @Test
        void listEntryBecomesASectionWithLowercaseKeys() {
            ConfigurationSection s = ConfigValues.sectionFromListEntry(Map.of("Material", "STONE"), "l[0]");
            assertEquals("STONE", s.getString("material"));
            ConfigurationSection already = new MemoryConfiguration();
            assertSame(already, ConfigValues.sectionFromListEntry(already, "l[0]"));
            refused("l[1]", () -> ConfigValues.sectionFromListEntry("x", "l[1]"));
        }
    }

    @Nested
    class Scalars {

        private final YamlConfiguration c = yaml("""
                flag: true
                yes-no: oui
                one: 1
                text: "&cRouge"
                list: [a]
                num: 12
                big: 3000000000
                dec: 1.5
                neg: -2
                """);

        @Test
        void boolIsStrict() {
            assertTrue(ConfigValues.bool(c, "r", "flag", false));
            assertFalse(ConfigValues.bool(c, "r", "absent", false));
            refused("r.yes-no", () -> ConfigValues.bool(c, "r", "yes-no", false));
            refused("r.one", () -> ConfigValues.bool(c, "r", "one", false));
        }

        @Test
        void stringReadsScalarsAndRefusesBlocks() {
            assertEquals("12", ConfigValues.string(c, "r", "num", null));
            assertEquals("true", ConfigValues.string(c, "r", "flag", null));
            assertEquals("d", ConfigValues.string(c, "r", "absent", "d"));
            refused("r.list", () -> ConfigValues.string(c, "r", "list", null));
        }

        @Test
        void textAndColorTranslateCodes() {
            assertEquals(ChatColor.RED + "Rouge", ConfigValues.text(c, "r", "text", null));
            assertEquals("", ConfigValues.colorize(null));
            YamlConfiguration colors = yaml("ok: '&6&l'\nbad: '&z'\nword: rouge\n");
            assertEquals(ChatColor.GOLD.toString() + ChatColor.BOLD, ConfigValues.color(colors, "", "ok", null));
            refused("bad", () -> ConfigValues.color(colors, "", "bad", null));
            refused("word", () -> ConfigValues.color(colors, "", "word", null));
        }

        @Test
        void integersAreWholeAndBounded() {
            assertEquals(12, ConfigValues.integer(c, "r", "num", 0));
            assertEquals(7, ConfigValues.integer(c, "r", "absent", 7));
            refused("r.dec", () -> ConfigValues.integer(c, "r", "dec", 0));
            refused("r.text", () -> ConfigValues.integer(c, "r", "text", 0));
            refused("r.big", () -> ConfigValues.integer(c, "r", "big", 0));
            refused("r.num", () -> ConfigValues.integer(c, "r", "num", 0, 0, 10));
            refused("r.absent", () -> ConfigValues.integer(c, "r", "absent", 11, 0, 10));
            refused("r.neg", () -> ConfigValues.positiveInt(c, "r", "neg", 1));
            assertEquals(0, ConfigValues.amplifier(c, "r", "absent", 0));
            refused("r.neg", () -> ConfigValues.amplifier(c, "r", "neg", 0));
        }

        @Test
        void directIntegersRefuseDecimalsAndText() {
            assertEquals(3, ConfigValues.integer(3L, "p"));
            assertEquals(3, ConfigValues.positiveInt(3, "p"));
            refused("p", () -> ConfigValues.integer(1.5, "p"));
            refused("p", () -> ConfigValues.integer("3", "p"));
            refused("p", () -> ConfigValues.integer(null, "p"));
            refused("p", () -> ConfigValues.integer(Long.MAX_VALUE, "p"));
            refused("p", () -> ConfigValues.positiveInt(0, "p"));
        }

        @Test
        void numberIsFinite() {
            assertEquals(1.5, ConfigValues.number(c, "r", "dec", 0));
            assertEquals(12.0, ConfigValues.number(c, "r", "num", 0));
            refused("r.text", () -> ConfigValues.number(c, "r", "text", 0));
            MemoryConfiguration m = new MemoryConfiguration();
            m.set("nan", Double.NaN);
            m.set("inf", Double.POSITIVE_INFINITY);
            refused("nan", () -> ConfigValues.number(m, "", "nan", 0));
            refused("inf", () -> ConfigValues.number(m, "", "inf", 0));
        }
    }

    @Nested
    class Durations {

        private final YamlConfiguration c = yaml("""
                every: 30s
                bare: 16
                bad: 3 lunes
                zero: 0s
                long: 1000d
                secs: 2.5
                """);

        @Test
        void durationNeedsAUnitAndStaysInBounds() {
            assertEquals(Duration.ofSeconds(30), ConfigValues.duration(c, "r", "every", Duration.ZERO));
            assertEquals(Duration.ofMinutes(5), ConfigValues.positiveDuration(c, "r", "absent", "5m"));
            refused("r.bare", () -> ConfigValues.duration(c, "r", "bare", Duration.ZERO));
            refused("r.bad", () -> ConfigValues.duration(c, "r", "bad", Duration.ZERO));
            refused("r.zero", () -> ConfigValues.positiveDuration(c, "r", "zero", "1s"));
            assertEquals(Duration.ZERO, ConfigValues.anyDuration(c, "r", "zero", "1s"));
            refused("r.every", () -> ConfigValues.duration(c, "r", "every", "1s", Duration.ZERO,
                    Duration.ofSeconds(10)));
        }

        @Test
        void millisFromSecondsReadsTheOldNumberForm() {
            assertEquals(2500L, ConfigValues.millisFromSeconds(c, "r", "secs", 0));
            assertEquals(1000L, ConfigValues.millisFromSeconds(c, "r", "absent", 1));
            MemoryConfiguration m = new MemoryConfiguration();
            m.set("neg", -1);
            refused("neg", () -> ConfigValues.millisFromSeconds(m, "", "neg", 0));
        }

        @Test
        void ticksAreTextFromTheSecondAndTicksBelow() {
            YamlConfiguration t = yaml("""
                    a: 1.5s
                    b-ticks: 6
                    c: 0.5s
                    d-ticks: 20
                    e: 1s
                    e-ticks: 4
                    f-ticks: -1
                    g: 12
                    h-ticks: 1.5
                    """);
            assertEquals(30, ConfigValues.ticks(t, "r", "a", 0));
            assertEquals(6, ConfigValues.ticks(t, "r", "b", 0));
            assertEquals(9, ConfigValues.ticks(t, "r", "absent", 9));
            assertTrue(refused("r.c", () -> ConfigValues.ticks(t, "r", "c", 0)).problem().contains("c-ticks: 10"));
            assertTrue(refused("r.d-ticks", () -> ConfigValues.ticks(t, "r", "d", 0)).problem().contains("d: 1s"));
            refused("r.e", () -> ConfigValues.ticks(t, "r", "e", 0));
            refused("r.f-ticks", () -> ConfigValues.ticks(t, "r", "f", 0));
            refused("r.g", () -> ConfigValues.ticks(t, "r", "g", 0));
            refused("r.h-ticks", () -> ConfigValues.ticks(t, "r", "h", 0));
        }

        @Test
        void ticksFromTheJarDoNotConflictWithTheFile() {
            YamlConfiguration file = yaml("delay-ticks: 5\n");
            file.setDefaults(yaml("delay: 2s\n"));
            assertEquals(5, ConfigValues.ticks(file, "", "delay", 0));
            YamlConfiguration jarOnly = yaml("other: 1\n");
            jarOnly.setDefaults(yaml("delay: 2s\n"));
            assertEquals(40, ConfigValues.ticks(jarOnly, "", "delay", 0));
        }
    }

    @Nested
    class Lists {

        @Test
        void stringListIsStrict() {
            YamlConfiguration c = yaml("l: [a, 2, true]\ns: x\nn: [a, [b]]\n");
            assertEquals(List.of("a", "2", "true"), ConfigValues.stringList(c, "r", "l", List.of()));
            assertEquals(List.of("d"), ConfigValues.stringList(c, "r", "absent", List.of("d")));
            refused("r.s", () -> ConfigValues.stringList(c, "r", "s", List.of()));
            refused("r.n", () -> ConfigValues.stringList(c, "r", "n", List.of()));
        }

        @Test
        void textListTranslatesCodes() {
            YamlConfiguration c = yaml("l: ['&ca', b]\n");
            assertEquals(List.of(ChatColor.RED + "a", "b"), ConfigValues.textList(c, "r", "l", List.of()));
            assertEquals(List.of("&x"), ConfigValues.textList(c, "r", "absent", List.of("&x")));
        }
    }

    @Nested
    class Names {

        @Test
        void materialByBukkitName() {
            assertEquals(Material.DIAMOND_SWORD, ConfigValues.material(" diamond_sword ", "p"));
            refused("p", () -> ConfigValues.material("EPEE", "p"));
            refused("p", () -> ConfigValues.material(null, "p"));
            YamlConfiguration c = yaml("m: PAPER\nl: [x]\n");
            assertEquals(Material.PAPER, ConfigValues.material(c, "r", "m", Material.STONE));
            assertEquals(Material.STONE, ConfigValues.material(c, "r", "absent", Material.STONE));
            refused("r.l", () -> ConfigValues.material(c, "r", "l", Material.STONE));
        }

        @Test
        void enchantmentByBukkitName() {
            TestEnchantments.register();
            assertEquals(Enchantment.DAMAGE_ALL, ConfigValues.enchantment(" damage_all", "p"));
            refused("p", () -> ConfigValues.enchantment("SHARPNESS", "p"));
            refused("p", () -> ConfigValues.enchantment(null, "p"));
        }

        @Test
        void enumByName() {
            assertEquals(ItemFlag.HIDE_ENCHANTS, ConfigValues.enumValue(ItemFlag.class, "hide_enchants ", "p"));
            refused("p", () -> ConfigValues.enumValue(ItemFlag.class, "HIDE", "p"));
            refused("p", () -> ConfigValues.enumValue(ItemFlag.class, null, "p"));
        }

        @Test
        void potionEffectRefusesUnknownNames() {
            refused("p", () -> ConfigValues.potionEffect("VOLER", "p"));
            refused("p", () -> ConfigValues.potionEffect(null, "p"));
        }
    }

    @Nested
    class Defaults {

        @Test
        void jarDefaultsAreReadBeforeTheFallback() {
            YamlConfiguration file = yaml("other: 1\n");
            file.setDefaults(yaml("size: 9\nflag: true\n"));
            assertEquals(9, ConfigValues.integer(file, "", "size", 1));
            assertTrue(ConfigValues.bool(file, "", "flag", false));
        }

        @Test
        void aBadJarDefaultIsRefusedToo() {
            YamlConfiguration file = yaml("other: 1\n");
            file.setDefaults(yaml("size: neuf\n"));
            refused("size", () -> ConfigValues.integer(file, "", "size", 1));
        }
    }
}
