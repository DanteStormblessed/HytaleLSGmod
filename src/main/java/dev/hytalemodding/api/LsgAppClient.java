package dev.hytalemodding.api;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.hytalemodding.models.LoginResponse;
import dev.hytalemodding.models.Player;
import dev.hytalemodding.rewards.LsgReward;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Cliente de la API local de LSG Client (por defecto http://localhost:3333), que agrupa
 * auth y core. La app guarda una única sesión: las rutas protegidas responden con el
 * jugador que inició sesión en la app (sin enviar token), y POST /login reemplaza esa sesión.
 */
public class LsgAppClient {

    /** La app no tiene sesión iniciada (HTTP 401 en rutas protegidas). */
    public static class NoAppSessionException extends RuntimeException {
        public NoAppSessionException(String message) {
            super(message);
        }
    }

    private final HttpClient httpClient;
    private final Gson gson = new Gson();
    private final String baseUrl;

    public LsgAppClient(String baseUrl) {
        this.baseUrl = baseUrl == null ? "" : (baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl);
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(3))
                .build();
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    /** true si la app está abierta y responde en su puerto local. */
    public CompletableFuture<Boolean> isOnline() {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/health"))
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(3))
                .GET()
                .build();
        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> response.statusCode() == 200)
                .exceptionally(ex -> false);
    }

    /** Jugador con sesión activa en la app. Falla con {@link NoAppSessionException} si no hay sesión. */
    public CompletableFuture<Player> whoAmI() {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/whoami"))
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(6))
                .GET()
                .build();
        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() == 200) {
                        return gson.fromJson(response.body(), Player.class);
                    }
                    if (response.statusCode() == 401) {
                        throw new NoAppSessionException("LSG Client no tiene una sesion iniciada.");
                    }
                    throw new RuntimeException(extractError(response.body(), response.statusCode()));
                });
    }

    /** Inicia sesión en la app (también queda iniciada en LSG Client). */
    public CompletableFuture<LoginResponse> login(String username, String password) {
        JsonObject body = new JsonObject();
        body.addProperty("username", username);
        body.addProperty("password", password);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/login"))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(10))
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() == 200) {
                        return gson.fromJson(response.body(), LoginResponse.class);
                    }
                    if (response.statusCode() == 401) {
                        throw new RuntimeException("Usuario o contrasena incorrectos.");
                    }
                    throw new RuntimeException(extractError(response.body(), response.statusCode()));
                });
    }

    /**
     * ID del videojuego cuyo nombre contiene {@code name} (sin distinguir mayúsculas), o null.
     * Pide la lista fresca al core (refresh=true): la caché local de la app puede traer
     * juegos de otro ambiente (API remota vs Docker) con IDs que este core no conoce.
     */
    public CompletableFuture<Integer> findVideogameId(String name) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/videogames?refresh=true"))
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(8))
                .GET()
                .build();
        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() == 401) {
                        throw new NoAppSessionException("LSG Client no tiene una sesion iniciada.");
                    }
                    if (response.statusCode() != 200) {
                        throw new RuntimeException(extractError(response.body(), response.statusCode()));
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

    /**
     * Devuelve el ID del videojuego {@code name}, creándolo en LifeSync-Games (con el
     * ejecutable que usa el overlay F3 para detectar el juego) si aún no existe.
     * Crear juegos está permitido para los roles admin, researcher y developer.
     */
    public CompletableFuture<VideogameRef> ensureVideogame(String name, String executable, String developer) {
        return findVideogameId(name).thenCompose(id -> {
            if (id != null) return CompletableFuture.completedFuture(new VideogameRef(id, false));
            return createVideogame(name, executable, developer)
                    .thenApply(newId -> new VideogameRef(newId, true))
                    // 409: lo creó alguien más entre medio; volvemos a buscarlo.
                    .exceptionallyCompose(ex -> findVideogameId(name).thenApply(found -> {
                        if (found == null) throw new RuntimeException(rootMessage(ex));
                        return new VideogameRef(found, false);
                    }));
        });
    }

    /** Videojuego resuelto por {@link #ensureVideogame}; {@code created} indica si se acaba de registrar. */
    public record VideogameRef(int id, boolean created) {}

    private CompletableFuture<Integer> createVideogame(String name, String executable, String developer) {
        JsonObject body = new JsonObject();
        body.addProperty("name", name);
        body.addProperty("genre", "Sandbox / RPG");
        body.addProperty("description", "Mod LifeSync-Games para Hytale: canjea recompensas con tus puntos de LSG.");
        body.addProperty("engine", "Hytale Server Plugin (Java)");
        body.addProperty("developer", developer);
        body.addProperty("publisher", "none");
        body.addProperty("executable", executable);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/videogames"))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(10))
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() == 201 || response.statusCode() == 200) {
                        return gson.fromJson(response.body(), JsonObject.class).get("id_videogame").getAsInt();
                    }
                    if (response.statusCode() == 401) {
                        throw new NoAppSessionException("LSG Client no tiene una sesion iniciada.");
                    }
                    if (response.statusCode() == 403) {
                        throw new RuntimeException("Tu cuenta no tiene permisos para registrar videojuegos (roles: admin, researcher o developer).");
                    }
                    throw new RuntimeException(extractError(response.body(), response.statusCode()));
                });
    }

    private static String rootMessage(Throwable ex) {
        Throwable cause = ex;
        while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
        return cause.getMessage();
    }

    /**
     * Registra (o reutiliza) una mecánica por recompensa en el videojuego. Las opciones
     * {reward_id, attribute_id, cost_amount} son las que LSG Client lee para mostrar el
     * botón "Redeem" y para avisar al adaptador del mod. Devuelve la respuesta 207 de la API.
     */
    public CompletableFuture<JsonObject> syncMechanics(int videogameId, List<LsgReward> rewards) {
        JsonArray mechanics = new JsonArray();
        for (LsgReward r : rewards) {
            JsonObject options = new JsonObject();
            options.addProperty("reward_id", r.rewardId());
            options.addProperty("attribute_id", r.dimension().getAttributeId());
            options.addProperty("cost_amount", r.cost());
            options.addProperty("item_id", r.itemId());

            JsonObject mechanic = new JsonObject();
            mechanic.addProperty("name", r.name());
            mechanic.addProperty("description", r.shortDescription()
                    + " (" + r.cost() + " pts " + r.dimension().getDisplayName() + ")");
            mechanic.addProperty("type", r.mechanicType());
            mechanic.add("options", options);
            mechanics.add(mechanic);
        }
        JsonObject body = new JsonObject();
        body.add("mechanics", mechanics);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/videogames/" + videogameId + "/mechanics/bulk"))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() == 207 || response.statusCode() == 200) {
                        return gson.fromJson(response.body(), JsonObject.class);
                    }
                    if (response.statusCode() == 401) {
                        throw new NoAppSessionException("LSG Client no tiene una sesion iniciada.");
                    }
                    if (response.statusCode() == 403) {
                        throw new RuntimeException("Tu cuenta no tiene permisos para registrar mecanicas (roles: admin, researcher o developer).");
                    }
                    if (response.statusCode() == 404) {
                        throw new RuntimeException("El videojuego " + videogameId + " no existe en el core al que esta conectado LSG Client.");
                    }
                    throw new RuntimeException(extractError(response.body(), response.statusCode()));
                });
    }

    /** Mensaje legible de un error de la API local ({error, summary}) o de LSG (detail). */
    private String extractError(String body, int statusCode) {
        try {
            JsonObject json = gson.fromJson(body, JsonObject.class);
            if (json != null) {
                if (json.has("summary") && json.get("summary").isJsonPrimitive()) return json.get("summary").getAsString();
                if (json.has("detail") && json.get("detail").isJsonPrimitive()) return json.get("detail").getAsString();
                if (json.has("error") && json.get("error").isJsonPrimitive()) return json.get("error").getAsString();
            }
        } catch (Exception ignored) {}
        return "LSG Client respondio HTTP " + statusCode;
    }
}
