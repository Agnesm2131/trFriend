package com.agnes9s.trfriend.listeners;

import com.agnes9s.trfriend.trFriend;
import com.agnes9s.trfriend.party.PartyManager.Party;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.connection.PostLoginEvent;
import com.velocitypowered.api.event.player.ServerPreConnectEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import net.kyori.adventure.text.Component;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class trFriendListener {

    private static final MinecraftChannelIdentifier TRANSFER_CHANNEL =
            MinecraftChannelIdentifier.create("nwbedwars", "transfer");

    private final trFriend plugin;
    private final Set<UUID> bypassPreConnect = ConcurrentHashMap.newKeySet();

    public trFriendListener(trFriend plugin) {
        this.plugin = plugin;
    }

    private Component getMsg(String path, Object... replacements) {
        String msg = plugin.getMessage(path);
        for (int i = 0; i < replacements.length; i += 2) {
            if (i + 1 < replacements.length) {
                msg = msg.replace(replacements[i].toString(), replacements[i+1].toString());
            }
        }
        return net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(msg);
    }

    @Subscribe
    public void onPlayerLogin(PostLoginEvent event) {
        Player player = event.getPlayer();
        plugin.getProxy().getScheduler().buildTask(plugin, () -> {
            plugin.getDatabaseManager().updatePlayer(player.getUniqueId(), player.getUsername());
        }).schedule();
    }

    @Subscribe
    public void onPlayerDisconnect(DisconnectEvent event) {
        Player player = event.getPlayer();
        plugin.getPartyManager().leaveParty(player.getUniqueId());
        bypassPreConnect.remove(player.getUniqueId());
    }

    @Subscribe
    public void onServerPreConnect(ServerPreConnectEvent event) {
        Player player = event.getPlayer();
        if (event.getResult().getServer().isEmpty()) {
            return;
        }

        RegisteredServer targetServer = event.getResult().getServer().get();
        String serverName = targetServer.getServerInfo().getName();

        // If player is in the bypass set (being warped by leader), allow it
        if (bypassPreConnect.contains(player.getUniqueId())) {
            bypassPreConnect.remove(player.getUniqueId());
            return;
        }

        Party party = plugin.getPartyManager().getParty(player.getUniqueId());
        if (party == null) {
            return;
        }

        // If player is in a party and NOT the leader, block direct joins to game servers
        if (!party.getLeader().equals(player.getUniqueId())) {
            boolean isGameServer = false;
            if (plugin.getRedisManager() != null && plugin.getRedisManager().isConnected()) {
                isGameServer = plugin.getRedisManager().isGameServer(serverName);
            } else {
                isGameServer = serverName.toLowerCase().startsWith("solo-") ||
                               serverName.toLowerCase().startsWith("2v2-") ||
                               serverName.toLowerCase().startsWith("3v3-") ||
                               serverName.toLowerCase().startsWith("4v4-");
            }

            if (isGameServer) {
                event.setResult(ServerPreConnectEvent.ServerResult.denied());
                player.sendMessage(getMsg("party.only-leader-can-join"));
            }
        }
    }

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (!event.getIdentifier().equals(TRANSFER_CHANNEL)) {
            return;
        }

        try {
            com.google.common.io.ByteArrayDataInput in = com.google.common.io.ByteStreams.newDataInput(event.getData());
            String action = in.readUTF(); // "TRANSFER"
            if (!"TRANSFER".equals(action)) return;

            String targetServerName = in.readUTF();
            String uuidStr = in.readUTF();
            String arenaName = in.readUTF();

            UUID leaderUuid = UUID.fromString(uuidStr);
            Party party = plugin.getPartyManager().getParty(leaderUuid);
            if (party == null || !party.getLeader().equals(leaderUuid)) {
                return;
            }

            // Get target server instance on proxy
            plugin.getProxy().getServer(targetServerName).ifPresent(targetServer -> {
                plugin.getPartyManager().broadcastToParty(party, getMsg("party.leader-joined-game", "%server%", targetServerName));

                // Write party leader mapping to Redis for all party members
                if (plugin.getRedisManager() != null && plugin.getRedisManager().isConnected()) {
                    for (UUID memberUuid : party.getMembers()) {
                        plugin.getRedisManager().setPartyLeader(memberUuid.toString(), leaderUuid.toString());
                    }
                }

                // Warp members to the same server and same arena
                for (UUID memberUuid : party.getMembers()) {
                    if (memberUuid.equals(leaderUuid)) continue;

                    plugin.getProxy().getPlayer(memberUuid).ifPresent(member -> {
                        member.getCurrentServer().ifPresent(curr -> {
                            if (!curr.getServerInfo().getName().equals(targetServerName)) {
                                // Set target arena for member in Redis so Spigot puts them in the same arena
                                if (plugin.getRedisManager() != null && plugin.getRedisManager().isConnected()) {
                                    plugin.getRedisManager().setTransferTarget(member.getUniqueId().toString(), arenaName);
                                }

                                // Bypass pre-connect block
                                bypassPreConnect.add(member.getUniqueId());

                                member.createConnectionRequest(targetServer).connect().thenAccept(result -> {
                                    if (!result.isSuccessful()) {
                                        bypassPreConnect.remove(member.getUniqueId());
                                        member.sendMessage(getMsg("friend.tp-failed", "%server%", targetServerName));
                                    }
                                });
                            }
                        });
                    });
                }
            });
        } catch (Exception e) {
            plugin.getLogger().error("Party transfer plugin message işlenirken hata oluştu!", e);
        }
    }
}
