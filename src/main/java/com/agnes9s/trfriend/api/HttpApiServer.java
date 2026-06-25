package com.agnes9s.trfriend.api;

import com.agnes9s.trfriend.trFriend;
import com.agnes9s.trfriend.party.PartyManager.Party;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class HttpApiServer {

    private final trFriend plugin;
    private HttpServer server;
    private final Gson gson = new Gson();

    public HttpApiServer(trFriend plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (!plugin.getConfig().getBoolean("api.enabled", true)) {
            return;
        }

        int port = plugin.getConfig().getInt("api.port", 8080);
        try {
            server = HttpServer.create(new InetSocketAddress(port), 0);
            server.createContext("/api/auth", new AuthHandler());
            server.createContext("/api/friends", new FriendsHandler());
            server.createContext("/api/party", new PartyHandler());
            server.createContext("/api/friend/request", new FriendRequestHandler());
            
            server.setExecutor(null); // default executor
            server.start();
            plugin.getLogger().info("HTTP API Sunucusu " + port + " portunda başlatıldı.");
        } catch (IOException e) {
            plugin.getLogger().error("HTTP API Sunucusu başlatılamadı!", e);
        }
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private void sendResponse(HttpExchange exchange, int statusCode, String response) throws IOException {
        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private String readRequestBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private String getJwtFromHeader(HttpExchange exchange) {
        String authHeader = exchange.getRequestHeaders().getFirst("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7);
        }
        return null;
    }

    private String authenticate(HttpExchange exchange) throws IOException {
        String token = getJwtFromHeader(exchange);
        if (token == null) {
            sendResponse(exchange, 401, "{\"error\":\"Unauthorized - Authorization header missing\"}");
            return null;
        }

        String secret = plugin.getConfig().getString("api.jwt-secret", "super-secret");
        String uuid = JwtProvider.validateToken(token, secret);
        if (uuid == null) {
            sendResponse(exchange, 401, "{\"error\":\"Unauthorized - Invalid or expired token\"}");
            return null;
        }
        return uuid;
    }

    // =========================================================
    //  Handlers
    // =========================================================

    private class AuthHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
                sendResponse(exchange, 405, "{\"error\":\"Method Not Allowed\"}");
                return;
            }

            try {
                String body = readRequestBody(exchange);
                JsonObject json = JsonParser.parseString(body).getAsJsonObject();

                String secret = json.get("secret").getAsString();
                String username = json.get("username").getAsString();

                String configuredSecret = plugin.getConfig().getString("api.jwt-secret", "super-secret");

                if (!configuredSecret.equals(secret)) {
                    sendResponse(exchange, 403, "{\"error\":\"Forbidden - Invalid secret key\"}");
                    return;
                }

                UUID uuid = plugin.getDatabaseManager().getUUIDFromName(username);
                if (uuid == null) {
                    sendResponse(exchange, 404, "{\"error\":\"Player not found in database\"}");
                    return;
                }

                // Generate token valid for 24 hours
                String token = JwtProvider.generateToken(uuid.toString(), username, configuredSecret, 86400000L);
                JsonObject resp = new JsonObject();
                resp.addProperty("token", token);

                sendResponse(exchange, 200, gson.toJson(resp));
            } catch (Exception e) {
                sendResponse(exchange, 400, "{\"error\":\"Bad Request\"}");
            }
        }
    }

    private class FriendsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
                sendResponse(exchange, 405, "{\"error\":\"Method Not Allowed\"}");
                return;
            }

            String authUuid = authenticate(exchange);
            if (authUuid == null) return;

            try {
                UUID uuid = UUID.fromString(authUuid);
                List<UUID> friends = plugin.getDatabaseManager().getFriends(uuid);

                JsonArray array = new JsonArray();
                for (UUID fUuid : friends) {
                    String name = plugin.getDatabaseManager().getNameFromUUID(fUuid);
                    if (name == null) continue;

                    JsonObject friendObj = new JsonObject();
                    friendObj.addProperty("uuid", fUuid.toString());
                    friendObj.addProperty("username", name);

                    Optional<com.velocitypowered.api.proxy.Player> onlineFriend = plugin.getProxy().getPlayer(fUuid);
                    if (onlineFriend.isPresent()) {
                        friendObj.addProperty("online", true);
                        String server = onlineFriend.get().getCurrentServer()
                                .map(s -> s.getServerInfo().getName())
                                .orElse("Lobi");
                        friendObj.addProperty("server", server);
                    } else {
                        friendObj.addProperty("online", false);
                        friendObj.addProperty("server", "offline");
                    }
                    array.add(friendObj);
                }

                sendResponse(exchange, 200, gson.toJson(array));
            } catch (Exception e) {
                sendResponse(exchange, 500, "{\"error\":\"Internal Server Error\"}");
            }
        }
    }

    private class PartyHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
                sendResponse(exchange, 405, "{\"error\":\"Method Not Allowed\"}");
                return;
            }

            String authUuid = authenticate(exchange);
            if (authUuid == null) return;

            try {
                UUID uuid = UUID.fromString(authUuid);
                Party party = plugin.getPartyManager().getParty(uuid);

                JsonObject resp = new JsonObject();
                if (party == null) {
                    resp.addProperty("inParty", false);
                } else {
                    resp.addProperty("inParty", true);
                    resp.addProperty("leader", plugin.getDatabaseManager().getNameFromUUID(party.getLeader()));

                    JsonArray membersArray = new JsonArray();
                    for (UUID mUuid : party.getMembers()) {
                        String name = plugin.getDatabaseManager().getNameFromUUID(mUuid);
                        if (name != null) {
                            membersArray.add(name);
                        }
                    }
                    resp.add("members", membersArray);
                }

                sendResponse(exchange, 200, gson.toJson(resp));
            } catch (Exception e) {
                sendResponse(exchange, 500, "{\"error\":\"Internal Server Error\"}");
            }
        }
    }

    private class FriendRequestHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
                sendResponse(exchange, 405, "{\"error\":\"Method Not Allowed\"}");
                return;
            }

            String authUuid = authenticate(exchange);
            if (authUuid == null) return;

            try {
                String body = readRequestBody(exchange);
                JsonObject json = JsonParser.parseString(body).getAsJsonObject();

                String receiverName = json.get("receiver").getAsString();
                UUID sender = UUID.fromString(authUuid);

                UUID receiver = plugin.getDatabaseManager().getUUIDFromName(receiverName);
                if (receiver == null) {
                    sendResponse(exchange, 404, "{\"error\":\"Receiver player not found\"}");
                    return;
                }

                if (sender.equals(receiver)) {
                    sendResponse(exchange, 400, "{\"error\":\"Cannot send friend request to yourself\"}");
                    return;
                }

                if (plugin.getDatabaseManager().areFriends(sender, receiver)) {
                    sendResponse(exchange, 400, "{\"error\":\"Already friends\"}");
                    return;
                }

                plugin.getDatabaseManager().addFriendRequest(sender, receiver);

                // Live notification if online
                plugin.getProxy().getPlayer(receiver).ifPresent(p -> p.sendMessage(Component.text(
                        plugin.getDatabaseManager().getNameFromUUID(sender) + " size arkadaşlık isteği gönderdi!",
                        NamedTextColor.GOLD
                )));

                sendResponse(exchange, 200, "{\"success\":true}");
            } catch (Exception e) {
                sendResponse(exchange, 400, "{\"error\":\"Bad Request\"}");
            }
        }
    }
}
