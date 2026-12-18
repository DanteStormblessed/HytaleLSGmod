package dev.hytalemodding.config;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;

public class LsgConfig {

    public static final String DEFAULT_AUTH_URL = "https://core.lifesyncgames.info/lsg-auth";
    public static final String DEFAULT_CORE_API_URL = "https://core.lifesyncgames.info/lsg-core-api";
    public static final String DEFAULT_APP_API_URL = "http://localhost:3333";
    /** Puerto fijo en el que LSG Client busca el adaptador del videojuego. */
    public static final int DEFAULT_ADAPTER_PORT = 7878;
    public static final String DEFAULT_APP_VIDEOGAME_NAME = "Hytale";

    public static final BuilderCodec<LsgConfig> CODEC = BuilderCodec.builder(LsgConfig.class, LsgConfig::new)
            .append(
                new KeyedCodec<>("EnableWelcomeMessage", Codec.BOOLEAN),
                (cfg, b, extra) -> cfg.enabledWelcomeMessage = b != null && b,
                (cfg, extra) -> cfg.enabledWelcomeMessage
            ).add()
            .append(
                new KeyedCodec<>("AuthUrl", Codec.STRING),
                (cfg, s, extra) -> cfg.authUrl = (s != null && !s.isBlank()) ? s : DEFAULT_AUTH_URL,
                (cfg, extra) -> cfg.authUrl
            ).add()
            .append(
                new KeyedCodec<>("CoreApiUrl", Codec.STRING),
                (cfg, s, extra) -> cfg.coreApiUrl = (s != null && !s.isBlank()) ? s : DEFAULT_CORE_API_URL,
                (cfg, extra) -> cfg.coreApiUrl
            ).add()
            .append(
                new KeyedCodec<>("AppApiUrl", Codec.STRING),
                (cfg, s, extra) -> cfg.appApiUrl = (s != null && !s.isBlank()) ? s : DEFAULT_APP_API_URL,
                (cfg, extra) -> cfg.appApiUrl
            ).add()
            .append(
                new KeyedCodec<>("AppVideogameName", Codec.STRING),
                (cfg, s, extra) -> cfg.appVideogameName = (s != null && !s.isBlank()) ? s : DEFAULT_APP_VIDEOGAME_NAME,
                (cfg, extra) -> cfg.appVideogameName
            ).add()
            .append(
                new KeyedCodec<>("EnableRewardAdapter", Codec.BOOLEAN),
                (cfg, b, extra) -> cfg.enableRewardAdapter = b == null || b,
                (cfg, extra) -> cfg.enableRewardAdapter
            ).add()
            .append(
                new KeyedCodec<>("AutoLinkLsgClient", Codec.BOOLEAN),
                (cfg, b, extra) -> cfg.autoLinkLsgClient = b == null || b,
                (cfg, extra) -> cfg.autoLinkLsgClient
            ).add()
            .build();

    private boolean enabledWelcomeMessage = true;
    private String authUrl = DEFAULT_AUTH_URL;
    private String coreApiUrl = DEFAULT_CORE_API_URL;
    private String appApiUrl = DEFAULT_APP_API_URL;
    private String appVideogameName = DEFAULT_APP_VIDEOGAME_NAME;
    private boolean enableRewardAdapter = true;
    private boolean autoLinkLsgClient = true;

    public LsgConfig() {}

    public boolean isEnabledWelcomeMessage() {
        return enabledWelcomeMessage;
    }

    /** Servicio de autenticación usado por la interfaz del mod (producción por defecto; Docker local: http://localhost:8001). */
    public String getAuthUrl() {
        return authUrl != null && !authUrl.isBlank() ? authUrl : DEFAULT_AUTH_URL;
    }

    /** API Core usada por la interfaz del mod (producción por defecto; Docker local: http://localhost:8012). */
    public String getCoreApiUrl() {
        return coreApiUrl != null && !coreApiUrl.isBlank() ? coreApiUrl : DEFAULT_CORE_API_URL;
    }

    /** API local de LSG Client: un solo puerto que incluye auth y core. */
    public String getAppApiUrl() {
        return appApiUrl != null && !appApiUrl.isBlank() ? appApiUrl : DEFAULT_APP_API_URL;
    }

    /** Nombre (o parte del nombre) del videojuego registrado en LifeSync-Games. */
    public String getAppVideogameName() {
        return appVideogameName != null && !appVideogameName.isBlank() ? appVideogameName : DEFAULT_APP_VIDEOGAME_NAME;
    }

    /** Si es false no se levanta el servidor HTTP que recibe los canjes de LSG Client. */
    public boolean isEnableRewardAdapter() {
        return enableRewardAdapter;
    }

    /**
     * Si es true, al entrar al mundo (o al usar la Estatua) el jugador se vincula solo con la
     * sesión abierta en LSG Client, sin pasar por el login. Apagar en servidores con varios jugadores.
     */
    public boolean isAutoLinkLsgClient() {
        return autoLinkLsgClient;
    }
}
