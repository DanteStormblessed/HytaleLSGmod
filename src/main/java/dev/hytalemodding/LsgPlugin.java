package dev.hytalemodding;

import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.OpenCustomUIInteraction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.util.Config;
import dev.hytalemodding.api.LsgApiClient;
import dev.hytalemodding.api.LsgAppClient;
import dev.hytalemodding.app.LsgRewardAdapter;
import dev.hytalemodding.armor.LsgOathswornSetBonusSystem;
import dev.hytalemodding.commands.LsgCommandCollection;
import dev.hytalemodding.config.LsgConfig;
import dev.hytalemodding.events.LsgWelcomeEvent;
import dev.hytalemodding.interactions.LsgBlessedJumpInteraction;
import dev.hytalemodding.profile.LsgProfileStore;
import dev.hytalemodding.session.LsgConnectionMode;
import dev.hytalemodding.session.LsgSessionManager;
import dev.hytalemodding.ui.LsgLoginPage;
import dev.hytalemodding.ui.LsgMainPage;

import javax.annotation.Nonnull;
import java.util.UUID;

public class LsgPlugin extends JavaPlugin {

    /** ID de página usado por la interacción "OpenCustomUI" del item LifeSync_Statue. */
    public static final String MENU_PAGE_ID = "LsgMenu";

    private static Config<LsgConfig> config = null;
    private static LsgApiClient apiClient = null;
    /** Mismas operaciones de puntos, pero a través de la API local de LSG Client. */
    private static LsgApiClient appApiClient = null;
    private static LsgAppClient appClient = null;
    private static LsgRewardAdapter rewardAdapter = null;

    public LsgPlugin(@Nonnull JavaPluginInit init) {
        super(init);
        config = this.withConfig("lsg_config", LsgConfig.CODEC);
    }

    @Override
    protected void setup() {
        config.save();

        apiClient = new LsgApiClient(config.get().getAuthUrl(), config.get().getCoreApiUrl());
        appApiClient = new LsgApiClient(config.get().getAppApiUrl(), config.get().getAppApiUrl());
        appClient = new LsgAppClient(config.get().getAppApiUrl());
        LsgProfileStore.init(getDataDirectory());

        // Registramos la colección de comandos de LifeSync-Games (/lsg ...)
        this.getCommandRegistry().registerCommand(new LsgCommandCollection(apiClient, appClient));

        // Interacción usada por los Arándanos Benditos (+salto temporal)
        this.getCodecRegistry(Interaction.CODEC).register(
                LsgBlessedJumpInteraction.TYPE_ID, LsgBlessedJumpInteraction.class, LsgBlessedJumpInteraction.CODEC);

        // Bonus del set completo de la Armadura del Juramento (stats + aura de luz)
        this.getEntityStoreRegistry().registerSystem(new LsgOathswornSetBonusSystem());

        // Al usar (F) la Estatua de LifeSync colocada en el mundo se abre el panel (login si no hay sesión).
        OpenCustomUIInteraction.registerSimple(this, LsgMainPage.class, MENU_PAGE_ID, playerRef ->
                LsgSessionManager.getInstance().hasSession(playerRef.getUuid())
                        ? new LsgMainPage(playerRef, apiClient)
                        : new LsgLoginPage(playerRef, apiClient));

        // Bienvenida (si está activada) y vínculo automático con LSG Client al entrar al mundo.
        this.getEventRegistry().registerGlobal(PlayerReadyEvent.class, LsgWelcomeEvent::onPlayerReady);
    }

    @Override
    protected void start() {
        // Servidor local al que LSG Client envía los canjes hechos en su panel (F3).
        if (config.get().isEnableRewardAdapter()) {
            rewardAdapter = new LsgRewardAdapter();
            try {
                rewardAdapter.start(LsgConfig.DEFAULT_ADAPTER_PORT);
            } catch (Exception e) {
                System.err.println("[LSG] No se pudo abrir el puerto " + LsgConfig.DEFAULT_ADAPTER_PORT
                        + " para LSG Client (¿otro juego o servidor lo esta usando?): " + e.getMessage());
                rewardAdapter = null;
            }
        }
    }

    @Override
    protected void shutdown() {
        if (rewardAdapter != null) {
            rewardAdapter.stop();
            rewardAdapter = null;
        }
    }

    public static Config<LsgConfig> getConfig() {
        return config;
    }

    public static LsgApiClient getApiClient() {
        return apiClient;
    }

    public static LsgAppClient getAppClient() {
        return appClient;
    }

    public static boolean isRewardAdapterRunning() {
        return rewardAdapter != null && rewardAdapter.isRunning();
    }

    /**
     * Cliente de puntos que corresponde a la sesión del jugador: la API local de
     * LSG Client si se vinculó a la app, o {@code fallback} (servicios del mod) si no.
     */
    public static LsgApiClient apiClientFor(UUID playerUuid, LsgApiClient fallback) {
        if (appApiClient != null && LsgSessionManager.getInstance().getMode(playerUuid) == LsgConnectionMode.APP) {
            return appApiClient;
        }
        return fallback != null ? fallback : apiClient;
    }
}
