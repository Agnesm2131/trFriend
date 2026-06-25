package com.agnes9s.trfriend.api;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public class JwtProvider {

    private static String base64UrlEncode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static byte[] base64UrlDecode(String str) {
        return Base64.getUrlDecoder().decode(str);
    }

    private static byte[] hmacSha256(String data, String key) throws Exception {
        Mac sha256_HMAC = Mac.getInstance("HmacSHA256");
        SecretKeySpec secret_key = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        sha256_HMAC.init(secret_key);
        return sha256_HMAC.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }

    public static String generateToken(String uuid, String username, String secretKey, long ttlMs) {
        try {
            // Header
            JsonObject header = new JsonObject();
            header.addProperty("alg", "HS256");
            header.addProperty("typ", "JWT");
            String encodedHeader = base64UrlEncode(header.toString().getBytes(StandardCharsets.UTF_8));

            // Payload
            JsonObject payload = new JsonObject();
            payload.addProperty("sub", uuid);
            payload.addProperty("username", username);
            payload.addProperty("exp", System.currentTimeMillis() + ttlMs);
            String encodedPayload = base64UrlEncode(payload.toString().getBytes(StandardCharsets.UTF_8));

            // Signature
            String headerPayload = encodedHeader + "." + encodedPayload;
            byte[] signature = hmacSha256(headerPayload, secretKey);
            String encodedSignature = base64UrlEncode(signature);

            return headerPayload + "." + encodedSignature;
        } catch (Exception e) {
            return null;
        }
    }

    public static String validateToken(String token, String secretKey) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                return null;
            }

            String encodedHeader = parts[0];
            String encodedPayload = parts[1];
            String encodedSignature = parts[2];

            // Verify signature
            String headerPayload = encodedHeader + "." + encodedPayload;
            byte[] calculatedSignature = hmacSha256(headerPayload, secretKey);
            String calculatedSignatureEncoded = base64UrlEncode(calculatedSignature);

            if (!calculatedSignatureEncoded.equals(encodedSignature)) {
                return null;
            }

            // Verify expiry
            String payloadJson = new String(base64UrlDecode(encodedPayload), StandardCharsets.UTF_8);
            JsonObject payload = JsonParser.parseString(payloadJson).getAsJsonObject();
            
            long exp = payload.get("exp").getAsLong();
            if (System.currentTimeMillis() > exp) {
                return null; // Expired
            }

            return payload.get("sub").getAsString(); // Returns player UUID
        } catch (Exception e) {
            return null;
        }
    }
}
