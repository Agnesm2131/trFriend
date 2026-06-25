package com.agnes9s.trfriend;

import com.agnes9s.trfriend.commands.ArkadasCommand;
import com.agnes9s.trfriend.commands.PartiCommand;
import com.agnes9s.trfriend.db.DatabaseManager;
import com.agnes9s.trfriend.listeners.trFriendListener;
import com.agnes9s.trfriend.party.PartyManager;
import com.agnes9s.trfriend.redis.RedisManager;
import com.agnes9s.trfriend.api.HttpApiServer;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import org.slf4j.Logger;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;

@Plugin(
        id = "trfriend",
        name = "trFriend",
        version = "1.0-SNAPSHOT",
        description = "Velocity friend and party plugin integrated with nwBedwars",
        authors = {"agnes9s_"}
)
public class trFriend {

    private final ProxyServer proxy;
    private final Logger logger;
    private final Path dataDirectory;
    private Map<String, Object> configData;
    private Map<String, Object> messagesData;

    private DatabaseManager databaseManager;
    private RedisManager redisManager;
    private PartyManager partyManager;
    private HttpApiServer apiServer;

    @Inject
    public trFriend(ProxyServer proxy, Logger logger, @DataDirectory Path dataDirectory) {
        this.proxy = proxy;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
    }

    @Subscribe
    public void onProxyInitialization(ProxyInitializeEvent event) {
        logger.info("trFriend başlatılıyor...");
        
        loadConfig();
        loadMessages();

        this.databaseManager = new DatabaseManager(this);
        this.databaseManager.init();

        this.redisManager = new RedisManager(this);
        this.redisManager.init();

        this.partyManager = new PartyManager(this);

        this.apiServer = new HttpApiServer(this);
        this.apiServer.start();

        // Register listeners
        proxy.getEventManager().register(this, new trFriendListener(this));

        // Register commands
        registerCommands();

        logger.info("trFriend başarıyla aktif edildi!");
    }

    public String getMessage(String path) {
        String[] parts = path.split("\\.");
        Object val = messagesData;
        for (String part : parts) {
            if (val instanceof Map) {
                val = ((Map<?, ?>) val).get(part);
            } else {
                return "§cMissing message: " + path;
            }
        }
        return val != null ? val.toString().replace("&", "§") : "§cMissing message: " + path;
    }

    public net.kyori.adventure.text.Component getMessageComponent(String path) {
        String msg = getMessage(path);
        return net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(msg);
    }

    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        logger.info("trFriend kapatılıyor...");
        
        if (apiServer != null) {
            apiServer.stop();
        }

        if (databaseManager != null) {
            databaseManager.close();
        }

        if (redisManager != null) {
            redisManager.close();
        }
    }

    private void registerCommands() {
        // Arkadaş Command
        CommandMeta friendMeta = proxy.getCommandManager().metaBuilder("arkadaş")
                .aliases("friend", "arkadas")
                .plugin(this)
                .build();
        proxy.getCommandManager().register(friendMeta, new ArkadasCommand(this));

        // Parti Command
        CommandMeta partyMeta = proxy.getCommandManager().metaBuilder("parti")
                .aliases("party")
                .plugin(this)
                .build();
        proxy.getCommandManager().register(partyMeta, new PartiCommand(this));

        // Navigation Commands (lobi, lobby, hub, vb.)
        Map<String, Object> navSection = getConfig().getSection("navigation-commands");
        if (navSection != null) {
            for (String cmdName : navSection.keySet()) {
                CommandMeta navMeta = proxy.getCommandManager().metaBuilder(cmdName)
                        .plugin(this)
                        .build();
                proxy.getCommandManager().register(navMeta, new com.agnes9s.trfriend.commands.NavigationCommand(this, cmdName));
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void loadConfig() {
        try {
            if (!Files.exists(dataDirectory)) {
                Files.createDirectories(dataDirectory);
            }
            Path configFile = dataDirectory.resolve("config.yml");
            if (!Files.exists(configFile)) {
                try (InputStream in = getClass().getResourceAsStream("/config.yml")) {
                    if (in != null) {
                        Files.copy(in, configFile);
                    } else {
                        Files.createFile(configFile);
                    }
                }
            }

            try (Reader reader = Files.newBufferedReader(configFile)) {
                Yaml yaml = new Yaml();
                Object obj = yaml.load(reader);
                if (obj instanceof Map) {
                    configData = (Map<String, Object>) obj;
                } else {
                    configData = new LinkedHashMap<>();
                }
            }
        } catch (Exception e) {
            logger.error("Yapılandırma dosyası yüklenirken hata!", e);
            configData = new LinkedHashMap<>();
        }
    }

    @SuppressWarnings("unchecked")
    private void loadMessages() {
        try {
            if (!Files.exists(dataDirectory)) {
                Files.createDirectories(dataDirectory);
            }
            Path messagesFile = dataDirectory.resolve("messages.yml");
            if (!Files.exists(messagesFile)) {
                try (InputStream in = getClass().getResourceAsStream("/messages.yml")) {
                    if (in != null) {
                        Files.copy(in, messagesFile);
                    } else {
                        Files.createFile(messagesFile);
                    }
                }
            }

            try (Reader reader = Files.newBufferedReader(messagesFile)) {
                Yaml yaml = new Yaml();
                Object obj = yaml.load(reader);
                if (obj instanceof Map) {
                    messagesData = (Map<String, Object>) obj;
                } else {
                    messagesData = new LinkedHashMap<>();
                }
            }
        } catch (Exception e) {
            logger.error("Mesajlar dosyası yüklenirken hata!", e);
            messagesData = new LinkedHashMap<>();
        }
    }

    public Path getDataDirectory() {
        return dataDirectory;
    }

    public ProxyServer getProxy() {
        return proxy;
    }

    public Logger getLogger() {
        return logger;
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public RedisManager getRedisManager() {
        return redisManager;
    }

    public PartyManager getPartyManager() {
        return partyManager;
    }

    // Config access helpers
    public Map<String, Object> getConfigData() {
        return configData;
    }

    public ConfigAccessor getConfig() {
        return new ConfigAccessor();
    }

    public class ConfigAccessor {
        @SuppressWarnings("unchecked")
        public Map<String, Object> getSection(String key) {
            Object obj = configData.get(key);
            if (obj instanceof Map) return (Map<String, Object>) obj;
            return new LinkedHashMap<>();
        }

        public String getString(String path, String def) {
            String[] parts = path.split("\\.");
            Object val = configData;
            for (String part : parts) {
                if (val instanceof Map) {
                    val = ((Map<?, ?>) val).get(part);
                } else {
                    return def;
                }
            }
            return val != null ? val.toString() : def;
        }

        public boolean getBoolean(String path, boolean def) {
            String str = getString(path, null);
            return str != null ? Boolean.parseBoolean(str) : def;
        }

        public int getInt(String path, int def) {
            String str = getString(path, null);
            if (str != null) {
                try {
                    return Integer.parseInt(str);
                } catch (NumberFormatException ignored) {}
            }
            return def;
        }

        @SuppressWarnings("unchecked")
        public List<String> getStringList(String path) {
            String[] parts = path.split("\\.");
            Object val = configData;
            for (String part : parts) {
                if (val instanceof Map) {
                    val = ((Map<?, ?>) val).get(part);
                } else {
                    return new ArrayList<>();
                }
            }
            if (val instanceof List) {
                return (List<String>) val;
            }
            return new ArrayList<>();
        }
    }
}
