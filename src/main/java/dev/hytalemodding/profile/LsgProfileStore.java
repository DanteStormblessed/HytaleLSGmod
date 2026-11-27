package dev.hytalemodding.profile;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Guarda los perfiles locales en {@code <data>/profiles/<uuid>.json}, uno por
 * jugador de Hytale, para que la foto y el historial sobrevivan a reinicios.
 */
public final class LsgProfileStore {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<UUID, LsgPlayerProfile> CACHE = new ConcurrentHashMap<>();
    private static Path profilesDir;

    private LsgProfileStore() {}

    public static void init(Path dataDirectory) {
        profilesDir = dataDirectory.resolve("profiles");
        try {
            Files.createDirectories(profilesDir);
        } catch (IOException e) {
            System.err.println("[LSG] No se pudo crear la carpeta de perfiles: " + e.getMessage());
        }
    }

    public static LsgPlayerProfile get(UUID playerUuid) {
        return CACHE.computeIfAbsent(playerUuid, LsgProfileStore::load);
    }

    public static synchronized void save(UUID playerUuid) {
        LsgPlayerProfile profile = CACHE.get(playerUuid);
        if (profile == null || profilesDir == null) return;
        try {
            Files.writeString(file(playerUuid), GSON.toJson(profile), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[LSG] No se pudo guardar el perfil de " + playerUuid + ": " + e.getMessage());
        }
    }

    private static LsgPlayerProfile load(UUID playerUuid) {
        if (profilesDir != null) {
            Path f = file(playerUuid);
            if (Files.exists(f)) {
                try {
                    LsgPlayerProfile p = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), LsgPlayerProfile.class);
                    if (p != null) return p;
                } catch (Exception e) {
                    System.err.println("[LSG] Perfil corrupto para " + playerUuid + ", se crea uno nuevo: " + e.getMessage());
                }
            }
        }
        return new LsgPlayerProfile();
    }

    private static Path file(UUID playerUuid) {
        return profilesDir.resolve(playerUuid + ".json");
    }
}
