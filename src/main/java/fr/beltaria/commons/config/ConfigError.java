package fr.beltaria.commons.config;

import java.util.Objects;

/**
 * Une erreur de configuration relevee sans etre levee : le chemin YAML fautif et ce qui est refuse. Les lecteurs qui
 * collectent toutes les erreurs d'un bloc en rendent la liste, pour que l'administrateur les corrige en une fois.
 *
 * @param path   chemin YAML complet ({@code rewards.sword.enchantments.DAMAGE_ALL})
 * @param reason ce qui est refuse, la valeur recue et ce qui est attendu
 */
public record ConfigError(String path, String reason) {

    public ConfigError {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(reason, "reason");
    }

    /** {@code chemin : raison}. */
    @Override
    public String toString() {
        return path + " : " + reason;
    }
}
