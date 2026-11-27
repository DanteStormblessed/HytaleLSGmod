package dev.hytalemodding.effects;

import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.entity.entities.player.movement.MovementManager;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Multiplicadores de salto del mod. Los efectos de entidad de Hytale no tienen
 * multiplicador de salto, así que cada fuente (Arándanos Benditos, bonus del set
 * del Juramento, ...) registra el suyo aquí y la fuerza de salto final es el
 * salto por defecto del jugador por el producto de todos. Así las fuentes se
 * combinan sin que una deshaga a la otra al terminar.
 * Llamar a {@link #apply} solo desde el hilo del mundo del jugador.
 */
public final class LsgJumpBonus {

    private static final Map<UUID, Map<String, Double>> MULTIPLIERS = new ConcurrentHashMap<>();

    private LsgJumpBonus() {}

    public static void set(UUID player, String source, double multiplier) {
        MULTIPLIERS.computeIfAbsent(player, k -> new ConcurrentHashMap<>()).put(source, multiplier);
    }

    public static void clear(UUID player, String source) {
        Map<String, Double> sources = MULTIPLIERS.get(player);
        if (sources == null) return;
        sources.remove(source);
        if (sources.isEmpty()) MULTIPLIERS.remove(player);
    }

    public static boolean has(UUID player, String source) {
        Map<String, Double> sources = MULTIPLIERS.get(player);
        return sources != null && sources.containsKey(source);
    }

    public static double total(UUID player) {
        Map<String, Double> sources = MULTIPLIERS.get(player);
        if (sources == null) return 1.0;
        double total = 1.0;
        for (double m : sources.values()) total *= m;
        return total;
    }

    /** Ajusta la fuerza de salto del jugador al total actual; solo envía el paquete si cambió. */
    public static void apply(Ref<EntityStore> ref, ComponentAccessor<EntityStore> accessor, PlayerRef playerRef) {
        MovementManager movement = accessor.getComponent(ref, MovementManager.getComponentType());
        if (movement == null || movement.getDefaultSettings() == null || movement.getSettings() == null) return;
        float target = (float) (movement.getDefaultSettings().jumpForce * total(playerRef.getUuid()));
        if (Math.abs(movement.getSettings().jumpForce - target) < 1e-4f) return;
        movement.getSettings().jumpForce = target;
        movement.update(playerRef.getPacketHandler());
    }
}
