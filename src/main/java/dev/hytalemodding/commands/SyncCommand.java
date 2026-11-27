package dev.hytalemodding.commands;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractAsyncCommand;
import com.hypixel.hytale.server.core.permissions.HytalePermissions;
import dev.hytalemodding.LsgPlugin;
import dev.hytalemodding.api.LsgAppClient;
import dev.hytalemodding.rewards.LsgRewardCatalog;
import dev.hytalemodding.util.LsgMessage;

import javax.annotation.Nonnull;
import java.util.concurrent.CompletableFuture;

/**
 * /lsg sync — Registra las recompensas del catálogo como mecánicas del videojuego en
 * LifeSync-Games (vía LSG Client), para que aparezcan en el panel F3 de la app.
 * Si el videojuego no existe en el core, lo crea con el ejecutable HytaleClient.exe.
 * Usa la sesión abierta en LSG Client (roles admin, researcher o developer).
 */
public class SyncCommand extends AbstractAsyncCommand {

    /** Ejecutable con el que el overlay F3 de LSG Client reconoce la ventana del juego. */
    private static final String HYTALE_EXECUTABLE = "HytaleClient.exe";

    private final LsgAppClient appClient;

    public SyncCommand(LsgAppClient appClient) {
        super("sync", "Registra las recompensas del mod como mecanicas canjeables en LSG Client");
        this.appClient = appClient;
        requirePermission(HytalePermissions.fromCommand("Adventurer"));
    }

    @Override
    protected CompletableFuture<Void> executeAsync(@Nonnull CommandContext context) {
        String gameName = LsgPlugin.getConfig().get().getAppVideogameName();
        context.sendMessage(LsgMessage.format("§e[LSG] Registrando recompensas en LSG Client (" + appClient.getBaseUrl() + ")..."));

        return appClient.whoAmI()
                .thenCompose(player -> appClient.ensureVideogame(gameName, HYTALE_EXECUTABLE,
                        player.getName() != null ? player.getName() : "LifeSync-Games"))
                .thenCompose(game -> {
                    context.sendMessage(LsgMessage.format(game.created()
                            ? "§a[LSG] Videojuego '" + gameName + "' registrado en LifeSync-Games (ID " + game.id() + ", " + HYTALE_EXECUTABLE + ")."
                            : "§7Videojuego '" + gameName + "' encontrado (ID " + game.id() + ")."));
                    return appClient.syncMechanics(game.id(), LsgRewardCatalog.REWARDS);
                })
                .thenAccept(result -> report(context, result))
                .exceptionally(ex -> {
                    Throwable cause = ex;
                    while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
                    String msg = cause.getMessage();
                    if (msg == null || msg.isBlank() || cause instanceof java.net.ConnectException) {
                        msg = "No se pudo conectar con LSG Client. ¿Esta abierta la app?";
                    } else if (cause instanceof LsgAppClient.NoAppSessionException) {
                        msg = "Inicia sesion en LSG Client (rol admin, researcher o developer) y vuelve a intentarlo.";
                    } else if (msg.contains("Core backend is unavailable")) {
                        // La app traduce cualquier HTTP 5xx del core a este mensaje.
                        msg = "El core de LifeSync-Games respondio con un error interno al consultar los videojuegos. "
                                + "Revisa sus logs (con Docker: docker logs lsg_core_api).";
                    }
                    context.sendMessage(LsgMessage.format("§c[LSG] " + LsgMessage.stripColor(msg)));
                    return null;
                });
    }

    private static void report(CommandContext context, JsonObject result) {
        context.sendMessage(LsgMessage.format("§6========== [ Mecanicas en LSG Client ] =========="));
        if (result != null && result.has("results")) {
            for (JsonElement e : result.getAsJsonArray("results")) {
                JsonObject item = e.getAsJsonObject();
                String name = item.has("name") ? item.get("name").getAsString() : "?";
                String status = item.has("status") ? item.get("status").getAsString() : "?";
                switch (status) {
                    case "created" -> context.sendMessage(LsgMessage.format("§a+ " + name + " §7(creada)"));
                    case "existing" -> context.sendMessage(LsgMessage.format("§b= " + name + " §7(ya existia)"));
                    default -> context.sendMessage(LsgMessage.format("§c! " + name + ": "
                            + (item.has("detail") ? item.get("detail").getAsString() : status)));
                }
            }
        }
        context.sendMessage(LsgMessage.format("§7Abre el panel con §eF3§7 en el juego para ver y canjear las recompensas."));
        context.sendMessage(LsgMessage.format("§6==============================================="));
    }
}
