package dev.pirateskin;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

final class MinecraftSkins {
    private static final String PROFILES = "https://api.mojang.com/users/profiles/minecraft/";
    private static final String SESSION_PROFILES = "https://sessionserver.mojang.com/session/minecraft/profile/";
    private static final URI ACCOUNT_SKINS = URI.create("https://api.minecraftservices.com/minecraft/profile/skins");
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private static final Pattern UNDASHED_UUID = Pattern.compile("^([a-fA-F0-9]{8})([a-fA-F0-9]{4})([a-fA-F0-9]{4})([a-fA-F0-9]{4})([a-fA-F0-9]{12})$");
    private static final Pattern TEXTURE_URL = Pattern.compile("https?://textures\\.minecraft\\.net/texture/[a-fA-F0-9]{32,64}");

    private MinecraftSkins() {
    }

    static CompletableFuture<Skin> find(String name) {
        return getJson(PROFILES + name).thenCompose(profile -> {
            String id = profile.get("id").getAsString();
            UUID uuid = UUID.fromString(UNDASHED_UUID.matcher(id).replaceFirst("$1-$2-$3-$4-$5"));
            return getJson(SESSION_PROFILES + uuid.toString().replace("-", "") + "?unsigned=false")
                .thenApply(details -> parseSkin(uuid, details));
        });
    }

    static CompletableFuture<Void> publish(Skin skin, String accessToken) {
        HttpRequest download = request(skin.url()).GET().build();
        return HTTP.sendAsync(download, HttpResponse.BodyHandlers.ofByteArray()).thenCompose(response -> {
            if (response.statusCode() != 200) {
                throw new SkinException("error.download_http", response.statusCode());
            }
            String boundary = UUID.randomUUID().toString();
            String header = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"variant\"\r\n\r\n"
                + skin.variant() + "\r\n--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\n"
                + "Content-Type: image/png\r\n\r\n";
            var body = HttpRequest.BodyPublishers.concat(
                HttpRequest.BodyPublishers.ofString(header),
                HttpRequest.BodyPublishers.ofByteArray(response.body()),
                HttpRequest.BodyPublishers.ofString("\r\n--" + boundary + "--\r\n")
            );
            HttpRequest upload = request(ACCOUNT_SKINS)
                .header("Authorization", "Bearer " + accessToken)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(body)
                .build();
            return HTTP.sendAsync(upload, HttpResponse.BodyHandlers.discarding()).thenAccept(result -> {
                int status = result.statusCode();
                if (status == 401 || status == 403) {
                    throw new SkinException("error.sign_in");
                }
                if (status < 200 || status >= 300) {
                    throw new SkinException("error.upload_http", status);
                }
            });
        });
    }

    private static CompletableFuture<JsonObject> getJson(String url) {
        return HTTP.sendAsync(request(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofString())
            .thenApply(response -> {
                int status = response.statusCode();
                if (status == 404 || status == 204) {
                    throw new SkinException("error.profile_not_found");
                }
                if (status != 200) {
                    throw new SkinException("error.service_http", status);
                }
                return JsonParser.parseString(response.body()).getAsJsonObject();
            });
    }

    private static Skin parseSkin(UUID uuid, JsonObject details) {
        for (var entry : details.getAsJsonArray("properties")) {
            JsonObject property = entry.getAsJsonObject();
            if (!"textures".equals(property.get("name").getAsString())) {
                continue;
            }
            String value = property.get("value").getAsString();
            String signature = property.has("signature") ? property.get("signature").getAsString() : null;
            String json = new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
            JsonObject texture = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN");
            if (texture == null) {
                break;
            }
            String url = texture.get("url").getAsString();
            if (!TEXTURE_URL.matcher(url).matches()) {
                throw new SkinException("error.texture_url");
            }
            JsonObject metadata = texture.getAsJsonObject("metadata");
            String variant = metadata != null && metadata.has("model") && "slim".equals(metadata.get("model").getAsString())
                ? "slim" : "classic";
            URI httpsUrl = URI.create("https" + url.substring(url.indexOf(':')));
            return new Skin(uuid, details.get("name").getAsString(), value, signature, httpsUrl, variant);
        }
        throw new SkinException("error.no_custom_skin");
    }

    private static HttpRequest.Builder request(URI uri) {
        return HttpRequest.newBuilder(uri).timeout(TIMEOUT);
    }

    record Skin(UUID id, String name, String textureProperty, String signature, URI url, String variant) {
    }

    static final class SkinException extends RuntimeException {
        private final Object[] arguments;

        SkinException(String translationKey, Object... arguments) {
            super(translationKey);
            this.arguments = arguments;
        }

        String translationKey() {
            return getMessage();
        }

        Object[] arguments() {
            return arguments;
        }
    }
}
