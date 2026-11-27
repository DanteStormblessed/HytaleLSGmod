package dev.hytalemodding.ui;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.LsgPlugin;
import dev.hytalemodding.api.LsgApiClient;
import dev.hytalemodding.api.LsgAppClient;
import dev.hytalemodding.models.LoginResponse;
import dev.hytalemodding.session.LsgSessionManager;
import dev.hytalemodding.util.LsgMessage;

import javax.annotation.Nonnull;
import java.util.concurrent.CompletableFuture;

/**
 * Inicio de sesión doble:
 *  - Opción 1 (LSG Client): vincula al jugador con la sesión de la app de escritorio;
 *    los canjes se hacen desde el panel F3 de la app y llegan al juego por el adaptador.
 *  - Opción 2 (mod): usuario y contraseña contra los servicios configurados y canje
 *    desde la interfaz propia del mod.
 */
public class LsgLoginPage extends InteractiveCustomUIPage<LsgLoginPage.PageEventData> {

    private final LsgApiClient apiClient;
    private volatile boolean connectingApp = false;

    public LsgLoginPage(@Nonnull PlayerRef playerRef, @Nonnull LsgApiClient apiClient) {
        super(playerRef, CustomPageLifetime.CanDismiss, PageEventData.CODEC);
        this.apiClient = apiClient;
    }

    @Override
    public void build(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull UICommandBuilder commandBuilder,
            @Nonnull UIEventBuilder eventBuilder,
            @Nonnull Store<EntityStore> store
    ) {
        commandBuilder.append("Pages/LsgLogin.ui");

        // Evento al presionar botón Iniciar Sesión
        eventBuilder.addEventBinding(
                CustomUIEventBindingType.Activating,
                "#LoginButton",
                EventData.of("Action", "Login")
                        .append("@Username", "#UsernameField.Value")
                        .append("@Password", "#PasswordField.Value")
        );

        // Evento al presionar Enter en el campo de contraseña
        eventBuilder.addEventBinding(
                CustomUIEventBindingType.Validating,
                "#PasswordField",
                EventData.of("Action", "Login")
                        .append("@Username", "#UsernameField.Value")
                        .append("@Password", "#PasswordField.Value")
        );

        // Evento al presionar "Conectar con LSG Client" (envía también los campos por si la app no tiene sesión)
        eventBuilder.addEventBinding(
                CustomUIEventBindingType.Activating,
                "#AppButton",
                EventData.of("Action", "App")
                        .append("@Username", "#UsernameField.Value")
                        .append("@Password", "#PasswordField.Value")
        );

        // Evento al presionar el botón X de la ventana
        eventBuilder.addEventBinding(
                CustomUIEventBindingType.Activating,
                "#CloseButton",
                EventData.of("Action", "Cancel")
        );
    }

    @Override
    public void handleDataEvent(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull Store<EntityStore> store,
            @Nonnull String rawData
    ) {
        System.out.println("[LSG UI] ==================================================");
        System.out.println("[LSG UI] RAW JSON RECIBIDO DEL CLIENTE: " + rawData);
        super.handleDataEvent(ref, store, rawData);
    }

    @Override
    public void handleDataEvent(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull Store<EntityStore> store,
            @Nonnull PageEventData data
    ) {
        System.out.println("[LSG UI] Evento decodificado: Action=" + data.getAction());
        if ("Cancel".equalsIgnoreCase(data.getAction())) {
            this.close();
            return;
        }

        if ("App".equalsIgnoreCase(data.getAction())) {
            connectWithApp(data.getUsername(), data.getPassword());
            return;
        }

        if ("Login".equalsIgnoreCase(data.getAction())) {
            String username = data.getUsername();
            String password = data.getPassword();

            System.out.println("[LSG UI] Procesando login: Username='" + username + "'" +
                    ", Password length=" + (password != null ? password.length() : "null") +
                    ", Es solo asteriscos? " + (password != null && password.matches("^\\*+$")));

            final String finalUsername = username != null ? username.trim() : "";
            final String finalPassword = password;

            if (finalUsername.isEmpty() || finalPassword == null || finalPassword.trim().isEmpty()) {
                UICommandBuilder err = new UICommandBuilder();
                err.set("#StatusLabel.Text", "Por favor ingresa usuario y contrasena.");
                sendUpdate(err, false);
                return;
            }

            // Notificamos estado de carga en la UI
            UICommandBuilder loading = new UICommandBuilder();
            loading.set("#StatusLabel.Text", "Conectando con LSG...");
            sendUpdate(loading, false);

            apiClient.login(finalUsername, finalPassword)
                    .thenAccept(loginResponse -> {
                        String displayName = (loginResponse.getPlayer() != null && loginResponse.getPlayer().getName() != null)
                                ? loginResponse.getPlayer().getName()
                                : finalUsername;

                        // Guardamos la sesión activa en memoria
                        LsgSessionManager.getInstance().setSession(playerRef.getUuid(), loginResponse);

                        // Enviamos mensaje de éxito al chat del juego usando formato nativo Hytale
                        playerRef.sendMessage(dev.hytalemodding.util.LsgMessage.format("§a[LSG] ¡Sesion iniciada con exito! Bienvenido, " + displayName + "."));

                        UICommandBuilder ok = new UICommandBuilder();
                        ok.set("#StatusLabel.Text", "¡Autenticado correctamente!");
                        sendUpdate(ok, false);

                        // Abrimos automáticamente el panel principal de LifeSync-Games de forma segura en el hilo del mundo
                        dev.hytalemodding.util.LsgGuiOpener.openMainPage(playerRef, apiClient);
                    })
                    .exceptionally(ex -> {
                        String msg = ex.getCause() != null ? ex.getCause().getMessage() : ex.getMessage();
                        if (msg == null || msg.isBlank()) msg = "Error en la autenticacion.";

                        System.err.println("[LSG UI] Error recibido en callback: " + msg);
                        UICommandBuilder err = new UICommandBuilder();
                        err.set("#StatusLabel.Text", dev.hytalemodding.util.LsgMessage.stripColor(msg));
                        sendUpdate(err, false);
                        return null;
                    });
        }
    }

    // =====================================================================
    // Opción 1: LSG Client
    // =====================================================================

    private void connectWithApp(String username, String password) {
        LsgAppClient appClient = LsgPlugin.getAppClient();
        if (appClient == null || connectingApp) return;
        connectingApp = true;

        final String user = username != null ? username.trim() : "";
        final String pass = password != null ? password : "";
        setStatus("Buscando LSG Client en " + appClient.getBaseUrl() + "...");

        appClient.isOnline()
                .thenCompose(online -> {
                    if (!online) {
                        throw new IllegalStateException("No se encontro LSG Client. Abre la app de escritorio e intenta de nuevo.");
                    }
                    return appClient.whoAmI().thenApply(LoginResponse::forAppPlayer)
                            .exceptionallyCompose(ex -> {
                                if (!(rootCause(ex) instanceof LsgAppClient.NoAppSessionException)) {
                                    return CompletableFuture.failedFuture(ex);
                                }
                                // La app está abierta pero sin sesión: usamos los datos del formulario.
                                if (user.isEmpty() || pass.isBlank()) {
                                    return CompletableFuture.failedFuture(new IllegalStateException(
                                            "LSG Client no tiene sesion. Inicia sesion en la app, o escribe tus datos abajo y vuelve a presionar 'Conectar con LSG Client'."));
                                }
                                setStatus("Iniciando sesion en LSG Client...");
                                return appClient.login(user, pass);
                            });
                })
                .thenAccept(session -> {
                    connectingApp = false;
                    dev.hytalemodding.models.Player player = session.getPlayer();
                    if (player == null) throw new IllegalStateException("LSG Client no devolvio los datos del jugador.");
                    LsgSessionManager.getInstance().setAppSession(playerRef, session);

                    String name = player.getName() != null ? player.getName() : user;
                    playerRef.sendMessage(LsgMessage.format("§a[LSG] Vinculado a LSG Client como " + name + "."));
                    if (LsgPlugin.isRewardAdapterRunning()) {
                        playerRef.sendMessage(LsgMessage.format("§b[LSG] Presiona §eF3§b para abrir el panel de LSG Client y canjear tus recompensas."));
                    } else {
                        playerRef.sendMessage(LsgMessage.format("§c[LSG] El receptor de canjes (puerto 7878) no esta activo: los canjes de F3 no llegaran al juego. Revisa la consola del servidor."));
                    }
                    closeOnWorldThread();
                })
                .exceptionally(ex -> {
                    connectingApp = false;
                    Throwable cause = rootCause(ex);
                    String msg = cause.getMessage();
                    if (msg == null || msg.isBlank() || cause instanceof java.net.ConnectException) {
                        msg = "No se pudo conectar con LSG Client.";
                    }
                    System.err.println("[LSG UI] Error vinculando LSG Client: " + msg);
                    setStatus(LsgMessage.stripColor(msg));
                    return null;
                });
    }

    /** close() exige el hilo del mundo; los callbacks HTTP corren en el pool común. */
    private void closeOnWorldThread() {
        World world = playerRef.getWorldUuid() != null ? Universe.get().getWorld(playerRef.getWorldUuid()) : null;
        if (world != null) world.execute(this::close);
    }

    private void setStatus(String text) {
        UICommandBuilder cmd = new UICommandBuilder();
        cmd.set("#StatusLabel.Text", text);
        sendUpdate(cmd, false);
    }

    private static Throwable rootCause(Throwable ex) {
        Throwable cause = ex;
        while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
        return cause;
    }

    public static class PageEventData {
        public static final BuilderCodec<PageEventData> CODEC = BuilderCodec.builder(PageEventData.class, PageEventData::new)
                .append(
                        new KeyedCodec<>("Action", Codec.STRING),
                        (data, str, extra) -> data.action = str,
                        (data, extra) -> data.action
                ).add()
                .append(
                        new KeyedCodec<>("@Username", Codec.STRING),
                        (data, str, extra) -> data.username = str,
                        (data, extra) -> data.username
                ).add()
                .append(
                        new KeyedCodec<>("@Password", Codec.STRING),
                        (data, str, extra) -> data.password = str,
                        (data, extra) -> data.password
                ).add()
                .build();

        private String action;
        private String username;
        private String password;

        public String getAction() { return action; }
        public String getUsername() { return username; }
        public String getPassword() { return password; }
    }
}
