package com.agnes9s.trfriend.commands;

import com.agnes9s.trfriend.trFriend;
import com.agnes9s.trfriend.party.PartyManager.Party;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import net.kyori.adventure.text.Component;

import java.util.*;

public class PartiCommand implements SimpleCommand {

    private final trFriend plugin;

    public PartiCommand(trFriend plugin) {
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

    @Override
    public void execute(Invocation invocation) {
        if (!(invocation.source() instanceof Player)) {
            invocation.source().sendMessage(getMsg("general.only-players"));
            return;
        }

        Player player = (Player) invocation.source();
        String[] args = invocation.arguments();

        if (args.length == 0) {
            sendHelp(player);
            return;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "oluştur":
            case "create":
                handleCreate(player);
                break;
            case "davet":
            case "invite":
                handleInvite(player, args);
                break;
            case "kabul":
            case "accept":
                handleAccept(player, args);
                break;
            case "reddet":
            case "deny":
                handleReject(player, args);
                break;
            case "ayrıl":
            case "leave":
                handleLeave(player);
                break;
            case "dağıt":
            case "disband":
                handleDisband(player);
                break;
            case "kick":
            case "at":
                handleKick(player, args);
                break;
            case "devret":
            case "promote":
                handlePromote(player, args);
                break;
            case "topla":
            case "warp":
                handleWarp(player);
                break;
            case "liste":
            case "list":
                handleList(player);
                break;
            case "chat":
            case "c":
                handleChat(player, args);
                break;
            default:
                sendHelp(player);
                break;
        }
    }

    private void sendHelp(Player player) {
        player.sendMessage(getMsg("party.help-header"));
        player.sendMessage(getMsg("party.help-create"));
        player.sendMessage(getMsg("party.help-invite"));
        player.sendMessage(getMsg("party.help-accept"));
        player.sendMessage(getMsg("party.help-deny"));
        player.sendMessage(getMsg("party.help-leave"));
        player.sendMessage(getMsg("party.help-disband"));
        player.sendMessage(getMsg("party.help-kick"));
        player.sendMessage(getMsg("party.help-promote"));
        player.sendMessage(getMsg("party.help-warp"));
        player.sendMessage(getMsg("party.help-list"));
        player.sendMessage(getMsg("party.help-chat"));
        player.sendMessage(getMsg("party.help-footer"));
    }

    private void handleCreate(Player player) {
        Party party = plugin.getPartyManager().getParty(player.getUniqueId());
        if (party != null) {
            player.sendMessage(getMsg("party.already-in-party"));
            return;
        }

        plugin.getPartyManager().createParty(player.getUniqueId());
        player.sendMessage(getMsg("party.party-created"));
    }

    private void handleInvite(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(getMsg("party.invite-usage"));
            return;
        }

        Party party = plugin.getPartyManager().getParty(player.getUniqueId());
        if (party == null) {
            party = plugin.getPartyManager().createParty(player.getUniqueId());
            player.sendMessage(getMsg("party.auto-created"));
        }

        if (!party.getLeader().equals(player.getUniqueId())) {
            player.sendMessage(getMsg("party.not-leader"));
            return;
        }

        int maxMembers = plugin.getConfig().getInt("party.max-members", 4);
        if (party.getMembers().size() >= maxMembers) {
            player.sendMessage(getMsg("party.party-full", "%max%", maxMembers));
            return;
        }

        String targetName = args[1];
        if (player.getUsername().equalsIgnoreCase(targetName)) {
            player.sendMessage(getMsg("party.cannot-invite-self"));
            return;
        }

        Optional<Player> onlineTarget = plugin.getProxy().getPlayer(targetName);
        if (onlineTarget.isEmpty()) {
            player.sendMessage(getMsg("party.target-offline"));
            return;
        }

        Player target = onlineTarget.get();
        if (plugin.getPartyManager().getParty(target.getUniqueId()) != null) {
            player.sendMessage(getMsg("party.target-already-in-party"));
            return;
        }

        party.getInvites().put(target.getUniqueId(), System.currentTimeMillis());
        player.sendMessage(getMsg("party.invite-sent", "%target%", targetName));

        target.sendMessage(getMsg("party.invite-received", "%sender%", player.getUsername()));
    }

    private void handleAccept(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(getMsg("party.accept-usage"));
            return;
        }

        if (plugin.getPartyManager().getParty(player.getUniqueId()) != null) {
            player.sendMessage(getMsg("party.already-in-party-accept"));
            return;
        }

        String leaderName = args[1];
        Optional<Player> onlineLeader = plugin.getProxy().getPlayer(leaderName);
        if (onlineLeader.isEmpty()) {
            player.sendMessage(getMsg("party.leader-offline"));
            return;
        }

        Player leader = onlineLeader.get();
        Party party = plugin.getPartyManager().getParty(leader.getUniqueId());
        if (party == null || !party.getLeader().equals(leader.getUniqueId()) || !party.getInvites().containsKey(player.getUniqueId())) {
            player.sendMessage(getMsg("party.no-invite-found"));
            return;
        }

        long sentTime = party.getInvites().get(player.getUniqueId());
        if (System.currentTimeMillis() - sentTime > 60_000) {
            party.getInvites().remove(player.getUniqueId());
            player.sendMessage(getMsg("party.invite-expired"));
            return;
        }

        if (plugin.getPartyManager().joinParty(player.getUniqueId(), party)) {
            plugin.getPartyManager().broadcastToParty(party, getMsg("party.player-joined", "%name%", player.getUsername()));
        } else {
            player.sendMessage(getMsg("party.join-failed"));
        }
    }

    private void handleReject(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(getMsg("party.reject-usage"));
            return;
        }

        String leaderName = args[1];
        Optional<Player> onlineLeader = plugin.getProxy().getPlayer(leaderName);
        if (onlineLeader.isEmpty()) {
            player.sendMessage(getMsg("party.leader-offline"));
            return;
        }

        Player leader = onlineLeader.get();
        Party party = plugin.getPartyManager().getParty(leader.getUniqueId());
        if (party != null && party.getInvites().containsKey(player.getUniqueId())) {
            party.getInvites().remove(player.getUniqueId());
            player.sendMessage(getMsg("party.invite-rejected"));
            leader.sendMessage(getMsg("party.invite-rejected-notify", "%name%", player.getUsername()));
        } else {
            player.sendMessage(getMsg("party.no-invite-found"));
        }
    }

    private void handleLeave(Player player) {
        Party party = plugin.getPartyManager().getParty(player.getUniqueId());
        if (party == null) {
            player.sendMessage(getMsg("party.not-in-party"));
            return;
        }

        plugin.getPartyManager().broadcastToParty(party, getMsg("party.player-left", "%name%", player.getUsername()));
        plugin.getPartyManager().leaveParty(player.getUniqueId());
        player.sendMessage(getMsg("party.party-left"));
    }

    private void handleDisband(Player player) {
        Party party = plugin.getPartyManager().getParty(player.getUniqueId());
        if (party == null) {
            player.sendMessage(getMsg("party.not-in-party"));
            return;
        }

        if (!party.getLeader().equals(player.getUniqueId())) {
            player.sendMessage(getMsg("party.kick-not-allowed"));
            return;
        }

        plugin.getPartyManager().broadcastToParty(party, getMsg("party.party-disbanded"));
        plugin.getPartyManager().disbandParty(party);
    }

    private void handleKick(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(getMsg("party.kick-usage"));
            return;
        }

        Party party = plugin.getPartyManager().getParty(player.getUniqueId());
        if (party == null || !party.getLeader().equals(player.getUniqueId())) {
            player.sendMessage(getMsg("party.kick-not-allowed"));
            return;
        }

        String targetName = args[1];
        Optional<Player> onlineTarget = plugin.getProxy().getPlayer(targetName);
        UUID targetUuid = onlineTarget.map(Player::getUniqueId).orElseGet(() -> plugin.getDatabaseManager().getUUIDFromName(targetName));

        if (targetUuid == null || !party.getMembers().contains(targetUuid)) {
            player.sendMessage(getMsg("party.kick-not-member"));
            return;
        }

        if (targetUuid.equals(player.getUniqueId())) {
            player.sendMessage(getMsg("party.cannot-kick-self"));
            return;
        }

        plugin.getPartyManager().broadcastToParty(party, getMsg("party.player-kicked", "%name%", targetName));
        plugin.getPartyManager().leaveParty(targetUuid);
    }

    private void handlePromote(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(getMsg("party.promote-usage"));
            return;
        }

        Party party = plugin.getPartyManager().getParty(player.getUniqueId());
        if (party == null || !party.getLeader().equals(player.getUniqueId())) {
            player.sendMessage(getMsg("party.promote-not-allowed"));
            return;
        }

        String targetName = args[1];
        Optional<Player> onlineTarget = plugin.getProxy().getPlayer(targetName);
        if (onlineTarget.isEmpty() || !party.getMembers().contains(onlineTarget.get().getUniqueId())) {
            player.sendMessage(getMsg("party.promote-not-member"));
            return;
        }

        UUID targetUuid = onlineTarget.get().getUniqueId();
        party.setLeader(targetUuid);
        plugin.getPartyManager().broadcastToParty(party, getMsg("party.new-leader", "%name%", targetName));
    }

    private void handleWarp(Player player) {
        Party party = plugin.getPartyManager().getParty(player.getUniqueId());
        if (party == null || !party.getLeader().equals(player.getUniqueId())) {
            player.sendMessage(getMsg("party.warp-not-allowed"));
            return;
        }

        if (player.getCurrentServer().isEmpty()) {
            player.sendMessage(getMsg("party.not-connected"));
            return;
        }

        var leaderServer = player.getCurrentServer().get().getServer();
        String serverName = leaderServer.getServerInfo().getName();

        // Check if warp is allowed on the leader's current server
        List<String> allowedServers = plugin.getConfig().getStringList("party.warp-allowed-servers");
        if (allowedServers != null && !allowedServers.isEmpty()) {
            boolean allowed = false;
            for (String allowedServer : allowedServers) {
                if (allowedServer.equalsIgnoreCase(serverName)) {
                    allowed = true;
                    break;
                }
            }
            if (!allowed) {
                player.sendMessage(getMsg("party.warp-not-allowed-here"));
                return;
            }
        }

        plugin.getPartyManager().broadcastToParty(party, getMsg("party.warping-members", "%server%", serverName));

        for (UUID memberUuid : party.getMembers()) {
            if (memberUuid.equals(player.getUniqueId())) continue;

            plugin.getProxy().getPlayer(memberUuid).ifPresent(m -> {
                m.getCurrentServer().ifPresent(curr -> {
                    if (!curr.getServerInfo().getName().equals(serverName)) {
                        m.createConnectionRequest(leaderServer).fireAndForget();
                    }
                });
            });
        }
    }

    private void handleList(Player player) {
        Party party = plugin.getPartyManager().getParty(player.getUniqueId());
        if (party == null) {
            player.sendMessage(getMsg("party.not-in-party"));
            return;
        }

        player.sendMessage(getMsg("party.list-header"));
        for (UUID memberUuid : party.getMembers()) {
            String name = plugin.getDatabaseManager().getNameFromUUID(memberUuid);
            if (name == null) name = "Bilinmeyen Üye";

            boolean isLeader = party.getLeader().equals(memberUuid);
            String role = isLeader ? "Lider" : "Üye";

            player.sendMessage(getMsg("party.list-item", "%name%", name, "%role%", role));
        }
        player.sendMessage(getMsg("party.list-footer"));
    }

    private void handleChat(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(getMsg("party.chat-usage"));
            return;
        }

        Party party = plugin.getPartyManager().getParty(player.getUniqueId());
        if (party == null) {
            player.sendMessage(getMsg("party.not-in-party"));
            return;
        }

        // Reconstruct message
        StringBuilder msgBuilder = new StringBuilder();
        for (int i = 1; i < args.length; i++) {
            msgBuilder.append(args[i]).append(" ");
        }
        String message = msgBuilder.toString().trim();

        plugin.getPartyManager().broadcastToParty(party, getMsg("party.chat-format", "%sender%", player.getUsername(), "%message%", message));
    }

    @Override
    public List<String> suggest(Invocation invocation) {
        String[] args = invocation.arguments();
        List<String> list = new ArrayList<>();
        if (args.length == 0 || args.length == 1) {
            String search = args.length == 0 ? "" : args[0].toLowerCase();
            for (String sub : new String[]{"oluştur", "create", "davet", "invite", "kabul", "accept", "reddet", "deny", "ayrıl", "leave", "dağıt", "disband", "kick", "at", "devret", "promote", "topla", "warp", "liste", "list", "chat"}) {
                if (sub.startsWith(search)) list.add(sub);
            }
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase();
            if (sub.equals("davet") || sub.equals("invite") || sub.equals("kabul") || sub.equals("accept") || sub.equals("reddet") || sub.equals("deny") || sub.equals("kick") || sub.equals("at") || sub.equals("devret") || sub.equals("promote")) {
                String search = args[1].toLowerCase();
                for (Player p : plugin.getProxy().getAllPlayers()) {
                    if (p.getUsername().toLowerCase().startsWith(search)) {
                        list.add(p.getUsername());
                    }
                }
            }
        }
        return list;
    }
}
