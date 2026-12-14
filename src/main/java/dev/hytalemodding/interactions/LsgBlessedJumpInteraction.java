package dev.hytalemodding.interactions;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.SimpleInstantInteraction;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.effects.LsgJumpBonus;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Interacción "LsgBlessedJump": multiplica la fuerza de salto del jugador durante
 * un tiempo. Los efectos de entidad de Hytale solo permiten modificar la velocidad,
 * así que el salto se ajusta con {@link LsgJumpBonus}, que lo combina con otras
 * fuentes como el bonus del set del Juramento.
 */
public class LsgBlessedJumpInteraction extends SimpleInstantInteraction {

    public static final String TYPE_ID = "LsgBlessedJump";
    private static final String JUMP_SOURCE = "blessed_blueberries";

    public static final BuilderCodec<LsgBlessedJumpInteraction> CODEC = BuilderCodec
            .builder(LsgBlessedJumpInteraction.class, LsgBlessedJumpInteraction::new, SimpleInstantInteraction.CODEC)
            .append(
                    new KeyedCodec<>("JumpMultiplier", Codec.DOUBLE),
                    (i, v, extra) -> i.jumpMultiplier = v != null ? v : 1.2,
                    (i, extra) -> i.jumpMultiplier
            ).add()
            .append(
                    new KeyedCodec<>("DurationSeconds", Codec.DOUBLE),
                    (i, v, extra) -> i.durationSeconds = v != null ? v : 75.0,
                    (i, extra) -> i.durationSeconds
            ).add()
            .build();

    /** Momento (ms) en que expira el bonus de cada jugador; comer otra vez lo renueva. */
    private static final Map<UUID, Long> EXPIRY = new ConcurrentHashMap<>();

    /**
     * Temporizador propio del mod: HytaleServer.getTaskScheduler() no existe en todas las
     * versiones del servidor (no está en release). Hilo daemon para no bloquear el apagado;
     * restore() vuelve al hilo del mundo con world.execute().
     */
    private static final ScheduledExecutorService SCHEDULER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "LSG-BlessedJump");
        t.setDaemon(true);
        return t;
    });

    private double jumpMultiplier = 1.2;
    private double durationSeconds = 75.0;

    @Override
    protected void firstRun(InteractionType type, InteractionContext context, CooldownHandler cooldownHandler) {
        Ref<EntityStore> ref = context.getEntity();
        if (ref == null || !ref.isValid()) return;
        Store<EntityStore> store = ref.getStore();
        PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
        if (playerRef == null) return;

        UUID uuid = playerRef.getUuid();
        LsgJumpBonus.set(uuid, JUMP_SOURCE, jumpMultiplier);
        LsgJumpBonus.apply(ref, store, playerRef);

        long durationMs = (long) (durationSeconds * 1000);
        EXPIRY.put(uuid, System.currentTimeMillis() + durationMs);

        SCHEDULER.schedule(() -> restore(playerRef), durationMs + 50, TimeUnit.MILLISECONDS);
    }

    private static void restore(PlayerRef playerRef) {
        UUID uuid = playerRef.getUuid();
        Long expiry = EXPIRY.get(uuid);
        // Si el jugador volvió a comer, otra tarea programada se encargará.
        if (expiry == null || System.currentTimeMillis() < expiry) return;
        EXPIRY.remove(uuid);
        LsgJumpBonus.clear(uuid, JUMP_SOURCE);

        if (playerRef.getWorldUuid() == null) return;
        World world = Universe.get().getWorld(playerRef.getWorldUuid());
        if (world == null) return;
        world.execute(() -> {
            Ref<EntityStore> ref = playerRef.getReference();
            if (ref == null || !ref.isValid()) return;
            LsgJumpBonus.apply(ref, ref.getStore(), playerRef);
        });
    }
}
