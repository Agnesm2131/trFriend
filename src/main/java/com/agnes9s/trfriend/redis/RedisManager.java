package com.agnes9s.trfriend.redis;

import com.agnes9s.trfriend.trFriend;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;

public class RedisManager {

    private final trFriend plugin;
    private JedisPool pool;

    public RedisManager(trFriend plugin) {
        this.plugin = plugin;
    }

    public void init() {
        try {
            String host = plugin.getConfig().getString("redis.host", "localhost");
            int port = plugin.getConfig().getInt("redis.port", 6379);
            String password = plugin.getConfig().getString("redis.password", "");
            int timeout = plugin.getConfig().getInt("redis.timeout", 2000);

            JedisPoolConfig config = new JedisPoolConfig();
            config.setMaxTotal(8);
            config.setMaxIdle(8);
            config.setMinIdle(2);

            if (password != null && !password.isEmpty()) {
                pool = new JedisPool(config, host, port, timeout, password);
            } else {
                pool = new JedisPool(config, host, port, timeout);
            }
            plugin.getLogger().info("Redis bağlantısı başarıyla kuruldu.");
        } catch (Exception e) {
            plugin.getLogger().error("Redis bağlantısı kurulurken hata oluştu!", e);
        }
    }

    public void close() {
        if (pool != null && !pool.isClosed()) {
            pool.close();
        }
    }

    public boolean isConnected() {
        return pool != null && !pool.isClosed();
    }

    public boolean isGameServer(String serverId) {
        if (!isConnected()) return false;
        try (Jedis jedis = pool.getResource()) {
            // Check if key bw:server:{serverId}:info exists (which nwBedwars multi-server sets)
            return jedis.exists("bw:server:" + serverId + ":info");
        } catch (Exception e) {
            return false;
        }
    }

    public String getTransferTarget(String uuidStr) {
        if (!isConnected()) return null;
        try (Jedis jedis = pool.getResource()) {
            return jedis.get("bw:transfer:" + uuidStr);
        } catch (Exception e) {
            return null;
        }
    }

    public void setTransferTarget(String uuidStr, String arenaName) {
        if (!isConnected()) return;
        try (Jedis jedis = pool.getResource()) {
            jedis.setex("bw:transfer:" + uuidStr, 60, arenaName);
        } catch (Exception e) {
            plugin.getLogger().error("Redis transfer hedefi yazılırken hata oluştu!", e);
        }
    }

    public void setPartyLeader(String memberUuid, String leaderUuid) {
        if (!isConnected()) return;
        try (Jedis poolJedis = pool.getResource()) {
            poolJedis.setex("bw:party-leader:" + memberUuid, 60, leaderUuid);
        } catch (Exception e) {
            plugin.getLogger().error("Redis party leader mapping yazılırken hata!", e);
        }
    }

    public void setPartyLeaderPersistent(String memberUuid, String leaderUuid) {
        if (!isConnected()) return;
        try (Jedis poolJedis = pool.getResource()) {
            poolJedis.set("bw:party-leader:" + memberUuid, leaderUuid);
        } catch (Exception e) {
            plugin.getLogger().error("Redis party leader mapping yazılırken hata!", e);
        }
    }

    public void removePartyLeader(String memberUuid) {
        if (!isConnected()) return;
        try (Jedis poolJedis = pool.getResource()) {
            poolJedis.del("bw:party-leader:" + memberUuid);
        } catch (Exception e) {
            plugin.getLogger().error("Redis party leader mapping silinirken hata!", e);
        }
    }
}
