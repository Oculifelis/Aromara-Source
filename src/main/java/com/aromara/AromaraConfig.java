package com.aromara;

import java.util.Locale;
import java.util.Optional;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The group switches in aromara-common.toml. It is a startup config, read before anything registers, so every switch
 * holds for the whole run and a change needs a restart.
 */
public final class AromaraConfig {
    public static final String FILE = "aromara-common.toml";
    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.BooleanValue BRAZIER_CART;
    private static final ModConfigSpec.BooleanValue BRAZIER_BREWS;
    private static final ModConfigSpec.BooleanValue HUGE_VISHROOMS;
    private static final ModConfigSpec.BooleanValue JEI;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Content groups. Read once when the game starts, so a change needs a restart.",
                "A switched-off group registers nothing and runs none of its code. Its recipes and world generation are",
                "left out too. A server and every player joining it need the same switches.",
                "The research, bundles, Pressing Stone, Arcane Brazier, Candle Vat, oils and Servoscrivener are the base of",
                "the mod and always load. Scents, brazier and oil effects, riddles, portal rituals and every machine number",
                "are datapack JSON, so datapacks control those and they have no switch here.")
                .push("features");
        BRAZIER_CART = b.comment("Brazier Cart: the Arcane Brazier on a minecart, its item and its recipe.")
                .define("brazier_cart", true);
        BRAZIER_BREWS = b.comment("Brazier brews: potions poured on a lit Arcane Brazier or Brazier Cart burn beside the scent.")
                .define("brazier_brews", true);
        HUGE_VISHROOMS = b.comment("Huge vishrooms: the giant vishrooms that grow in magical biomes. The blocks themselves stay.")
                .define("huge_vishrooms", true);
        b.pop();
        b.comment("Support for other mods. Each one only loads when that mod is installed.").push("compat");
        JEI = b.comment("JEI: the pressing, Candle Vat, brazier and portal ritual pages and the information pages.")
                .define("jei", true);
        b.pop();
        SPEC = b.build();
    }

    private AromaraConfig() {
    }

    /** A switch, by the name the {@code aromara:feature} data condition uses. */
    public enum Group {
        BRAZIER_CART("brazier_cart"),
        BRAZIER_BREWS("brazier_brews"),
        HUGE_VISHROOMS("huge_vishrooms"),
        JEI("jei");

        private final String key;

        Group(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }

        private ModConfigSpec.BooleanValue value() {
            return switch (this) {
                case BRAZIER_CART -> AromaraConfig.BRAZIER_CART;
                case BRAZIER_BREWS -> AromaraConfig.BRAZIER_BREWS;
                case HUGE_VISHROOMS -> AromaraConfig.HUGE_VISHROOMS;
                case JEI -> AromaraConfig.JEI;
            };
        }

        /** Whether the group is on. Falls back to the default (on) if the file has not been read. */
        public boolean on() {
            ModConfigSpec.BooleanValue value = value();
            try {
                return value.get();
            } catch (IllegalStateException notLoaded) {
                return value.getDefault();
            }
        }

        public static Optional<Group> byKey(String key) {
            String k = key.toLowerCase(Locale.ROOT);
            for (Group g : values()) {
                if (g.key.equals(k)) {
                    return Optional.of(g);
                }
            }
            return Optional.empty();
        }
    }
}
