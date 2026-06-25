package com.agnes9s.trfriend.party;

import com.agnes9s.trfriend.trFriend;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class PartyManager {

    public static class Party {
        private UUID leader;
        private final List<UUID> members = new ArrayList<>();
        private final Map<UUID, Long> invites = new ConcurrentHashMap<>();

        public Party(UUID leader) {
            this.leader = leader;
            this.members.add(leader);
        }

        public UUID getLeader() {
            return leader;
        }

        public void setLeader(UUID leader) {
            this.leader = leader;
        }

        public List<UUID> getMembers() {
            return members;
        }

        public Map<UUID, Long> getInvites() {
            return invites;
        }
    }

    private final trFriend plugin;
    private final Map<UUID, Party> playerParties = new ConcurrentHashMap<>();
    private final List<Party> activeParties = new ArrayList<>();

    public PartyManager(trFriend plugin) {
        this.plugin = plugin;
    }

    public synchronized Party createParty(UUID leader) {
        if (playerParties.containsKey(leader)) {
            return null;
        }
        Party party = new Party(leader);
        playerParties.put(leader, party);
        activeParties.add(party);
        
        if (plugin.getRedisManager() != null && plugin.getRedisManager().isConnected()) {
            plugin.getRedisManager().setPartyLeaderPersistent(leader.toString(), leader.toString());
        }
        
        return party;
    }

    public Party getParty(UUID uuid) {
        return playerParties.get(uuid);
    }

    public synchronized void disbandParty(Party party) {
        for (UUID member : party.getMembers()) {
            playerParties.remove(member);
            if (plugin.getRedisManager() != null && plugin.getRedisManager().isConnected()) {
                plugin.getRedisManager().removePartyLeader(member.toString());
            }
        }
        activeParties.remove(party);
    }

    public synchronized boolean joinParty(UUID player, Party party) {
        int maxMembers = plugin.getConfig().getInt("party.max-members", 4);
        if (party.getMembers().size() >= maxMembers) {
            return false;
        }
        if (playerParties.containsKey(player)) {
            return false;
        }
        party.getMembers().add(player);
        party.getInvites().remove(player);
        playerParties.put(player, party);

        if (plugin.getRedisManager() != null && plugin.getRedisManager().isConnected()) {
            plugin.getRedisManager().setPartyLeaderPersistent(player.toString(), party.getLeader().toString());
        }

        return true;
    }

    public synchronized void leaveParty(UUID player) {
        Party party = playerParties.get(player);
        if (party == null) return;

        party.getMembers().remove(player);
        playerParties.remove(player);

        if (plugin.getRedisManager() != null && plugin.getRedisManager().isConnected()) {
            plugin.getRedisManager().removePartyLeader(player.toString());
        }

        if (party.getMembers().isEmpty()) {
            disbandParty(party);
        } else if (party.getLeader().equals(player)) {
            UUID newLeader = party.getMembers().get(0);
            party.setLeader(newLeader);
            
            if (plugin.getRedisManager() != null && plugin.getRedisManager().isConnected()) {
                for (UUID m : party.getMembers()) {
                    plugin.getRedisManager().setPartyLeaderPersistent(m.toString(), newLeader.toString());
                }
            }

            broadcastToParty(party, Component.text("Parti lideri ayrıldı. Yeni lider: " + plugin.getDatabaseManager().getNameFromUUID(newLeader), NamedTextColor.YELLOW));
        }
    }

    public void broadcastToParty(Party party, Component message) {
        for (UUID uuid : party.getMembers()) {
            plugin.getProxy().getPlayer(uuid).ifPresent(p -> p.sendMessage(message));
        }
    }
}
