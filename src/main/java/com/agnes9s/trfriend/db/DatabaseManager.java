package com.agnes9s.trfriend.db;

import com.agnes9s.trfriend.trFriend;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class DatabaseManager {

    private final trFriend plugin;
    private HikariDataSource dataSource;
    private boolean isSQLite = false;

    public DatabaseManager(trFriend plugin) {
        this.plugin = plugin;
    }

    public void init() {
        try {
            HikariConfig config = new HikariConfig();
            
            String host = plugin.getConfig().getString("mysql.host", "localhost");
            int port = plugin.getConfig().getInt("mysql.port", 3306);
            String database = plugin.getConfig().getString("mysql.database", "trfriend");
            String username = plugin.getConfig().getString("mysql.username", "root");
            String password = plugin.getConfig().getString("mysql.password", "");
            int poolSize = plugin.getConfig().getInt("mysql.pool-size", 10);

            config.setDriverClassName("com.mysql.cj.jdbc.Driver");
            config.setJdbcUrl("jdbc:mysql://" + host + ":" + port + "/" + database + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&createDatabaseIfNotExist=true");
            config.setUsername(username);
            config.setPassword(password);
            config.setMaximumPoolSize(poolSize);
            config.addDataSourceProperty("cachePrepStmts", "true");
            config.addDataSourceProperty("prepStmtCacheSize", "250");
            config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");

            dataSource = new HikariDataSource(config);
            isSQLite = false;
            createTables();
            plugin.getLogger().info("MySQL bağlantısı ve havuzu başarıyla kuruldu.");
        } catch (Exception e) {
            plugin.getLogger().warn("MySQL bağlantısı kurulamadı! SQLite veritabanına geçiş yapılıyor...", e);
            try {
                isSQLite = true;
                HikariConfig sqliteConfig = new HikariConfig();
                sqliteConfig.setDriverClassName("org.sqlite.JDBC");
                sqliteConfig.setJdbcUrl("jdbc:sqlite:" + plugin.getDataDirectory().resolve("trfriend.db").toAbsolutePath().toString().replace("\\", "/"));
                sqliteConfig.setMaximumPoolSize(1);
                
                dataSource = new HikariDataSource(sqliteConfig);
                createTables();
                plugin.getLogger().info("SQLite veritabanı başarıyla kuruldu.");
            } catch (Exception ex) {
                plugin.getLogger().error("SQLite veritabanı kurulurken de hata oluştu!", ex);
            }
        }
    }

    public void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
    }

    private void createTables() {
        try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
            if (isSQLite) {
                stmt.executeUpdate("CREATE TABLE IF NOT EXISTS tr_players (" +
                        "uuid VARCHAR(36) PRIMARY KEY, " +
                        "username VARCHAR(16) NOT NULL UNIQUE" +
                        ")");

                stmt.executeUpdate("CREATE TABLE IF NOT EXISTS tr_friends (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        "uuid1 VARCHAR(36) NOT NULL, " +
                        "uuid2 VARCHAR(36) NOT NULL, " +
                        "UNIQUE (uuid1, uuid2)" +
                        ")");

                stmt.executeUpdate("CREATE TABLE IF NOT EXISTS tr_friend_requests (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        "sender VARCHAR(36) NOT NULL, " +
                        "receiver VARCHAR(36) NOT NULL, " +
                        "timestamp BIGINT NOT NULL, " +
                        "UNIQUE (sender, receiver)" +
                        ")");
            } else {
                stmt.executeUpdate("CREATE TABLE IF NOT EXISTS tr_players (" +
                        "uuid VARCHAR(36) PRIMARY KEY, " +
                        "username VARCHAR(16) NOT NULL UNIQUE" +
                        ")");

                stmt.executeUpdate("CREATE TABLE IF NOT EXISTS tr_friends (" +
                        "id INT AUTO_INCREMENT PRIMARY KEY, " +
                        "uuid1 VARCHAR(36) NOT NULL, " +
                        "uuid2 VARCHAR(36) NOT NULL, " +
                        "UNIQUE KEY (uuid1, uuid2)" +
                        ")");

                stmt.executeUpdate("CREATE TABLE IF NOT EXISTS tr_friend_requests (" +
                        "id INT AUTO_INCREMENT PRIMARY KEY, " +
                        "sender VARCHAR(36) NOT NULL, " +
                        "receiver VARCHAR(36) NOT NULL, " +
                        "timestamp BIGINT NOT NULL, " +
                        "UNIQUE KEY (sender, receiver)" +
                        ")");
            }
        } catch (SQLException e) {
            plugin.getLogger().error("Veritabanı tabloları oluşturulurken hata oluştu!", e);
        }
    }

    public void updatePlayer(UUID uuid, String username) {
        String query;
        if (isSQLite) {
            query = "INSERT INTO tr_players (uuid, username) VALUES (?, ?) ON CONFLICT(uuid) DO UPDATE SET username = excluded.username";
        } else {
            query = "INSERT INTO tr_players (uuid, username) VALUES (?, ?) ON DUPLICATE KEY UPDATE username = ?";
        }
        try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, username);
            if (!isSQLite) {
                ps.setString(3, username);
            }
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().error("Oyuncu verisi güncellenirken hata oluştu: " + username, e);
        }
    }

    public UUID getUUIDFromName(String username) {
        String query = "SELECT uuid FROM tr_players WHERE username = ?";
        try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return UUID.fromString(rs.getString("uuid"));
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().error("İsimden UUID aranırken hata oluştu: " + username, e);
        }
        return null;
    }

    public String getNameFromUUID(UUID uuid) {
        String query = "SELECT username FROM tr_players WHERE uuid = ?";
        try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getString("username");
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().error("UUID'den isim aranırken hata oluştu: " + uuid, e);
        }
        return null;
    }

    public boolean addFriendRequest(UUID sender, UUID receiver) {
        String query = "INSERT IGNORE INTO tr_friend_requests (sender, receiver, timestamp) VALUES (?, ?, ?)";
        try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setString(1, sender.toString());
            ps.setString(2, receiver.toString());
            ps.setLong(3, System.currentTimeMillis());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            plugin.getLogger().error("Arkadaşlık isteği eklenirken hata oluştu!", e);
            return false;
        }
    }

    public boolean removeFriendRequest(UUID sender, UUID receiver) {
        String query = "DELETE FROM tr_friend_requests WHERE sender = ? AND receiver = ?";
        try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setString(1, sender.toString());
            ps.setString(2, receiver.toString());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            plugin.getLogger().error("Arkadaşlık isteği silinirken hata oluştu!", e);
            return false;
        }
    }

    public boolean hasFriendRequest(UUID sender, UUID receiver) {
        String query = "SELECT id FROM tr_friend_requests WHERE sender = ? AND receiver = ?";
        try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setString(1, sender.toString());
            ps.setString(2, receiver.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            plugin.getLogger().error("Arkadaşlık isteği kontrol edilirken hata oluştu!", e);
            return false;
        }
    }

    public List<UUID> getPendingRequests(UUID receiver) {
        List<UUID> list = new ArrayList<>();
        String query = "SELECT sender FROM tr_friend_requests WHERE receiver = ?";
        try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setString(1, receiver.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(UUID.fromString(rs.getString("sender")));
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().error("Bekleyen istekler listelenirken hata oluştu!", e);
        }
        return list;
    }

    public List<UUID> getSentRequests(UUID sender) {
        List<UUID> list = new ArrayList<>();
        String query = "SELECT receiver FROM tr_friend_requests WHERE sender = ?";
        try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setString(1, sender.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(UUID.fromString(rs.getString("receiver")));
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().error("Gönderilen istekler listelenirken hata oluştu!", e);
        }
        return list;
    }

    public boolean addFriend(UUID p1, UUID p2) {
        String u1 = p1.toString();
        String u2 = p2.toString();
        // Storing sorted to avoid duplicates
        if (u1.compareTo(u2) > 0) {
            String temp = u1;
            u1 = u2;
            u2 = temp;
        }

        String query = "INSERT IGNORE INTO tr_friends (uuid1, uuid2) VALUES (?, ?)";
        try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setString(1, u1);
            ps.setString(2, u2);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            plugin.getLogger().error("Arkadaş eklenirken hata oluştu!", e);
            return false;
        }
    }

    public boolean removeFriend(UUID p1, UUID p2) {
        String u1 = p1.toString();
        String u2 = p2.toString();
        if (u1.compareTo(u2) > 0) {
            String temp = u1;
            u1 = u2;
            u2 = temp;
        }

        String query = "DELETE FROM tr_friends WHERE uuid1 = ? AND uuid2 = ?";
        try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setString(1, u1);
            ps.setString(2, u2);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            plugin.getLogger().error("Arkadaş silinirken hata oluştu!", e);
            return false;
        }
    }

    public boolean areFriends(UUID p1, UUID p2) {
        String u1 = p1.toString();
        String u2 = p2.toString();
        if (u1.compareTo(u2) > 0) {
            String temp = u1;
            u1 = u2;
            u2 = temp;
        }

        String query = "SELECT id FROM tr_friends WHERE uuid1 = ? AND uuid2 = ?";
        try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setString(1, u1);
            ps.setString(2, u2);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            plugin.getLogger().error("Arkadaşlık sorgulanırken hata oluştu!", e);
            return false;
        }
    }

    public List<UUID> getFriends(UUID p) {
        List<UUID> list = new ArrayList<>();
        String query = "SELECT uuid1, uuid2 FROM tr_friends WHERE uuid1 = ? OR uuid2 = ?";
        try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setString(1, p.toString());
            ps.setString(2, p.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String u1 = rs.getString("uuid1");
                    String u2 = rs.getString("uuid2");
                    if (p.toString().equals(u1)) {
                        list.add(UUID.fromString(u2));
                    } else {
                        list.add(UUID.fromString(u1));
                    }
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().error("Arkadaş listesi sorgulanırken hata oluştu!", e);
        }
        return list;
    }
}
