package com.agnes9s.trfriend.commands;

import com.agnes9s.trfriend.trFriend;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.Map;

public class NavigationCommand implements SimpleCommand {

    private final trFriend plugin;
    private final String cmdName;

    public NavigationCommand(trFriend plugin, String cmdName) {
        this.plugin = plugin;
        this.cmdName = cmdName;
    }

    private Component getMsg(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text.replace("&", "§"));
    }

    @Override
    public void execute(Invocation invocation) {
        if (!(invocation.source() instanceof Player)) {
            invocation.source().sendMessage(getMsg("&cBu komut sadece oyuncular tarafından kullanılabilir."));
            return;
        }

        Player player = (Player) invocation.source();
        Map<String, Object> navSection = plugin.getConfig().getSection("navigation-commands");
        if (navSection == null || !navSection.containsKey(cmdName)) {
            player.sendMessage(getMsg("&cBu yönlendirme komutu aktif değil."));
            return;
        }

        Object cmdConfigObj = navSection.get(cmdName);
        if (!(cmdConfigObj instanceof Map)) {
            player.sendMessage(getMsg("&cKomut yapılandırması hatalı."));
            return;
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> cmdConfig = (Map<String, Object>) cmdConfigObj;

        String target = cmdConfig.getOrDefault("target", "lobi").toString();
        boolean onlyFromArenas = Boolean.parseBoolean(cmdConfig.getOrDefault("only-from-arenas", "false").toString());
        String arenaTarget = cmdConfig.getOrDefault("arena-target", "bedwarslobby").toString();
        String fallbackTarget = cmdConfig.getOrDefault("fallback-target", "lobi").toString();

        player.getCurrentServer().ifPresentOrElse(currentServer -> {
            String currentServerName = currentServer.getServerInfo().getName();
            String destinationServerName = target;

            if (onlyFromArenas) {
                boolean isArena = false;
                if (plugin.getRedisManager() != null && plugin.getRedisManager().isConnected()) {
                    isArena = plugin.getRedisManager().isGameServer(currentServerName);
                } else {
                    isArena = currentServerName.toLowerCase().startsWith("solo-") ||
                              currentServerName.toLowerCase().startsWith("2v2-") ||
                              currentServerName.toLowerCase().startsWith("3v3-") ||
                              currentServerName.toLowerCase().startsWith("4v4-");
                }

                if (isArena) {
                    destinationServerName = arenaTarget;
                } else {
                    destinationServerName = fallbackTarget;
                }
            }

            if (currentServerName.equalsIgnoreCase(destinationServerName)) {
                player.sendMessage(getMsg("&cZaten bu sunucudasınız!"));
                return;
            }

            String finalDest = destinationServerName;
            plugin.getProxy().getServer(finalDest).ifPresentOrElse(targetServer -> {
                player.sendMessage(getMsg("&aSunucuya bağlanılıyor: &6" + finalDest));
                player.createConnectionRequest(targetServer).connect().thenAccept(result -> {
                    if (!result.isSuccessful()) {
                        player.sendMessage(getMsg("&cBağlantı başarısız oldu! Hedef sunucu çevrimdışı olabilir."));
                    }
                });
            }, () -> player.sendMessage(getMsg("&cHedef sunucu bulunamadı: &e" + finalDest)));

        }, () -> player.sendMessage(getMsg("&cSunucu bağlantınız bulunamadı.")));
    }
}
