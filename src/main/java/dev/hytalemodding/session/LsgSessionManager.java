package dev.hytalemodding.session;

import com.hypixel.hytale.server.core.universe.PlayerRef;
import dev.hytalemodding.models.LoginResponse;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class LsgSessionManager {

    private static final LsgSessionManager INSTANCE = new LsgSessionManager();

    private final Map<UUID, LoginResponse> activeSessions = new ConcurrentHashMap<>();
    private final Map<UUID, LsgConnectionMode> modes = new ConcurrentHashMap<>();
    /** Jugadores vinculados a LSG Client, con el instante del vínculo (el más reciente recibe los canjes). */
    private final Map<UUID, AppLink> appLinks = new ConcurrentHashMap<>();

    private record AppLink(PlayerRef playerRef, long linkedAt) {}

    private LsgSessionManager() {}

    public static LsgSessionManager getInstance() {
        return INSTANCE;
    }

    public void setSession(UUID playerUuid, LoginResponse session) {
        if (playerUuid != null && session != null) {
            activeSessions.put(playerUuid, session);
            modes.put(playerUuid, LsgConnectionMode.MOD);
            appLinks.remove(playerUuid);
        }
    }

    /** Guarda una sesión obtenida a través de LSG Client y registra al jugador como destino de sus canjes. */
    public void setAppSession(PlayerRef playerRef, LoginResponse session) {
        if (playerRef == null || session == null) return;
        UUID uuid = playerRef.getUuid();
        activeSessions.put(uuid, session);
        modes.put(uuid, LsgConnectionMode.APP);
        appLinks.put(uuid, new AppLink(playerRef, System.currentTimeMillis()));
    }

    public LoginResponse getSession(UUID playerUuid) {
        if (playerUuid == null) return null;
        return activeSessions.get(playerUuid);
    }

    public boolean hasSession(UUID playerUuid) {
        return playerUuid != null && activeSessions.containsKey(playerUuid);
    }

    public LsgConnectionMode getMode(UUID playerUuid) {
        if (playerUuid == null) return null;
        return modes.get(playerUuid);
    }

    public LoginResponse clearSession(UUID playerUuid) {
        if (playerUuid == null) return null;
        modes.remove(playerUuid);
        appLinks.remove(playerUuid);
        return activeSessions.remove(playerUuid);
    }

    public String getAccessToken(UUID playerUuid) {
        LoginResponse response = getSession(playerUuid);
        return response != null ? response.getAccessToken() : null;
    }

    /**
     * Jugador conectado que debe recibir los canjes de LSG Client: el último que se
     * vinculó y sigue dentro del mundo. Null si no hay ninguno.
     */
    public PlayerRef findAppRewardTarget() {
        PlayerRef best = null;
        long bestTime = Long.MIN_VALUE;
        for (AppLink link : appLinks.values()) {
            PlayerRef ref = link.playerRef();
            boolean online = ref.isValid() && ref.getReference() != null && ref.getReference().isValid()
                    && ref.getWorldUuid() != null;
            if (online && link.linkedAt() > bestTime) {
                best = ref;
                bestTime = link.linkedAt();
            }
        }
        return best;
    }
}
