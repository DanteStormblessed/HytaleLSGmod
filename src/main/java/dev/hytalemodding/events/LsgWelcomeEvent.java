package dev.hytalemodding.events;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.LsgPlugin;
import dev.hytalemodding.session.LsgAutoLink;

/**
 * Al entrar al mundo: mensaje de bienvenida (opcional) y vínculo automático con la
 * sesión de LSG Client, para poder canjear sin iniciar sesión otra vez en la Estatua.
 */
public class LsgWelcomeEvent {

    public static void onPlayerReady(PlayerReadyEvent event) {
        Ref<EntityStore> ref = event.getPlayerRef();
        if (!ref.isValid()) return;

        Store<EntityStore> store = ref.getStore();
        PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
        if (playerRef == null) return;

        if (LsgPlugin.getConfig().get().isEnabledWelcomeMessage()) {
            playerRef.sendMessage(Message.raw("Bienvenido, " + playerRef.getUsername()
                    + ". Usa la Estatua de LifeSync para canjear tus puntos de LifeSync-Games."));
        }

        LsgAutoLink.resetOptOut(playerRef.getUuid());
        LsgAutoLink.tryLink(playerRef);
    }
}
