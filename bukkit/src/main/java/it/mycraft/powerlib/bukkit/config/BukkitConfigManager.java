package it.mycraft.powerlib.bukkit.config;

import it.mycraft.powerlib.common.chat.Message;
import it.mycraft.powerlib.common.configuration.ConfigManager;
import it.mycraft.powerlib.common.configuration.ConfigUpdateOptions;
import it.mycraft.powerlib.common.configuration.ConfigUpdateResult;
import it.mycraft.powerlib.common.configuration.Configuration;
import it.mycraft.powerlib.common.configuration.ConfigurationProvider;
import it.mycraft.powerlib.common.configuration.YamlConfiguration;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.logging.Level;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * @author AlbeMiglio
 * @version 1.2.2
 */
public class BukkitConfigManager extends ConfigManager {

    private static final ConcurrentMap<String, Object> UPDATE_LOCKS = new ConcurrentHashMap<>();
    private static final DateTimeFormatter BACKUP_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private HashMap<String, Configuration> configs;
    private JavaPlugin plugin;
    private File folder;
    private File serverJar;
    private File pluginJar;

    public BukkitConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.configs = new HashMap<>();
        try {
            serverJar = new File(JavaPlugin.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            pluginJar = new File(plugin.getClass().getProtectionDomain().getCodeSource().getLocation().getPath());
            folder = this.plugin.getDataFolder();
            if (!folder.exists()) {
                folder.mkdir();
            }
        } catch (URISyntaxException ex) {
            Bukkit.getLogger().log(Level.SEVERE, "Exception encountered while creating ConfigManager! Please contact an administrator!");
        }
    }

    /**
     * Gets a config file from the local Map
     * Returns NULL if the config file isn't inside the map!
     *
     * @param file The config file name
     * @return The related FileConfiguration
     */
    public Configuration get(String file) {
        return this.configs.getOrDefault(file, null);
    }

    /**
     * Same as #create(String,String) but source name equals to the new one
     *
     * @param file The config file name
     * @return The new file
     */
    public Configuration create(String file, String source) {
        File resourcePath = new File(folder + File.separator + file);
        if (!resourcePath.exists()) {
            createYAML(file, source, false);
        }
        reload(file);
        return this.configs.get(file);
    }

    public Configuration create(String file) {
        return create(file, file);
    }

    /**
     * Creates the config if missing and inserts missing keys from the bundled default resource.
     * Existing values are never overwritten. Existing lists are not merged.
     * Existing file lines and comments are preserved as much as possible by patching text instead of rewriting YAML.
     *
     * @param file The config file name
     * @param source The bundled resource path
     * @return The loaded and possibly updated configuration
     */
    @Override
    public Configuration createAndUpdate(String file, String source) {
        return createAndUpdate(file, source, ConfigUpdateOptions.defaults());
    }

    /**
     * Creates the config if missing and inserts missing keys from the bundled default resource.
     *
     * @param file The config file name
     * @param source The bundled resource path
     * @param options The update options
     * @return The loaded and possibly updated configuration
     */
    @Override
    public Configuration createAndUpdate(String file, String source, ConfigUpdateOptions options) {
        create(file, source);
        updateMissingDefaultsResult(file, source, options);
        return this.configs.get(file);
    }

    /**
     * Adds missing keys from a bundled default resource into an existing config file.
     * Existing values are never overwritten. Existing lists are not merged.
     *
     * @param file The config file name
     * @param source The bundled resource path
     * @return the list of added config paths
     */
    public List<String> updateMissingDefaults(String file, String source) {
        return updateMissingDefaultsResult(file, source, ConfigUpdateOptions.defaults()).addedPaths();
    }

    public List<String> updateMissingDefaults(String file) {
        return updateMissingDefaults(file, file);
    }

    public ConfigUpdateResult updateMissingDefaultsResult(String file, String source) {
        return updateMissingDefaultsResult(file, source, ConfigUpdateOptions.defaults());
    }

    public ConfigUpdateResult updateMissingDefaultsResult(String file) {
        return updateMissingDefaultsResult(file, file, ConfigUpdateOptions.defaults());
    }

    public ConfigUpdateResult updateMissingDefaultsResult(String file, String source, ConfigUpdateOptions options) {
        ConfigUpdateOptions safeOptions = options == null ? ConfigUpdateOptions.defaults() : options;
        File configFile = new File(folder + File.separator + file);
        Object lock = UPDATE_LOCKS.computeIfAbsent(lockKey(configFile), ignored -> new Object());
        synchronized (lock) {
            return updateMissingDefaultsLocked(file, source, safeOptions, configFile);
        }
    }

    private ConfigUpdateResult updateMissingDefaultsLocked(String file, String source, ConfigUpdateOptions options, File configFile) {
        ConfigUpdateResult.Builder result = ConfigUpdateResult.builder(file).dryRun(options.dryRun());
        if (!configFile.exists()) {
            createYAML(file, source, false);
        }

        Configuration current = load(file);
        Configuration defaults = loadResource(source);
        Configuration missing = new Configuration();
        List<String> addedPaths = new ArrayList<>();

        if (current == null || defaults == null) {
            if (current != null) {
                put(file, current);
            }
            return result.warning("Current or default configuration could not be loaded").build();
        }

        if (!collectMissing(current, defaults, missing, "", addedPaths)) {
            put(file, current);
            return result.build();
        }

        result.changed(true).addedPaths(addedPaths);
        if (options.dryRun()) {
            put(file, current);
            if (options.logChanges()) {
                plugin.getLogger().info("[Config] Dry run for " + file + " would add: " + String.join(", ", addedPaths));
            }
            return result.build();
        }

        File backup = null;
        try {
            String updated = buildUpdatedContent(configFile, current, missing);
            validateYaml(updated, file);
            if (options.backup()) {
                backup = createBackup(configFile, options.timestampedBackup());
                result.backupPath(backup.getAbsolutePath());
            }

            writeContent(configFile, updated, options.atomicWrite());
            if (options.validateAfterWrite()) {
                validateYaml(configFile);
            }
            reload(file);
            if (options.backup() && options.timestampedBackup()) {
                cleanupOldBackups(configFile, options.maxBackups());
            }
            if (options.logChanges()) {
                plugin.getLogger().info("[Config] Added missing defaults to " + file + ": " + String.join(", ", addedPaths));
            }
            return result.written(true).build();
        } catch (IOException | RuntimeException ex) {
            restoreBackup(backup, configFile);
            plugin.getLogger().log(Level.SEVERE, "[Config] Could not update missing defaults for " + file, ex);
            put(file, current);
            return result.warning(ex.getMessage()).build();
        }
    }

    /**
     * Saves the config file changes and updates it in the local Map
     *
     * @param file The config file name
     */
    public void save(String file) {
        Configuration config = get(file);
        if (config == null) {
            throw new IllegalArgumentException("The specified configuration file doesn't exist!");
        }
        try {
            ConfigurationProvider.getProvider(YamlConfiguration.class)
                    .save(config, new File(folder + File.separator + file));
        } catch (IOException ex) {
            Bukkit.getLogger().log(Level.SEVERE, "Exception encountered while saving a yaml file! Please contact an administrator!");
        }
        this.put(file, config);
    }

    /**
     * Reloads a config file
     *
     * @param file The config file name
     * @author Original code from JavaPlugin.class
     */
    public void reload(String file) {
        if (!this.configs.containsKey(file)) {
            createYAML(file, false);
        }
        Configuration conf = this.load(file);
        this.put(file, conf);
    }

    /**
     * Reloads all config files
     */
    public void reloadAll() {
        this.configs.keySet().forEach(this::reload);
    }

    /**
     * Loads a config file
     *
     * @param file The config file name
     * @return the loaded file
     */
    private Configuration load(String file) {
        try {
            return ConfigurationProvider.getProvider(YamlConfiguration.class)
                    .load(new File(folder + File.separator + file));
        } catch (IOException ex) {
            Bukkit.getLogger().log(Level.SEVERE, "Exception encountered while loading a yaml file! Please contact an administrator!");
            return null;
        }
    }

    private Configuration loadResource(String source) {
        try (InputStream inputStream = getResourceAsStream(source)) {
            if (inputStream == null) {
                plugin.getLogger().warning("[Config] Default resource not found: " + source);
                return null;
            }
            return ConfigurationProvider.getProvider(YamlConfiguration.class).load(inputStream);
        } catch (IOException | ClassNotFoundException | URISyntaxException ex) {
            plugin.getLogger().log(Level.SEVERE, "[Config] Could not load default resource: " + source, ex);
            return null;
        }
    }

    private boolean collectMissing(Configuration target, Configuration defaults, Configuration missing,
                                   String prefix, List<String> addedPaths) {
        boolean changed = false;
        for (String key : defaults.getKeys()) {
            Object defaultValue = defaults.get(key);
            Object currentValue = target.get(key, null);
            String path = prefix.isEmpty() ? key : prefix + "." + key;

            if (currentValue == null) {
                missing.set(key, cloneValue(defaultValue));
                collectLeafPaths(defaultValue, path, addedPaths);
                changed = true;
                continue;
            }

            if (currentValue instanceof Configuration && defaultValue instanceof Configuration) {
                Configuration childMissing = new Configuration();
                if (collectMissing((Configuration) currentValue, (Configuration) defaultValue, childMissing, path, addedPaths)) {
                    missing.set(key, childMissing);
                    changed = true;
                }
            }
        }
        return changed;
    }

    private String buildUpdatedContent(File configFile, Configuration current, Configuration missing) throws IOException {
        String original = Files.readString(configFile.toPath(), StandardCharsets.UTF_8);
        String lineSeparator = original.contains("\r\n") ? "\r\n" : "\n";
        List<String> lines = new ArrayList<>(List.of(original.split("\\R", -1)));
        if (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) {
            lines.remove(lines.size() - 1);
        }

        insertMissingIntoSection(lines, current, missing, new ArrayList<>());

        return String.join(lineSeparator, lines) + lineSeparator;
    }

    private void insertMissingIntoSection(List<String> lines, Configuration current, Configuration missing, List<String> path) {
        for (String key : missing.getKeys()) {
            Object missingValue = missing.get(key);
            Object currentValue = current.get(key, null);

            if (currentValue instanceof Configuration && missingValue instanceof Configuration) {
                List<String> childPath = new ArrayList<>(path);
                childPath.add(key);
                insertMissingIntoSection(lines, (Configuration) currentValue, (Configuration) missingValue, childPath);
                continue;
            }

            insertNode(lines, path, key, missingValue);
        }
    }

    private void insertNode(List<String> lines, List<String> parentPath, String key, Object value) {
        int indent = 0;
        int insertIndex = lines.size();
        if (!parentPath.isEmpty()) {
            SectionLocation parent = findSection(lines, parentPath);
            if (parent == null) {
                insertNode(lines, parentPath.subList(0, parentPath.size() - 1), parentPath.get(parentPath.size() - 1), new Configuration());
                parent = findSection(lines, parentPath);
            }
            if (parent != null) {
                indent = parent.indent + 2;
                insertIndex = findSectionEnd(lines, parent.line, parent.indent);
            }
        }

        List<String> rendered = renderNode(key, value, indent);
        if (insertIndex == lines.size() && !lines.isEmpty() && !lines.get(lines.size() - 1).isBlank()) {
            lines.add("");
            insertIndex++;
        }
        lines.addAll(insertIndex, rendered);
    }

    private List<String> renderNode(String key, Object value, int indent) {
        Configuration wrapper = new Configuration();
        wrapper.set(key, cloneValue(value));
        StringWriter writer = new StringWriter();
        ConfigurationProvider.getProvider(YamlConfiguration.class).save(wrapper, writer);

        String prefix = " ".repeat(Math.max(0, indent));
        List<String> rendered = new ArrayList<>();
        for (String line : writer.toString().split("\\R")) {
            if (!line.isEmpty()) {
                rendered.add(prefix + line);
            }
        }
        return rendered;
    }

    private SectionLocation findSection(List<String> lines, List<String> path) {
        int searchStart = 0;
        int searchEnd = lines.size();
        int expectedIndent = 0;
        SectionLocation found = null;

        for (String segment : path) {
            found = null;
            for (int i = searchStart; i < searchEnd; i++) {
                String line = lines.get(i);
                if (isIgnorableYamlLine(line)) {
                    continue;
                }
                int indent = indentation(line);
                if (indent == expectedIndent && keyMatches(line, segment)) {
                    found = new SectionLocation(i, indent);
                    break;
                }
            }
            if (found == null) {
                return null;
            }
            searchStart = found.line + 1;
            searchEnd = findSectionEnd(lines, found.line, found.indent);
            expectedIndent = found.indent + 2;
        }
        return found;
    }

    private int findSectionEnd(List<String> lines, int sectionLine, int sectionIndent) {
        int end = lines.size();
        for (int i = sectionLine + 1; i < lines.size(); i++) {
            String line = lines.get(i);
            if (isIgnorableYamlLine(line)) {
                continue;
            }
            if (indentation(line) <= sectionIndent) {
                end = i;
                break;
            }
        }
        while (end > sectionLine + 1 && lines.get(end - 1).isBlank()) {
            end--;
        }
        return end;
    }

    private boolean isIgnorableYamlLine(String line) {
        String trimmed = line.trim();
        return trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("-");
    }

    private int indentation(String line) {
        int count = 0;
        while (count < line.length() && line.charAt(count) == ' ') {
            count++;
        }
        return count;
    }

    private boolean keyMatches(String line, String key) {
        String trimmed = line.trim();
        int colon = trimmed.indexOf(':');
        if (colon <= 0) {
            return false;
        }
        String candidate = trimmed.substring(0, colon).trim();
        if ((candidate.startsWith("\"") && candidate.endsWith("\""))
                || (candidate.startsWith("'") && candidate.endsWith("'"))) {
            candidate = candidate.substring(1, candidate.length() - 1);
        }
        return candidate.equals(key);
    }

    private void collectLeafPaths(Object value, String path, List<String> addedPaths) {
        if (!(value instanceof Configuration)) {
            addedPaths.add(path);
            return;
        }
        Configuration section = (Configuration) value;
        if (section.getKeys().isEmpty()) {
            addedPaths.add(path);
            return;
        }
        for (String child : section.getKeys()) {
            collectLeafPaths(section.get(child), path + "." + child, addedPaths);
        }
    }

    @SuppressWarnings("unchecked")
    private Object cloneValue(Object value) {
        if (value instanceof Configuration) {
            Configuration copy = new Configuration();
            Configuration section = (Configuration) value;
            for (String key : section.getKeys()) {
                copy.set(key, cloneValue(section.get(key)));
            }
            return copy;
        }
        if (value instanceof List<?>) {
            return new ArrayList<>((List<?>) value);
        }
        if (value instanceof Map<?, ?>) {
            return new HashMap<>((Map<String, Object>) value);
        }
        return value;
    }

    private File createBackup(File file, boolean timestamped) throws IOException {
        if (!file.exists()) {
            throw new FileNotFoundException("Config file does not exist: " + file.getName());
        }
        String suffix = timestamped ? ".bak-" + LocalDateTime.now().format(BACKUP_TIMESTAMP) : ".bak";
        File backup = new File(file.getParentFile(), file.getName() + suffix);
        if (backup.exists() && timestamped) {
            backup = new File(file.getParentFile(), file.getName() + suffix + "-" + System.currentTimeMillis());
        }
        Files.copy(file.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
        return backup;
    }

    private void cleanupOldBackups(File file, int maxBackups) {
        if (maxBackups <= 0 || file.getParentFile() == null) {
            return;
        }
        File[] backups = file.getParentFile().listFiles((dir, name) -> name.startsWith(file.getName() + ".bak-"));
        if (backups == null || backups.length <= maxBackups) {
            return;
        }
        List<File> sorted = new ArrayList<>(List.of(backups));
        sorted.sort(Comparator.comparingLong(File::lastModified).reversed());
        for (int i = maxBackups; i < sorted.size(); i++) {
            File backup = sorted.get(i);
            try {
                Files.deleteIfExists(backup.toPath());
            } catch (IOException ex) {
                plugin.getLogger().log(Level.WARNING, "[Config] Could not delete old backup " + backup.getName(), ex);
            }
        }
    }

    private void validateYaml(String yaml, String file) {
        try {
            ConfigurationProvider.getProvider(YamlConfiguration.class).load(yaml);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("Generated YAML is invalid for " + file, ex);
        }
    }

    private void validateYaml(File file) throws IOException {
        try {
            ConfigurationProvider.getProvider(YamlConfiguration.class).load(file);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("Written YAML is invalid for " + file.getName(), ex);
        }
    }

    private void writeContent(File file, String content, boolean atomic) throws IOException {
        Path target = file.toPath();
        Path temp = target.resolveSibling(file.getName() + ".tmp");
        Files.writeString(temp, content, StandardCharsets.UTF_8);
        try {
            if (atomic) {
                try {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } else {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            Files.deleteIfExists(temp);
            throw ex;
        }
    }

    private void restoreBackup(File backup, File target) {
        if (backup == null || !backup.exists()) {
            return;
        }
        try {
            Files.copy(backup.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException restoreEx) {
            plugin.getLogger().log(Level.SEVERE, "[Config] Could not restore backup for " + target.getName(), restoreEx);
        }
    }

    private String lockKey(File file) {
        try {
            return file.getCanonicalPath();
        } catch (IOException ex) {
            return file.getAbsolutePath();
        }
    }

    /**
     * Puts a config in the local Map
     *
     * @param config The config file
     */
    private void put(String file, Configuration config) {
        this.configs.put(file, config);
    }

    /**
     * Creates the file by looking for it inside the jar's resources, then loads it and puts it in the local Map
     *
     * @param resourcePath The file name
     * @param source       The source file name
     * @param replace      Whether the file has to be replaced by the default one although it already exists
     * @author Original code from JavaPlugin.class
     */
    private void createYAML(String resourcePath, String source, boolean replace) {
        try {
            File file = new File(folder + File.separator + resourcePath);
            if (!file.getParentFile().exists() || !file.exists()) {
                file.getParentFile().mkdirs();
                if (file.createNewFile()) {
                    replace = true;
                }
                if (file.length() == 0) {
                    replace = true;
                }
                InputStream resource = getResourceAsStream(source);
                if (resource == null) {
                    throw new FileNotFoundException("Default resource not found: " + source);
                }
                try (InputStream inputStream = resource) {
                    if (replace) {
                        Files.copy(inputStream, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    } else Files.copy(inputStream, file.toPath());
                }
            }
        } catch (IOException | ClassNotFoundException | URISyntaxException e) {
            new Message("&cException encountered while creating a yaml file! Please contact an administrator!",
                    "&cError message: %msg")
                    .addPlaceHolder("%msg", e.getMessage())
                    .sendConsole();
        }
    }

    private void createYAML(String resourcePath, boolean replace) {
        this.createYAML(resourcePath, resourcePath, replace);
    }


    private InputStream getResourceAsStream(String name) throws ClassNotFoundException, URISyntaxException, IOException {

        try (ZipFile file = new ZipFile(pluginJar);
             ZipInputStream zip = new ZipInputStream(pluginJar.toURL().openStream())) {
            boolean stop = false;
            while (!stop) {
                ZipEntry e = zip.getNextEntry();
                if (e == null) {
                    stop = true;
                    continue;
                }
                if (e.getName().equals(name)) {
                    return cloneInputStream(file.getInputStream(e));
                }
            }
        }
        return null;
    }

    private InputStream cloneInputStream(InputStream inputStream) throws IOException {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int bytesRead;
        while ((bytesRead = inputStream.read(buffer)) != -1) {
            outputStream.write(buffer, 0, bytesRead);
        }
        byte[] byteArray = outputStream.toByteArray();
        return new ByteArrayInputStream(byteArray);
    }

    private static final class SectionLocation {
        private final int line;
        private final int indent;

        private SectionLocation(int line, int indent) {
            this.line = line;
            this.indent = indent;
        }
    }
}
