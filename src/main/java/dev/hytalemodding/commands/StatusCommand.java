package dev.hytalemodding.commands;

import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractAsyncCommand;
import com.hypixel.hytale.server.core.permissions.HytalePermissions;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import dev.hytalemodding.LsgPlugin;
import dev.hytalemodding.api.LsgApiClient;
import dev.hytalemodding.api.LsgAppClient;
import dev.hytalemodding.models.LoginResponse;
import dev.hytalemodding.session.LsgConnectionMode;
import dev.hytalemodding.session.LsgSessionManager;

import javax.annotation.Nonnull;
import java.util.concurrent.CompletableFuture;

public class StatusCommand extends AbstractAsyncCommand {

    private final LsgApiClient apiClient;
    private final LsgAppClient appClient;

    public StatusCommand() {
        this(new LsgApiClient(), LsgPlugin.getAppClient());
    }

    public StatusCommand(LsgApiClient apiClient, LsgAppClient appClient) {
        super("status", "Verifica el estado de conexión con los servicios de LifeSync-Games");
        this.apiClient = apiClient;
        this.appClient = appClient;
        requirePermission(HytalePermissions.fromCommand("Adventurer"));
    }

    @Override
    protected CompletableFuture<Void> executeAsync(@Nonnull CommandContext context) {
        context.sendMessage(dev.hytalemodding.util.LsgMessage.format("§e[LSG] Verificando conexión con servicios locales de LifeSync-Games..."));

        CompletableFuture<String> authFuture = apiClient.checkAuthHealth()
                .exceptionally(e -> "Desconectado (" + e.getMessage() + ")");

        CompletableFuture<String> coreFuture = apiClient.checkCoreHealth()
                .exceptionally(e -> "Desconectado (" + e.getMessage() + ")");

        CompletableFuture<Boolean> appFuture = appClient != null
                ? appClient.isOnline()
                : CompletableFuture.completedFuture(false);

        return CompletableFuture.allOf(authFuture, coreFuture, appFuture).thenAccept(v -> {
            String authStatus = authFuture.join();
            String coreStatus = coreFuture.join();
            boolean appOnline = appFuture.join();

            context.sendMessage(dev.hytalemodding.util.LsgMessage.format("§6========== [ Estado de Servicios LSG ] =========="));
            context.sendMessage(dev.hytalemodding.util.LsgMessage.format("§bLSG Auth (" + apiClient.getAuthBaseUrl() + "): " +
                    (authStatus.startsWith("OK") ? "§a" + authStatus : "§c" + authStatus)));
            context.sendMessage(dev.hytalemodding.util.LsgMessage.format("§bLSG Core API (" + apiClient.getCoreApiBaseUrl() + "): " +
                    (coreStatus.startsWith("OK") ? "§a" + coreStatus : "§c" + coreStatus)));
            context.sendMessage(dev.hytalemodding.util.LsgMessage.format("§bLSG Client (" + (appClient != null ? appClient.getBaseUrl() : "-") + "): " +
                    (appOnline ? "§aAbierto" : "§cNo encontrado")));
            context.sendMessage(dev.hytalemodding.util.LsgMessage.format("§bReceptor de canjes F3 (localhost:7878): " +
                    (LsgPlugin.isRewardAdapterRunning() ? "§aActivo" : "§cInactivo")));

            if (context.isPlayer()) {
                PlayerRef playerRef = context.senderAs(PlayerRef.class);
                if (playerRef != null) {
                    LoginResponse session = LsgSessionManager.getInstance().getSession(playerRef.getUuid());
                    if (session != null && session.getPlayer() != null) {
                        boolean viaApp = LsgSessionManager.getInstance().getMode(playerRef.getUuid()) == LsgConnectionMode.APP;
                        context.sendMessage(dev.hytalemodding.util.LsgMessage.format("§aSesión activa: " + session.getPlayer().getName() + " (" + session.getPlayer().getEmail() + ")"
                                + (viaApp ? " §7- via LSG Client (canjea con F3)" : " §7- interfaz del mod")));
                        if (session.getPlayer().getRoles() != null) {
                            context.sendMessage(dev.hytalemodding.util.LsgMessage.format("§7Roles: " + String.join(", ", session.getPlayer().getRoles())));
                        }
                    } else {
                        context.sendMessage(dev.hytalemodding.util.LsgMessage.format("§7No has iniciado sesión. Usa §e/lsg login§7 para conectarte."));
                    }
                }
            }
            context.sendMessage(dev.hytalemodding.util.LsgMessage.format("§6==============================================="));
        });
    }
}