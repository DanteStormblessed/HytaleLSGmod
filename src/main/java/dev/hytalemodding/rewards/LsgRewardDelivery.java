package dev.hytalemodding.rewards;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.concurrent.CompletableFuture;

/** Entrega de items de recompensa en el hilo del mundo del jugador. */
public final class LsgRewardDelivery {

    private LsgRewardDelivery() {}

    /**
     * Agrega 1 unidad del item al inventario del jugador. El futuro se completa cuando
     * el item ya fue entregado, o falla si el jugador no está dentro de un mundo.
     */
    public static CompletableFuture<Void> giveItem(PlayerRef playerRef, String itemId) {
        CompletableFuture<Void> done = new CompletableFuture<>();
        World world = playerRef.getWorldUuid() != null ? Universe.get().getWorld(playerRef.getWorldUuid()) : null;
        if (world == null) {
            done.completeExceptionally(new IllegalStateException("El jugador no esta en un mundo."));
            return done;
        }
        world.execute(() -> {
            try {
                Ref<EntityStore> entityRef = playerRef.getReference();
                if (entityRef == null || !entityRef.isValid()) {
                    done.completeExceptionally(new IllegalStateException("El jugador no esta en un mundo."));
                    return;
                }
                Player.giveItem(new ItemStack(itemId, 1), entityRef, entityRef.getStore());
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        return done;
    }
}
