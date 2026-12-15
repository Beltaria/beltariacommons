package fr.beltaria.commons.config;

/**
 * Erreur de configuration portant le chemin YAML fautif : {@code cooldowns.ender-pearl.duration : duree invalide
 * "16"}, ou avec le fichier {@code config.yml : cooldowns.ender-pearl.duration : ...}.
 *
 * <p>Toujours levee au chargement, jamais en cours de partie : une valeur invalide doit se voir au demarrage ou au
 * {@code reload}, pas se traduire par un comportement muet.
 */
public final class ConfigException extends IllegalArgumentException {

    public static final String CONFIG_FILE = "config.yml";
    public static final String LANG_FILE = "lang.yml";

    private static final long serialVersionUID = 1L;

    private final String path;
    private final String problem;

    /** Message {@code chemin : probleme}. */
    public ConfigException(String path, String problem) {
        super(path + " : " + problem);
        this.path = path;
        this.problem = problem;
    }

    /** Message {@code fichier : chemin : probleme}. */
    public ConfigException(String file, String path, String problem) {
        super(file + " : " + path + " : " + problem);
        this.path = path;
        this.problem = problem;
    }

    /** Le chemin YAML fautif, sans le fichier. */
    public String path() {
        return path;
    }

    /** Ce qui est refuse et ce qui est attendu, sans le chemin. */
    public String problem() {
        return problem;
    }

    /** La meme erreur, rattachee a {@code file}. */
    public ConfigException inFile(String file) {
        return new ConfigException(file, path, problem);
    }
}
