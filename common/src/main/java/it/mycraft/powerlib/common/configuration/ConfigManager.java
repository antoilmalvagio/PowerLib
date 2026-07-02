package it.mycraft.powerlib.common.configuration;

public abstract class ConfigManager {

    public abstract Configuration get(String file);

    /**
     * Same as #create(String,String) but source name equals to the new one
     *
     * @param file The config file name
     * @return The new file
     */
    public abstract Configuration create(String file, String source);

    public abstract Configuration create(String file);

    /**
     * Creates a config file if missing, then updates it with missing keys from the bundled resource.
     * The default implementation preserves the old behavior for platforms that do not support merging yet.
     *
     * @param file The config file name
     * @param source The bundled resource path
     * @return The loaded configuration
     */
    public Configuration createAndUpdate(String file, String source) {
        return create(file, source);
    }

    /**
     * Same as #createAndUpdate(String,String) but source name equals to the new one.
     *
     * @param file The config file name
     * @return The loaded configuration
     */
    public Configuration createAndUpdate(String file) {
        return createAndUpdate(file, file);
    }

    /**
     * Creates and updates a config using platform-specific safe merge options when supported.
     *
     * @param file The config file name
     * @param source The bundled resource path
     * @param options The merge options
     * @return The loaded configuration
     */
    public Configuration createAndUpdate(String file, String source, ConfigUpdateOptions options) {
        return createAndUpdate(file, source);
    }

    /**
     * Same as #createAndUpdate(String,String,ConfigUpdateOptions) but source name equals to the new one.
     *
     * @param file The config file name
     * @param options The merge options
     * @return The loaded configuration
     */
    public Configuration createAndUpdate(String file, ConfigUpdateOptions options) {
        return createAndUpdate(file, file, options);
    }

    /**
     * Saves the config file changes and updates it in the local Map
     *
     * @param file The config file name
     */
    public abstract void save(String file);

    /**
     * Reloads a config file
     *
     * @param file The config file name
     * @author Original code from JavaPlugin.class
     */
    public abstract void reload(String file);

    /**
     * Reloads all config files
     */
    public abstract void reloadAll();
}
