package dev.hytalemodding.api;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.hytalemodding.LsgPlugin;
import dev.hytalemodding.config.LsgConfig;
import dev.hytalemodding.models.LoginResponse;
import dev.hytalemodding.rewards.LsgReward;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

public class LsgApiClient {

    private final HttpClient httpClient;
    private final Gson gson;
    private String authBaseUrl;
    private String coreApiBaseUrl;

    public LsgApiClient() {
        this(LsgConfig.DEFAULT_AUTH_URL, LsgConfig.DEFAULT_CORE_API_URL);
        if (LsgPlugin.getConfig() != null && LsgPlugin.getConfig().get() != null) {
            this.authBaseUrl = sanitizeUrl(LsgPlugin.getConfig().get().getAuthUrl());
            this.coreApiBaseUrl = sanitizeUrl(LsgPlugin.getConfig().get().getCoreApiUrl());
        }
    }

    public LsgApiClient(String authBaseUrl, String coreApiBaseUrl) {
        this.authBaseUrl = sanitizeUrl(authBaseUrl);
        this.coreApiBaseUrl = sanitizeUrl(coreApiBaseUrl);
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(6))
                .build();
        this.gson = new Gson();
    }

    private String sanitizeUrl(String url) {
        if (url == null || url.isBlank()) return "";
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    public String getAuthBaseUrl() {
        return authBaseUrl;
    }

    public String getCoreApiBaseUrl() {
        return coreApiBaseUrl;
    }

    /**
     * Petición autenticada. Con LSG Client el token es null: la API local usa la
     * sesión abierta en la app e ignora la cabecera Authorization.
     */
    private HttpRequest.Builder authorized(String url, String accessToken) {
        HttpRequest.Builder builder = HttpRequest.newBuilder().uri(URI.create(url));
        if (accessToken != null && !accessToken.isBlank()) {
            builder.header("Authorization", "Bearer " + accessToken);
        }
        return builder;
    }

    public CompletableFuture<LoginResponse> login(String username, String password) {
        String authUrl = getAuthBaseUrl() + "/login";

        String formData = "grant_type=password" +
                "&username=" + URLEncoder.encode(username, StandardCharsets.UTF_8) +
                "&password=" + URLEncoder.encode(password, StandardCharsets.UTF_8);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(authUrl))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(8))
                .POST(HttpRequest.BodyPublishers.ofString(formData))
                .build();

        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    // No se registra el cuerpo: contiene el access_token del jugador.
                    if (response.statusCode() == 200) {
                        return gson.fromJson(response.body(), LoginResponse.class);
                    } else {
                        String errorMsg = extractErrorMessage(response.body(), response.statusCode());
                        System.err.println("[LSG ApiClient] Login rechazado (HTTP " + response.statusCode() + "): " + errorMsg);
                        throw new RuntimeException(errorMsg);
                    }
                });
    }

    public CompletableFuture<String> checkAuthHealth() {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(getAuthBaseUrl() + "/health"))
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();

        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() == 200) {
                        return "OK (" + response.body() + ")";
                    } else {
                        return "Error HTTP " + response.statusCode();
                    }
                });
    }

    public CompletableFuture<String> checkCoreHealth() {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(getCoreApiBaseUrl() + "/health"))
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();

        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() == 200) {
                        return "OK (" + response.body() + ")";
                    } else {
                        return "Error HTTP " + response.statusCode();
                    }
                });
    }

    public CompletableFuture<String> getPlayerCoreProfile(String accessToken, int playerId) {
        HttpRequest request = authorized(getCoreApiBaseUrl() + "/players/" + playerId, accessToken)
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(6))
                .GET()
                .build();

        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() == 200) {
                        return response.body();
                    } else {
                        throw new RuntimeException("Error consultando perfil del jugador: HTTP " + response.statusCode());
                    }
                });
    }

    public CompletableFuture<java.util.List<dev.hytalemodding.models.PlayerAttributePoints>> getPlayerAttributePoints(String accessToken, int playerId) {
        String url = getCoreApiBaseUrl() + "/players/" + playerId + "/attributes/points";
        HttpRequest request = authorized(url, accessToken)
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(6))
                .GET()
                .build();

        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() == 200) {
                        java.lang.reflect.Type listType = new com.google.gson.reflect.TypeToken<java.util.List<dev.hytalemodding.models.PlayerAttributePoints>>(){}.getType();
                        return gson.fromJson(response.body(), listType);
                    } else {
                        String errorMsg = extractErrorMessage(response.body(), response.statusCode());
                        throw new RuntimeException("Error consultando puntos de atributos: " + errorMsg);
                    }
                });
    }

    /**
     * Canjea {@code reward} con los puntos de su dimensión usando el mismo endpoint que
     * LSG Client ({@code POST /videogames/{id}/players/{pid}/redeem}), permitido para el
     * rol player. Resuelve primero el juego {@code videogameName} y la mecánica cuyo
     * {@code options.reward_id} coincide; si no existe, falla SIN descontar puntos.
     */
    public CompletableFuture<Boolean> redeemReward(String accessToken, int playerId, LsgReward reward, String videogameName) {
        return findVideogameId(accessToken, videogameName).thenCompose(gameId -> {
            if (gameId == null) {
                throw new RuntimeException("El juego '" + videogameName + "' aun no esta registrado en LifeSync-Games.");
            }
            return findMechanicId(accessToken, gameId, reward.rewardId()).thenCompose(mmvId -> {
                if (mmvId == null) {
                    throw new RuntimeException("Esta recompensa aun no esta habilitada en LifeSync-Games. No se descontaron puntos.");
                }
                JsonObject json = new JsonObject();
                json.addProperty("modifiable_mechanic_videogame_id", mmvId);
                json.addProperty("attribute_id", reward.dimension().getAttributeId());
                json.addProperty("amount", reward.cost());
                JsonObject metadata = new JsonObject();
                metadata.addProperty("source", "hytale_mod");
                metadata.addProperty("reward_id", reward.rewardId());
                metadata.addProperty("item_id", reward.itemId());
                json.add("metadata", metadata);

                HttpRequest request = authorized(getCoreApiBaseUrl() + "/videogames/" + gameId
                        + "/players/" + playerId + "/redeem", accessToken)
                        .header("Content-Type", "application/json")
                        .header("Accept", "application/json")
                        .timeout(Duration.ofSeconds(8))
                        .POST(HttpRequest.BodyPublishers.ofString(json.toString()))
                        .build();
                return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                        .thenApply(response -> {
                            if (response.statusCode() == 200 || response.statusCode() == 201) return true;
                            throw new RuntimeException(extractErrorMessage(response.body(), response.statusCode()));
                        });
            });
        });
    }

    /** ID del videojuego cuyo nombre coincide con {@code name} (exacto o parcial, sin mayúsculas), o null. */
    public CompletableFuture<Integer> findVideogameId(String accessToken, String name) {
        // refresh=true: la API local de LSG Client puede tener en caché juegos de otro ambiente.
        HttpRequest request = authorized(getCoreApiBaseUrl() + "/videogames?refresh=true", accessToken)
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(8))
                .GET()
                .build();
        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() != 200) {
                        throw new RuntimeException(extractErrorMessage(response.body(), response.statusCode()));
                    }
                    String wanted = name.toLowerCase();
                    Integer partial = null;
                    for (JsonElement e : gson.fromJson(response.body(), JsonArray.class)) {
                        JsonObject game = e.getAsJsonObject();
                        if (!game.has("name") || game.get("name").isJsonNull()) continue;
                        String gameName = game.get("name").getAsString().toLowerCase();
                        int id = game.get("id_videogame").getAsInt();
                        if (gameName.equals(wanted)) return id;
                        if (partial == null && gameName.contains(wanted)) partial = id;
                    }
                    return partial;
                });
    }

    /** ID del vínculo mecánica-juego (mmv) cuyo {@code options.reward_id} es {@code rewardId}, o null. */
    public CompletableFuture<Integer> findMechanicId(String accessToken, int gameId, int rewardId) {
        HttpRequest request = authorized(getCoreApiBaseUrl() + "/videogames/" + gameId + "/mechanics", accessToken)
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(8))
                .GET()
                .build();
        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() != 200) {
                        throw new RuntimeException(extractErrorMessage(response.body(), response.statusCode()));
                    }
                    for (JsonElement e : gson.fromJson(response.body(), JsonArray.class)) {
                        JsonObject mmv = e.getAsJsonObject();
                        JsonElement options = mmv.get("options");
                        if (options == null || !options.isJsonObject()) continue;
                        JsonElement rid = options.getAsJsonObject().get("reward_id");
                        if (rid == null || !rid.isJsonPrimitive()) continue;
                        try {
                            if (rid.getAsInt() == rewardId) {
                                return mmv.get("id_modifiable_mechanic_videogame").getAsInt();
                            }
                        } catch (NumberFormatException ignored) {}
                    }
                    return null;
                });
    }

    private String extractErrorMessage(String body, int statusCode) {
        try {
            JsonObject json = gson.fromJson(body, JsonObject.class);
            if (json != null && json.has("detail")) {
                com.google.gson.JsonElement detailElement = json.get("detail");
                if (detailElement.isJsonPrimitive()) {
                    return detailElement.getAsString();
                } else if (detailElement.isJsonArray() && !detailElement.getAsJsonArray().isEmpty()) {
                    com.google.gson.JsonElement first = detailElement.getAsJsonArray().get(0);
                    if (first.isJsonObject() && first.getAsJsonObject().has("msg")) {
                        return first.getAsJsonObject().get("msg").getAsString();
                    }
                    return detailElement.toString();
                } else if (detailElement.isJsonObject() && detailElement.getAsJsonObject().has("message")) {
                    // p. ej. 400 INSUFFICIENT_POINTS de /redeem
                    return detailElement.getAsJsonObject().get("message").getAsString();
                }
            }
        } catch (Exception ignored) {}
        if (statusCode == 401) return "Fallo de autenticacion: inicia sesion de nuevo.";
        if (statusCode == 403) return "Tu cuenta no tiene permisos para esta accion.";
        return "Error de LifeSync-Games (HTTP " + statusCode + ")";
    }
}