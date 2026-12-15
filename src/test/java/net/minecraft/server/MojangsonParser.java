package net.minecraft.server;

/**
 * Analyseur NBT du serveur, pour les tests : {@code NbtCheck} le trouve par reflexion sous ce nom, comme sur un serveur
 * sans version de package. Accepte un compose {@code {...}} aux accolades et crochets equilibres, refuse le reste en
 * levant comme le vrai.
 */
public final class MojangsonParser {

    private MojangsonParser() {
    }

    public static Object parse(String nbt) {
        String text = nbt.trim();
        if (!text.startsWith("{") || !text.endsWith("}")) {
            throw new IllegalArgumentException("Invalid tag encountered, expected '{' as first char.");
        }
        int depth = 0;
        for (char c : text.toCharArray()) {
            if (c == '{' || c == '[') {
                depth++;
            } else if (c == '}' || c == ']') {
                depth--;
                if (depth < 0) {
                    throw new IllegalArgumentException("Unbalanced brackets");
                }
            }
        }
        if (depth != 0) {
            throw new IllegalArgumentException("Unbalanced brackets");
        }
        return text;
    }
}
