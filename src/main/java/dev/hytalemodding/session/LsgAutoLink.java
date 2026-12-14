package dev.hytalemodding.session;

import com.hypixel.hytale.server.core.universe.PlayerRef;
import dev.hytalemodding.LsgPlugin;
import dev.hytalemodding.api.LsgAppClient;
import dev.hytalemodding.models.LoginResponse;
import dev.hytalemodding.models.Player;
import dev.hytalemodding.util.LsgMessage;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Vínculo automático con LSG Client: si la app de escritorio está abierta y tiene una
 * sesión iniciada, el jugador queda vinculado en modo APP sin pasar por la pantalla de
 * login (al entrar al mundo y al usar la Estatua).
 * <p>
 * LSG Client tiene una sola sesión (la de quien usa ese PC), así que solo se vincula
 * automáticamente a un jugador a la vez: si otro jugador conectado ya está vinculado,
 * no se hace nada. En servidores con varios jugadores se puede apagar con
 * {@code AutoLinkLsgClient: false}.
 */
public final class LsgAutoLink {

    /** Jugadores con un intento en curso (evita pedir /whoami dos veces a la vez). */
    private static final Set<UUID> IN_FLIGHT = ConcurrentHashMap.newKeySet();
    /** Jugadores que cerraron sesión con /lsg logout: no se re-vinculan hasta que vuelvan a entrar. */
    private static final Set<UUID> OPTED_OUT = ConcurrentHashMap.newKeySet();

    private LsgAutoLink() {}

    /**
     * Intenta vincular a {@code playerRef} con la sesión de LSG Client.
     *
     * @return true si el jugador queda con sesión (nueva o ya existente); false si no se
     *         pudo (app cerrada, sin sesión, otro jugador vinculado, desactivado, etc.).
     *         Nunca termina con excepción.
     */
    public static CompletableFuture<Boolean> tryLink(PlayerRef playerRef) {
        if (playerRef == null) return CompletableFuture.completedFuture(false);
        UUID uuid = playerRef.getUuid();
        LsgSessionManager sessions = LsgSessionManager.getInstance();

        if (sessions.hasSession(uuid)) return CompletableFuture.completedFuture(true);
        if (OPTED_OUT.contains(uuid)) return CompletableFuture.completedFuture(false);
        if (LsgPlugin.getConfig() == null || !LsgPlugin.getConfig().get().isAutoLinkLsgClient()) {
            return CompletableFuture.completedFuture(false);
        }
        PlayerRef linked = sessions.findAppRewardTarget();
        if (linked != null && !uuid.equals(linked.getUuid())) return CompletableFuture.completedFuture(false);

        LsgAppClient appClient = LsgPlugin.getAppClient();
        if (appClient == null || !IN_FLIGHT.add(uuid)) return CompletableFuture.completedFuture(false);

        return appClient.isOnline()
                .thenCompose(online -> online
                        ? appClient.whoAmI().thenApply(player -> link(playerRef, player))
                        : CompletableFuture.completedFuture(false))
                .exceptionally(ex -> false) // app cerrada o sin sesión: el jugador usa el login normal
                .whenComplete((ok, ex) -> IN_FLIGHT.remove(uuid));
    }

    private static boolean link(PlayerRef playerRef, Player player) {
        LsgSessionManager sessions = LsgSessionManager.getInstance();
        UUID uuid = playerRef.getUuid();
        if (player == null) return false;
        // Mientras esperábamos a la app pudo iniciar sesión a mano o vincularse otro jugador.
        if (sessions.hasSession(uuid)) return true;
        PlayerRef linked = sessions.findAppRewardTarget();
        if (linked != null && !uuid.equals(linked.getUuid())) return false;

        sessions.setAppSession(playerRef, LoginResponse.forAppPlayer(player));
        String name = player.getName() != null ? player.getName() : "tu cuenta";
        playerRef.sendMessage(LsgMessage.format("§a[LSG] Vinculado automaticamente a LSG Client como " + name
                + ". Canjea con la Estatua de LifeSync o con §eF3§a."));
        return true;
    }

    /** Llamar en /lsg logout: el jugador eligió cerrar sesión, no lo re-vinculamos solos. */
    public static void optOut(UUID playerUuid) {
        if (playerUuid != null) OPTED_OUT.add(playerUuid);
    }

    /** Al volver a entrar al mundo se reactiva el vínculo automático. */
    public static void resetOptOut(UUID playerUuid) {
        if (playerUuid != null) OPTED_OUT.remove(playerUuid);
    }
}
