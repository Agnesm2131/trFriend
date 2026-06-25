package com.agnes9s.trfriend.commands;

import com.agnes9s.trfriend.trFriend;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import net.kyori.adventure.text.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class ArkadasCommand implements SimpleCommand {

    private final trFriend plugin;

    public ArkadasCommand(trFriend plugin) {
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
            case "ekle":
                handleAdd(player, args);
                break;
            case "kabul":
                handleAccept(player, args);
                break;
            case "reddet":
                handleReject(player, args);
                break;
            case "iptal":
                handleCancel(player, args);
                break;
            case "sil":
                handleDelete(player, args);
                break;
            case "liste":
                handleList(player, args);
                break;
            case "istekler":
                handleRequests(player);
                break;
            case "tp":
            case "git":
                handleTeleport(player, args);
                break;
            case "mesaj":
                handleMessage(player, args);
                break;
            default:
                sendHelp(player);
                break;
        }
    }

    private void sendHelp(Player player) {
        player.sendMessage(getMsg("friend.help-header"));
        player.sendMessage(getMsg("friend.help-add"));
        player.sendMessage(getMsg("friend.help-accept"));
        player.sendMessage(getMsg("friend.help-reject"));
        player.sendMessage(getMsg("friend.help-cancel"));
        player.sendMessage(getMsg("friend.help-delete"));
        player.sendMessage(getMsg("friend.help-list"));
        player.sendMessage(getMsg("friend.help-requests"));
        player.sendMessage(getMsg("friend.help-tp"));
        player.sendMessage(getMsg("friend.help-msg"));
        player.sendMessage(getMsg("friend.help-footer"));
    }

    private void handleAdd(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(getMsg("friend.add-usage"));
            return;
        }

        String targetName = args[1];
        if (player.getUsername().equalsIgnoreCase(targetName)) {
            player.sendMessage(getMsg("friend.cannot-add-self"));
            return;
        }

        plugin.getProxy().getScheduler().buildTask(plugin, () -> {
            Optional<Player> onlineTarget = plugin.getProxy().getPlayer(targetName);
            UUID targetUuid = null;
            if (onlineTarget.isPresent()) {
                targetUuid = onlineTarget.get().getUniqueId();
                plugin.getDatabaseManager().updatePlayer(targetUuid, onlineTarget.get().getUsername());
            } else {
                targetUuid = plugin.getDatabaseManager().getUUIDFromName(targetName);
            }

            if (targetUuid == null) {
                player.sendMessage(getMsg("general.player-not-found"));
                return;
            }

            UUID finalTargetUuid = targetUuid;
            if (plugin.getDatabaseManager().areFriends(player.getUniqueId(), finalTargetUuid)) {
                player.sendMessage(getMsg("friend.already-friends"));
                return;
            }

            if (plugin.getDatabaseManager().hasFriendRequest(player.getUniqueId(), finalTargetUuid)) {
                player.sendMessage(getMsg("friend.already-requested"));
                return;
            }

            // If target already sent a request to player, accept it automatically
            if (plugin.getDatabaseManager().hasFriendRequest(finalTargetUuid, player.getUniqueId())) {
                plugin.getDatabaseManager().addFriend(player.getUniqueId(), finalTargetUuid);
                plugin.getDatabaseManager().removeFriendRequest(finalTargetUuid, player.getUniqueId());
                player.sendMessage(getMsg("friend.mutual-request", "%target%", targetName));
                onlineTarget.ifPresent(t -> t.sendMessage(getMsg("friend.now-friends", "%target%", player.getUsername())));
                return;
            }

            plugin.getDatabaseManager().addFriendRequest(player.getUniqueId(), finalTargetUuid);
            player.sendMessage(getMsg("friend.request-sent", "%target%", targetName));
            
            onlineTarget.ifPresent(t -> t.sendMessage(getMsg("friend.request-received", "%sender%", player.getUsername())));
        }).schedule();
    }

    private void handleAccept(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(getMsg("friend.accept-usage"));
            return;
        }

        String targetName = args[1];
        plugin.getProxy().getScheduler().buildTask(plugin, () -> {
            UUID targetUuid = plugin.getDatabaseManager().getUUIDFromName(targetName);
            if (targetUuid == null || !plugin.getDatabaseManager().hasFriendRequest(targetUuid, player.getUniqueId())) {
                player.sendMessage(getMsg("friend.no-request-found"));
                return;
            }

            plugin.getDatabaseManager().addFriend(player.getUniqueId(), targetUuid);
            plugin.getDatabaseManager().removeFriendRequest(targetUuid, player.getUniqueId());
            player.sendMessage(getMsg("friend.now-friends", "%target%", targetName));

            Optional<Player> onlineTarget = plugin.getProxy().getPlayer(targetUuid);
            onlineTarget.ifPresent(t -> t.sendMessage(getMsg("friend.request-accepted-notify", "%sender%", player.getUsername())));
        }).schedule();
    }

    private void handleReject(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(getMsg("friend.reject-usage"));
            return;
        }

        String targetName = args[1];
        plugin.getProxy().getScheduler().buildTask(plugin, () -> {
            UUID targetUuid = plugin.getDatabaseManager().getUUIDFromName(targetName);
            if (targetUuid == null || !plugin.getDatabaseManager().hasFriendRequest(targetUuid, player.getUniqueId())) {
                player.sendMessage(getMsg("friend.no-request-found"));
                return;
            }

            plugin.getDatabaseManager().removeFriendRequest(targetUuid, player.getUniqueId());
            player.sendMessage(getMsg("friend.request-rejected", "%target%", targetName));
        }).schedule();
    }

    private void handleCancel(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(getMsg("friend.cancel-usage"));
            return;
        }

        String targetName = args[1];
        plugin.getProxy().getScheduler().buildTask(plugin, () -> {
            UUID targetUuid = plugin.getDatabaseManager().getUUIDFromName(targetName);
            if (targetUuid == null || !plugin.getDatabaseManager().hasFriendRequest(player.getUniqueId(), targetUuid)) {
                player.sendMessage(getMsg("friend.no-sent-request-found"));
                return;
            }

            plugin.getDatabaseManager().removeFriendRequest(player.getUniqueId(), targetUuid);
            player.sendMessage(getMsg("friend.request-cancelled", "%target%", targetName));
        }).schedule();
    }

    private void handleDelete(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(getMsg("friend.delete-usage"));
            return;
        }

        String targetName = args[1];
        plugin.getProxy().getScheduler().buildTask(plugin, () -> {
            UUID targetUuid = plugin.getDatabaseManager().getUUIDFromName(targetName);
            if (targetUuid == null || !plugin.getDatabaseManager().areFriends(player.getUniqueId(), targetUuid)) {
                player.sendMessage(getMsg("friend.not-friends"));
                return;
            }

            plugin.getDatabaseManager().removeFriend(player.getUniqueId(), targetUuid);
            player.sendMessage(getMsg("friend.friend-deleted", "%target%", targetName));

            Optional<Player> onlineTarget = plugin.getProxy().getPlayer(targetUuid);
            onlineTarget.ifPresent(t -> t.sendMessage(getMsg("friend.friend-deleted-notify", "%sender%", player.getUsername())));
        }).schedule();
    }

    private void handleList(Player player, String[] args) {
        plugin.getProxy().getScheduler().buildTask(plugin, () -> {
            List<UUID> friends = plugin.getDatabaseManager().getFriends(player.getUniqueId());
            if (friends.isEmpty()) {
                player.sendMessage(getMsg("friend.list-empty"));
                return;
            }

            int page = 1;
            if (args.length >= 2) {
                try {
                    page = Integer.parseInt(args[1]);
                } catch (NumberFormatException ignored) {}
            }

            int perPage = 8;
            int totalPages = (int) Math.ceil((double) friends.size() / perPage);
            if (page < 1) page = 1;
            if (page > totalPages) page = totalPages;

            player.sendMessage(getMsg("friend.list-header", "%page%", page, "%total_pages%", totalPages));
            
            int startIdx = (page - 1) * perPage;
            int endIdx = Math.min(startIdx + perPage, friends.size());

            for (int i = startIdx; i < endIdx; i++) {
                UUID fUuid = friends.get(i);
                String name = plugin.getDatabaseManager().getNameFromUUID(fUuid);
                if (name == null) name = "Bilinmeyen Oyuncu";

                Optional<Player> onlineOpt = plugin.getProxy().getPlayer(fUuid);
                if (onlineOpt.isPresent()) {
                    Player onlineFriend = onlineOpt.get();
                    String server = onlineFriend.getCurrentServer()
                            .map(s -> s.getServerInfo().getName())
                            .orElse("Lobi");
                    player.sendMessage(getMsg("friend.list-online", "%name%", name, "%server%", server));
                } else {
                    player.sendMessage(getMsg("friend.list-offline", "%name%", name));
                }
            }
            player.sendMessage(getMsg("friend.list-footer"));
        }).schedule();
    }

    private void handleRequests(Player player) {
        plugin.getProxy().getScheduler().buildTask(plugin, () -> {
            List<UUID> requests = plugin.getDatabaseManager().getPendingRequests(player.getUniqueId());
            if (requests.isEmpty()) {
                player.sendMessage(getMsg("friend.requests-empty"));
                return;
            }

            player.sendMessage(getMsg("friend.requests-header"));
            for (UUID rUuid : requests) {
                String name = plugin.getDatabaseManager().getNameFromUUID(rUuid);
                if (name != null) {
                    player.sendMessage(getMsg("friend.requests-item", "%name%", name));
                }
            }
            player.sendMessage(getMsg("friend.requests-footer"));
        }).schedule();
    }

    private void handleTeleport(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(getMsg("friend.tp-usage"));
            return;
        }

        String targetName = args[1];
        plugin.getProxy().getScheduler().buildTask(plugin, () -> {
            UUID targetUuid = plugin.getDatabaseManager().getUUIDFromName(targetName);
            if (targetUuid == null || !plugin.getDatabaseManager().areFriends(player.getUniqueId(), targetUuid)) {
                player.sendMessage(getMsg("friend.not-friends"));
                return;
            }

            Optional<Player> onlineTarget = plugin.getProxy().getPlayer(targetUuid);
            if (onlineTarget.isEmpty()) {
                player.sendMessage(getMsg("friend.tp-offline"));
                return;
            }

            Player friend = onlineTarget.get();
            if (friend.getCurrentServer().isEmpty()) {
                player.sendMessage(getMsg("friend.tp-not-connected"));
                return;
            }

            RegisteredServer server = friend.getCurrentServer().get().getServer();
            player.sendMessage(getMsg("friend.tp-connecting", "%server%", server.getServerInfo().getName()));
            player.createConnectionRequest(server).fireAndForget();
        }).schedule();
    }

    private void handleMessage(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage(getMsg("friend.msg-usage"));
            return;
        }

        String targetName = args[1];
        
        // Reconstruct message
        StringBuilder msgBuilder = new StringBuilder();
        for (int i = 2; i < args.length; i++) {
            msgBuilder.append(args[i]).append(" ");
        }
        String message = msgBuilder.toString().trim();

        plugin.getProxy().getScheduler().buildTask(plugin, () -> {
            UUID targetUuid = plugin.getDatabaseManager().getUUIDFromName(targetName);
            if (targetUuid == null || !plugin.getDatabaseManager().areFriends(player.getUniqueId(), targetUuid)) {
                player.sendMessage(getMsg("friend.not-friends"));
                return;
            }

            Optional<Player> onlineTarget = plugin.getProxy().getPlayer(targetUuid);
            if (onlineTarget.isEmpty()) {
                player.sendMessage(getMsg("friend.tp-offline"));
                return;
            }

            Player friend = onlineTarget.get();
            player.sendMessage(getMsg("friend.msg-sent", "%target%", targetName, "%message%", message));
            friend.sendMessage(getMsg("friend.msg-received", "%sender%", player.getUsername(), "%message%", message));
        }).schedule();
    }

    @Override
    public List<String> suggest(Invocation invocation) {
        String[] args = invocation.arguments();
        List<String> list = new ArrayList<>();
        if (args.length == 0 || args.length == 1) {
            String search = args.length == 0 ? "" : args[0].toLowerCase();
            for (String sub : new String[]{"ekle", "kabul", "reddet", "iptal", "sil", "liste", "istekler", "git", "tp", "mesaj"}) {
                if (sub.startsWith(search)) list.add(sub);
            }
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase();
            if (sub.equals("ekle") || sub.equals("kabul") || sub.equals("reddet") || sub.equals("iptal") || sub.equals("sil") || sub.equals("git") || sub.equals("tp") || sub.equals("mesaj")) {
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
