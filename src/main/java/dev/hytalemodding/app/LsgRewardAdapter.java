package dev.hytalemodding.app;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import dev.hytalemodding.profile.LsgProfileStore;
import dev.hytalemodding.rewards.LsgReward;
import dev.hytalemodding.rewards.LsgRewardCatalog;
import dev.hytalemodding.rewards.LsgRewardDelivery;
import dev.hytalemodding.session.LsgSessionManager;
import dev.hytalemodding.util.LsgMessage;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Adaptador de videojuego para LSG Client ("Game adapter" del contrato
 * /contracts/game-adapter/openapi.json de la app).
 *
 * La app descuenta los puntos en LifeSync-Games y luego avisa al juego:
 *   GET  /health  -> {"status":"ok","game_ready":bool}
 *   POST /reward  {"reward_id":N} -> {"ok":true}
 * Solo escucha en loopback: la app y el juego corren en el mismo equipo.
 */
public final class LsgRewardAdapter {

    /** Tiempo máximo para confirmar que el item quedó en el inventario. */
    private static final long APPLY_TIMEOUT_SECONDS = 5;
    private static final int MAX_BODY_BYTES = 4096;

    private final Gson gson = new Gson();
    private final List<HttpServer> servers = new ArrayList<>();
    private ExecutorService executor;

    /**
     * Abre el puerto en 127.0.0.1 y, si existe, también en ::1 (la app llama a
     * "localhost", que en Windows puede resolver a cualquiera de los dos).
     */
    public synchronized void start(int port) throws IOException {
        if (!servers.isEmpty()) return;
        executor = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "LSG-RewardAdapter");
            t.setDaemon(true);
            return t;
        });

        servers.add(bind(InetAddress.getByName("127.0.0.1"), port));
        try {
            InetAddress v6 = InetAddress.getByName("::1");
            if (v6 instanceof Inet6Address) servers.add(bind(v6, port));
        } catch (IOException e) {
            System.out.println("[LSG Adapter] IPv6 loopback no disponible, solo se escucha en 127.0.0.1: " + e.getMessage());
        }
        System.out.println("[LSG Adapter] Escuchando canjes de LSG Client en http://localhost:" + port);
    }

    private HttpServer bind(InetAddress address, int port) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(address, port), 0);
        server.createContext("/health", this::handleHealth);
        server.createContext("/reward", this::handleReward);
        server.setExecutor(executor);
        server.start();
        return server;
    }

    public synchronized void stop() {
        for (HttpServer server : servers) server.stop(0);
        servers.clear();
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    public synchronized boolean isRunning() {
        return !servers.isEmpty();
    }

    // =====================================================================
    // Handlers
    // =====================================================================

    private void handleHealth(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                send(exchange, 405, error("method_not_allowed", "Use GET."));
                return;
            }
            JsonObject body = new JsonObject();
            body.addProperty("status", "ok");
            body.addProperty("game_ready", LsgSessionManager.getInstance().findAppRewardTarget() != null);
            send(exchange, 200, body);
        }
    }

    private void handleReward(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                send(exchange, 405, error("method_not_allowed", "Use POST."));
                return;
            }

            String raw = readBody(exchange.getRequestBody());
            if (raw == null || raw.isBlank()) {
                send(exchange, 400, error("Empty body", null));
                return;
            }
            JsonObject json;
            try {
                json = gson.fromJson(raw, JsonObject.class);
            } catch (Exception e) {
                json = null;
            }
            if (json == null) {
                send(exchange, 400, error("Invalid JSON", null));
                return;
            }
            Integer rewardId = positiveInt(json.get("reward_id"));
            if (rewardId == null) {
                send(exchange, 400, error("'reward_id' must be a positive integer", null));
                return;
            }

            LsgReward reward = LsgRewardCatalog.byRewardId(rewardId);
            if (reward == null) {
                JsonObject body = error("unknown_reward", "Reward is not supported.");
                body.addProperty("ok", false);
                send(exchange, 422, body);
                return;
            }

            PlayerRef target = LsgSessionManager.getInstance().findAppRewardTarget();
            if (target == null) {
                send(exchange, 503, error("game_not_ready", "No Hytale player is linked to LSG Client."));
                return;
            }

            try {
                LsgRewardDelivery.giveItem(target, reward.itemId()).get(APPLY_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (TimeoutException e) {
                send(exchange, 504, error("application_timeout", "Could not confirm reward result."));
                return;
            } catch (Exception e) {
                System.err.println("[LSG Adapter] No se pudo entregar " + reward.itemId() + ": " + e.getMessage());
                send(exchange, 503, error("game_not_ready", "The game is not ready to apply rewards."));
                return;
            }

            LsgProfileStore.get(target.getUuid()).addRedemption(reward.itemId(), reward.name(), reward.cost());
            LsgProfileStore.save(target.getUuid());
            target.sendMessage(LsgMessage.format("§a[LSG] ¡Canje desde LSG Client! Recibiste 1x " + reward.name() + "."));
            System.out.println("[LSG Adapter] reward_id=" + rewardId + " entregado a " + target.getUsername());

            JsonObject ok = new JsonObject();
            ok.addProperty("ok", true);
            send(exchange, 200, ok);
        }
    }

    // =====================================================================
    // Utilidades
    // =====================================================================

    private static Integer positiveInt(JsonElement e) {
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) return null;
        double d = e.getAsDouble();
        if (d < 1 || d != Math.floor(d) || d > Integer.MAX_VALUE) return null;
        return (int) d;
    }

    private static String readBody(InputStream in) throws IOException {
        byte[] bytes = in.readNBytes(MAX_BODY_BYTES + 1);
        if (bytes.length > MAX_BODY_BYTES) return null;
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static JsonObject error(String error, String summary) {
        JsonObject body = new JsonObject();
        body.addProperty("error", error);
        if (summary != null) body.addProperty("summary", summary);
        return body;
    }

    private static void send(HttpExchange exchange, int status, JsonObject body) throws IOException {
        byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
