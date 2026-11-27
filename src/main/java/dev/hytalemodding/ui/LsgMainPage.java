package dev.hytalemodding.ui;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.Anchor;
import com.hypixel.hytale.server.core.ui.Value;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.LsgPlugin;
import dev.hytalemodding.api.LsgApiClient;
import dev.hytalemodding.models.LoginResponse;
import dev.hytalemodding.models.LsgDimension;
import dev.hytalemodding.models.PlayerAttributePoints;
import dev.hytalemodding.profile.LsgPlayerProfile;
import dev.hytalemodding.profile.LsgPortraits;
import dev.hytalemodding.profile.LsgProfileStore;
import dev.hytalemodding.rewards.LsgReward;
import dev.hytalemodding.rewards.LsgRewardCatalog;
import dev.hytalemodding.rewards.LsgRewardDelivery;
import dev.hytalemodding.session.LsgConnectionMode;
import dev.hytalemodding.session.LsgSessionManager;
import dev.hytalemodding.util.LsgMessage;

import javax.annotation.Nonnull;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class LsgMainPage extends InteractiveCustomUIPage<LsgMainPage.PageEventData> {

    /** Filas de historial definidas en LsgMain.ui (#Hist0..#Hist2). */
    private static final int HISTORY_ROWS = 3;

    // Anchos (px) de las barras definidas en LsgMain.ui
    private static final int DETAIL_BAR_WIDTH = 440;
    private static final int PROFILE_BAR_WIDTH = 230;

    // Geometría del diagrama de estrella (#RadarBox mide 300x220)
    private static final int RADAR_CX = 150;
    private static final int RADAR_CY = 112;
    private static final int RADAR_R = 82;
    private static final String RADAR_GRID_COLOR = "#26323f";

    private static final String COLOR_OK = "#55e07a";
    private static final String COLOR_MISSING = "#ff6b6b";
    private static final String COLOR_NEUTRAL = "#8fa3b8";
    private static final String COLOR_TAB_ACTIVE = "#ffffff";
    private static final String COLOR_TAB_INACTIVE = "#77879d";

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault());

    private final LsgApiClient apiClient;
    private final List<LsgReward> rewards = LsgRewardCatalog.REWARDS;
    private final LsgPlayerProfile profile;

    /** Saldo por dimensión; null hasta que la API responde. */
    private volatile Map<LsgDimension, Integer> balances = null;
    private volatile int selectedReward = 0;
    /** Dimensión filtrada en la grilla; null = todas. */
    private volatile LsgDimension filter = null;
    private volatile boolean redeeming = false;

    public LsgMainPage(@Nonnull PlayerRef playerRef, @Nonnull LsgApiClient apiClient) {
        super(playerRef, CustomPageLifetime.CanDismiss, PageEventData.CODEC);
        // Vinculado a LSG Client: los puntos se consultan y cobran a través de la app.
        this.apiClient = LsgPlugin.apiClientFor(playerRef.getUuid(), apiClient);
        this.profile = LsgProfileStore.get(playerRef.getUuid());
    }

    // =====================================================================
    // Construcción
    // =====================================================================

    @Override
    public void build(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull UICommandBuilder cmd,
            @Nonnull UIEventBuilder events,
            @Nonnull Store<EntityStore> store
    ) {
        cmd.append("Pages/LsgMain.ui");

        // ---- Identidad del jugador ----
        String hytaleName = playerRef.getUsername();
        String name = hytaleName;
        String email = "";
        LoginResponse session = LsgSessionManager.getInstance().getSession(playerRef.getUuid());
        if (session != null && session.getPlayer() != null) {
            if (session.getPlayer().getName() != null) name = session.getPlayer().getName();
            if (session.getPlayer().getEmail() != null) email = session.getPlayer().getEmail();
        }
        cmd.set("#PlayerNameLabel.Text", name);
        cmd.set("#PlayerEmailLabel.Text", email.isBlank() ? "Avatar: " + hytaleName : email + "   |   Avatar: " + hytaleName);
        cmd.set("#CardName.Text", name);
        cmd.set("#CardHytaleName.Text", "Avatar de Hytale: " + hytaleName);
        writePortrait(cmd);
        writeProfileStats(cmd);
        writeRadarGrid(cmd);

        // ---- Catálogo de recompensas ----
        for (int i = 0; i < rewards.size(); i++) {
            LsgReward r = rewards.get(i);
            String card = "#RewardList[" + i + "]";
            cmd.append("#RewardList", "Pages/LsgRewardCard.ui");
            cmd.set(card + " #Icon.ItemId", r.itemId());
            cmd.set(card + " #Name.Text", r.name());
            cmd.set(card + " #Name.Style.TextColor", r.accentColor());
            cmd.set(card + " #DimBar.Background", r.dimension().getColor());
            cmd.set(card + " #Cost.Text", r.cost() + " pts");
            cmd.set(card + " #Category.Text", r.dimension().getUiKey());
            cmd.set(card + " #Category.Style.TextColor", r.dimension().getColor());

            events.addEventBinding(
                    CustomUIEventBindingType.Activating,
                    card + " #Card",
                    EventData.of("Action", "Select").append("Index", String.valueOf(i))
            );
        }
        writeSelectedReward(cmd);
        writeFilter(cmd);

        // ---- Selector de foto de perfil ----
        for (int i = 0; i < LsgPortraits.ALL.size(); i++) {
            LsgPortraits.Portrait p = LsgPortraits.ALL.get(i);
            String option = "#PortraitGrid[" + i + "]";
            cmd.append("#PortraitGrid", "Pages/LsgPortraitOption.ui");
            cmd.set(option + " #OptionImage.AssetPath", p.assetPath());
            cmd.set(option + " #OptionLabel.Text", p.label());
            events.addEventBinding(
                    CustomUIEventBindingType.Activating,
                    option + " #Option",
                    EventData.of("Action", "PickPortrait").append("Index", String.valueOf(i))
            );
        }
        writePortraitSelection(cmd);

        // ---- Eventos ----
        bind(events, "#TabRewardsButton", "TabRewards");
        bind(events, "#TabProfileButton", "TabProfile");
        bind(events, "#RedeemButton", "Redeem");
        bind(events, "#RefreshProfileButton", "RefreshProfile");
        bind(events, "#ChangePortraitButton", "OpenPicker");
        bind(events, "#PickerCloseButton", "ClosePicker");
        bind(events, "#CloseButton", "Close");
        events.addEventBinding(CustomUIEventBindingType.Activating, "#FilterAll",
                EventData.of("Action", "Filter").append("Index", "ALL"));
        for (LsgDimension d : LsgDimension.values()) {
            events.addEventBinding(CustomUIEventBindingType.Activating, "#Filter" + d.getUiKey(),
                    EventData.of("Action", "Filter").append("Index", d.name()));
        }

        fetchAndDisplayPoints();
    }

    private static void bind(UIEventBuilder events, String selector, String action) {
        events.addEventBinding(CustomUIEventBindingType.Activating, selector, EventData.of("Action", action));
    }

    // =====================================================================
    // Eventos
    // =====================================================================

    @Override
    public void handleDataEvent(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull Store<EntityStore> store,
            @Nonnull PageEventData data
    ) {
        String action = data.getAction();
        if (action == null) return;

        switch (action) {
            case "Close" -> this.close();
            case "TabRewards" -> showTab(true);
            case "TabProfile" -> {
                showTab(false);
                fetchAndDisplayPoints();
            }
            case "RefreshProfile" -> fetchAndDisplayPoints();
            case "Select" -> selectReward(parseIndex(data.getIndex(), rewards.size()));
            case "Filter" -> applyFilter(data.getIndex());
            case "Redeem" -> redeemSelected();
            case "OpenPicker" -> setPickerVisible(true);
            case "ClosePicker" -> setPickerVisible(false);
            case "PickPortrait" -> pickPortrait(parseIndex(data.getIndex(), LsgPortraits.ALL.size()));
            default -> System.out.println("[LSG Main UI] Accion no reconocida: " + action);
        }
    }

    private static int parseIndex(String raw, int size) {
        try {
            int i = Integer.parseInt(raw);
            return (i >= 0 && i < size) ? i : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void showTab(boolean rewardsTab) {
        UICommandBuilder cmd = new UICommandBuilder();
        cmd.set("#TabRewardsContent.Visible", rewardsTab);
        cmd.set("#TabProfileContent.Visible", !rewardsTab);
        cmd.set("#TabRewardsLine.Visible", rewardsTab);
        cmd.set("#TabProfileLine.Visible", !rewardsTab);
        cmd.set("#TabRewardsLabel.Style.TextColor", rewardsTab ? "#ffffff" : "#77879d");
        cmd.set("#TabProfileLabel.Style.TextColor", rewardsTab ? "#77879d" : "#ffffff");
        sendUpdate(cmd, false);
    }

    private void applyFilter(String raw) {
        LsgDimension next = null;
        if (raw != null && !"ALL".equals(raw)) {
            try {
                next = LsgDimension.valueOf(raw);
            } catch (IllegalArgumentException e) {
                return;
            }
        }
        filter = next;
        UICommandBuilder cmd = new UICommandBuilder();
        writeFilter(cmd);
        sendUpdate(cmd, false);
    }

    /** Muestra solo las fichas de la dimensión filtrada y marca el botón activo. */
    private void writeFilter(UICommandBuilder cmd) {
        LsgDimension f = filter;
        int visible = 0;
        for (int i = 0; i < rewards.size(); i++) {
            boolean show = f == null || rewards.get(i).dimension() == f;
            cmd.set("#RewardList[" + i + "].Visible", show);
            if (show) visible++;
        }
        cmd.set("#RewardEmpty.Visible", visible == 0);

        cmd.set("#FilterAllLabel.Style.TextColor", f == null ? COLOR_TAB_ACTIVE : COLOR_TAB_INACTIVE);
        cmd.set("#FilterAllLine.Visible", f == null);
        for (LsgDimension d : LsgDimension.values()) {
            String k = d.getUiKey();
            cmd.set("#Filter" + k + "Label.Style.TextColor", d == f ? d.getColor() : COLOR_TAB_INACTIVE);
            cmd.set("#Filter" + k + "Line.Visible", d == f);
        }
    }

    private void selectReward(int index) {
        if (index < 0) return;
        selectedReward = index;
        UICommandBuilder cmd = new UICommandBuilder();
        writeSelectedReward(cmd);
        cmd.set("#RewardStatusLabel.Text", "");
        sendUpdate(cmd, false);
    }

    // =====================================================================
    // Foto de perfil
    // =====================================================================

    private void setPickerVisible(boolean visible) {
        UICommandBuilder cmd = new UICommandBuilder();
        cmd.set("#PickerLayer.Visible", visible);
        sendUpdate(cmd, false);
    }

    private void pickPortrait(int index) {
        if (index < 0) return;
        profile.setPortrait(LsgPortraits.ALL.get(index).id());
        LsgProfileStore.save(playerRef.getUuid());

        UICommandBuilder cmd = new UICommandBuilder();
        writePortrait(cmd);
        writePortraitSelection(cmd);
        cmd.set("#ProfileStatusLabel.Text", "Foto de perfil actualizada: " + LsgPortraits.ALL.get(index).label() + ".");
        sendUpdate(cmd, false);
    }

    private void writePortrait(UICommandBuilder cmd) {
        String path = currentPortrait().assetPath();
        cmd.set("#HeaderPortrait.AssetPath", path);
        cmd.set("#ProfilePortrait.AssetPath", path);
    }

    private void writePortraitSelection(UICommandBuilder cmd) {
        int selected = LsgPortraits.indexOf(currentPortrait().id());
        for (int i = 0; i < LsgPortraits.ALL.size(); i++) {
            cmd.set("#PortraitGrid[" + i + "] #OptionSelected.Visible", i == selected);
        }
    }

    private LsgPortraits.Portrait currentPortrait() {
        return LsgPortraits.forPlayer(playerRef.getUuid(), profile.getPortrait());
    }

    // =====================================================================
    // Render de recompensas
    // =====================================================================

    /** Rellena el panel de detalle y marca la tarjeta seleccionada. */
    private void writeSelectedReward(UICommandBuilder cmd) {
        LsgReward r = rewards.get(selectedReward);

        for (int i = 0; i < rewards.size(); i++) {
            cmd.set("#RewardList[" + i + "] #SelectedBar.Visible", i == selectedReward);
        }

        cmd.set("#DetailIcon.ItemId", r.itemId());
        cmd.set("#DetailName.Text", r.name());
        cmd.set("#DetailName.Style.TextColor", r.accentColor());
        cmd.set("#DetailRarity.Text", r.rarity() + "  -  " + r.category());
        cmd.set("#DetailCategory.Text", r.dimension().getDisplayName());
        cmd.set("#DetailCategory.Style.TextColor", r.dimension().getColor());
        cmd.set("#DetailCostTitle.Text", "CUESTA");
        cmd.set("#DetailBalanceTitle.Text", "TIENES EN " + r.dimension().getUiKey().toUpperCase());
        cmd.set("#DetailDescription.Text", r.description());
        List<String> fx = r.effects();
        cmd.set("#DetailEffect1.Text", fx.size() > 0 ? fx.get(0) : "");
        cmd.set("#DetailEffect2.Text", fx.size() > 1 ? fx.get(1) : "");
        cmd.set("#DetailEffect3.Text", fx.size() > 2 ? fx.get(2) : "");
        cmd.set("#DetailCost.Text", r.cost() + " pts");
        cmd.set("#DetailCost.Style.TextColor", r.dimension().getColor());
        cmd.set("#DetailFill.Background", r.dimension().getColor());

        writeDetailAffordability(cmd);
    }

    private void writeDetailAffordability(UICommandBuilder cmd) {
        LsgReward r = rewards.get(selectedReward);
        Map<LsgDimension, Integer> b = balances;

        if (b == null) {
            cmd.set("#DetailBalance.Text", "--");
            cmd.setObject("#DetailFill.Anchor", widthAnchor(0));
            cmd.set("#DetailStatus.Text", "Consultando tus puntos...");
            cmd.set("#DetailStatus.Style.TextColor", COLOR_NEUTRAL);
            cmd.set("#RedeemButton.Disabled", true);
            return;
        }

        int available = balanceOf(b, r.dimension());
        boolean affordable = available >= r.cost();
        cmd.set("#DetailBalance.Text", available + " pts");
        cmd.set("#DetailBalance.Style.TextColor", affordable ? COLOR_OK : COLOR_MISSING);
        cmd.setObject("#DetailFill.Anchor", widthAnchor(barWidth(DETAIL_BAR_WIDTH, available, r.cost())));
        if (affordable) {
            int times = available / r.cost();
            cmd.set("#DetailStatus.Text", "Te alcanza para " + (times == 1 ? "1 canje" : times + " canjes"));
            cmd.set("#DetailStatus.Style.TextColor", COLOR_OK);
        } else {
            cmd.set("#DetailStatus.Text", "Te faltan " + (r.cost() - available) + " pts de " + r.dimension().getUiKey());
            cmd.set("#DetailStatus.Style.TextColor", COLOR_MISSING);
        }
        cmd.set("#RedeemButton.Disabled", !affordable || redeeming);
    }

    private void writeCardAffordability(UICommandBuilder cmd) {
        Map<LsgDimension, Integer> b = balances;
        if (b == null) return;
        for (int i = 0; i < rewards.size(); i++) {
            LsgReward r = rewards.get(i);
            String card = "#RewardList[" + i + "]";
            int available = balanceOf(b, r.dimension());
            boolean affordable = available >= r.cost();
            cmd.set(card + " #Badge.Text", affordable ? "DISPONIBLE" : "FALTAN " + (r.cost() - available));
            cmd.set(card + " #Badge.Style.TextColor", affordable ? COLOR_OK : COLOR_MISSING);
        }
    }

    // =====================================================================
    // Render de puntos / perfil
    // =====================================================================

    private void writePoints(UICommandBuilder cmd) {
        Map<LsgDimension, Integer> b = balances;
        if (b == null) return;

        int total = totalPoints(b);
        int max = 0;
        LsgDimension dominant = null;
        for (LsgDimension d : LsgDimension.values()) {
            int v = Math.max(0, b.getOrDefault(d, 0));
            if (v > max) {
                max = v;
                dominant = d;
            }
        }
        // Las barras se escalan respecto a la dimensión más alta (mínimo 100).
        int scale = Math.max(100, max);

        for (LsgDimension d : LsgDimension.values()) {
            int v = b.getOrDefault(d, 0);
            String k = d.getUiKey();
            int pct = total > 0 ? Math.round(Math.max(0, v) * 100f / total) : 0;
            cmd.set("#" + k + "PointsLabel.Text", String.valueOf(v));
            cmd.set("#Bal" + k + ".Text", String.valueOf(v));
            cmd.set("#Bal" + k + ".Style.TextColor", v > 0 ? "#ffffff" : COLOR_NEUTRAL);
            cmd.set("#" + k + "PctLabel.Text", k + "  -  " + pct + "%");
            cmd.setObject("#" + k + "Fill.Anchor", widthAnchor(barWidth(PROFILE_BAR_WIDTH, v, scale)));
            cmd.set("#RadarLabel" + k + ".Text", k.toUpperCase() + " " + pct + "%");
        }
        writeRadarShape(cmd, b, max, dominant);

        String title = dominant != null ? dominant.getTitle() : "Aventurero";
        String accent = dominant != null ? dominant.getColor() : "#e8a93b";
        cmd.set("#CardTitle.Text", title);
        cmd.set("#PortraitFrame.Background", accent);
        cmd.set("#HeaderPortraitFrame.Background", accent);
        cmd.set("#ProfileSummaryLabel.Text", dominant != null
                ? "Tu fuerte: " + dominant.getDisplayName()
                : "Completa habitos para descubrir tu especialidad");
    }

    /** Estadísticas locales e historial de canjes de la tarjeta de jugador. */
    private void writeProfileStats(UICommandBuilder cmd) {
        cmd.set("#StatRedemptions.Text", String.valueOf(profile.getTotalRedemptions()));
        cmd.set("#StatSpent.Text", String.valueOf(profile.getTotalPointsSpent()));

        List<LsgPlayerProfile.Redemption> history = profile.getHistory();
        cmd.set("#HistEmpty.Visible", history.isEmpty());
        for (int i = 0; i < HISTORY_ROWS; i++) {
            String row = "#Hist" + i;
            boolean visible = i < history.size();
            cmd.set(row + ".Visible", visible);
            if (!visible) continue;
            LsgPlayerProfile.Redemption h = history.get(i);
            cmd.set(row + "Icon.ItemId", h.getItemId());
            cmd.set(row + "Name.Text", h.getName());
            cmd.set(row + "Date.Text", DATE_FORMAT.format(Instant.ofEpochMilli(h.getTimestamp())));
            cmd.set(row + "Cost.Text", "-" + h.getCost() + " pts");
        }
    }

    // =====================================================================
    // Diagrama de estrella (radar)
    // La UI de Hytale no tiene primitivas de dibujo, así que el polígono se
    // rasteriza: relleno con franjas horizontales y contorno con puntos.
    // Ejes (orden de LsgDimension): Fisica arriba, Mental derecha,
    // Social abajo, Afectiva izquierda.
    // =====================================================================

    /** Rombos de referencia (33%, 66%, 100%) y ejes; se dibujan una sola vez. */
    private void writeRadarGrid(UICommandBuilder cmd) {
        for (int level = 1; level <= 3; level++) {
            int r = Math.round(RADAR_R * level / 3f);
            int[][] pts = radarPoints(new int[]{r, r, r, r});
            dottedPolygon(cmd, "#RadarGrid", pts, 6, 2, RADAR_GRID_COLOR);
        }
        for (int d = -RADAR_R; d <= RADAR_R; d += 6) {
            cmd.appendInline("#RadarGrid", rect(RADAR_CX - 1, RADAR_CY + d - 1, 2, 2, RADAR_GRID_COLOR));
            cmd.appendInline("#RadarGrid", rect(RADAR_CX + d - 1, RADAR_CY - 1, 2, 2, RADAR_GRID_COLOR));
        }
    }

    /** Dibuja el polígono del jugador: cada eje es proporcional a la dimensión más alta. */
    private void writeRadarShape(UICommandBuilder cmd, Map<LsgDimension, Integer> b, int max, LsgDimension dominant) {
        LsgDimension[] dims = LsgDimension.values();
        int[] radii = new int[dims.length];
        for (int i = 0; i < dims.length; i++) {
            float ratio = max > 0 ? Math.max(0, b.getOrDefault(dims[i], 0)) / (float) max : 0f;
            radii[i] = Math.round(RADAR_R * Math.max(0.1f, ratio));
        }
        int[][] pts = radarPoints(radii);
        String accent = dominant != null ? dominant.getColor() : "#e8a93b";

        cmd.clear("#RadarFill");
        cmd.clear("#RadarOutline");

        // Relleno: franjas horizontales de 3 px entre los bordes izquierdo y derecho.
        int top = pts[0][1];
        int bottom = pts[2][1];
        for (int y = top; y < bottom; y += 3) {
            float yc = y + 1.5f;
            float xr;
            float xl;
            if (yc <= RADAR_CY) {
                float f = (yc - top) / (float) (RADAR_CY - top);
                xr = RADAR_CX + radii[1] * f;
                xl = RADAR_CX - radii[3] * f;
            } else {
                float f = (yc - RADAR_CY) / (float) (bottom - RADAR_CY);
                xr = RADAR_CX + radii[1] * (1 - f);
                xl = RADAR_CX - radii[3] * (1 - f);
            }
            int x = Math.round(xl);
            int w = Math.max(1, Math.round(xr) - x);
            cmd.appendInline("#RadarFill", rect(x, y, w, 3, accent + "(0.35)"));
        }

        // Contorno y vértices con el color de cada dimensión.
        dottedPolygon(cmd, "#RadarOutline", pts, 3, 3, accent);
        for (int i = 0; i < dims.length; i++) {
            cmd.appendInline("#RadarOutline", rect(pts[i][0] - 4, pts[i][1] - 4, 8, 8, dims[i].getColor()));
        }
    }

    /** Vértices [x, y] para radios {arriba, derecha, abajo, izquierda}. */
    private static int[][] radarPoints(int[] r) {
        return new int[][]{
                {RADAR_CX, RADAR_CY - r[0]},
                {RADAR_CX + r[1], RADAR_CY},
                {RADAR_CX, RADAR_CY + r[2]},
                {RADAR_CX - r[3], RADAR_CY}
        };
    }

    private static void dottedPolygon(UICommandBuilder cmd, String selector, int[][] pts, int step, int size, String color) {
        for (int i = 0; i < pts.length; i++) {
            int[] a = pts[i];
            int[] c = pts[(i + 1) % pts.length];
            double length = Math.hypot(c[0] - a[0], c[1] - a[1]);
            int n = Math.max(1, (int) Math.round(length / step));
            for (int k = 0; k < n; k++) {
                double t = k / (double) n;
                int x = (int) Math.round(a[0] + (c[0] - a[0]) * t) - size / 2;
                int y = (int) Math.round(a[1] + (c[1] - a[1]) * t) - size / 2;
                cmd.appendInline(selector, rect(x, y, size, size, color));
            }
        }
    }

    private static String rect(int x, int y, int w, int h, String color) {
        return "Group { Anchor: (Left: " + x + ", Top: " + y + ", Width: " + w + ", Height: " + h + "); Background: " + color + "; }";
    }

    /** Saldo canjeable de una dimensión (los saldos negativos cuentan como 0). */
    private static int balanceOf(Map<LsgDimension, Integer> b, LsgDimension d) {
        return Math.max(0, b.getOrDefault(d, 0));
    }

    private static int totalPoints(Map<LsgDimension, Integer> b) {
        int total = 0;
        for (int v : b.values()) total += Math.max(0, v);
        return total;
    }

    private static int barWidth(int fullWidth, int value, int max) {
        if (max <= 0 || value <= 0) return 0;
        return Math.round(fullWidth * Math.min(1f, value / (float) max));
    }

    private static Anchor widthAnchor(int width) {
        Anchor a = new Anchor();
        a.setWidth(Value.of(width));
        return a;
    }

    // =====================================================================
    // Canje: cada recompensa se paga solo con puntos de su dimensión,
    // igual que las mecánicas de LSG Client.
    // =====================================================================

    private void redeemSelected() {
        if (redeeming) return;
        LsgReward reward = rewards.get(selectedReward);
        LsgDimension dimension = reward.dimension();

        LoginResponse session = LsgSessionManager.getInstance().getSession(playerRef.getUuid());
        if (session == null || session.getPlayer() == null) {
            setRewardStatus("No hay una sesion activa de LifeSync-Games.");
            return;
        }

        Map<LsgDimension, Integer> b = balances;
        if (b == null) {
            setRewardStatus("Aun estamos consultando tus puntos, intenta de nuevo en un momento.");
            return;
        }
        if (balanceOf(b, dimension) < reward.cost()) {
            setRewardStatus("No tienes suficientes puntos de " + dimension.getDisplayName() + " para esta recompensa.");
            return;
        }

        redeeming = true;
        UICommandBuilder loading = new UICommandBuilder();
        loading.set("#RewardStatusLabel.Text", "Procesando canje en LifeSync-Games...");
        loading.set("#RedeemButton.Disabled", true);
        sendUpdate(loading, false);

        String reason = "Canje en Hytale: " + reward.name();
        apiClient.adjustPlayerPoints(session.getAccessToken(), session.getPlayer().getId(),
                        dimension.getAttributeId(), "DEBIT", reward.cost(), reason)
                .thenRun(() -> {
                    giveItem(reward.itemId());
                    profile.addRedemption(reward.itemId(), reward.name(), reward.cost());
                    LsgProfileStore.save(playerRef.getUuid());
                    playerRef.sendMessage(LsgMessage.format("§a[LSG] ¡Has canjeado 1x " + reward.name() + " por "
                            + reward.cost() + " pts de " + dimension.getDisplayName() + "!"));
                    redeeming = false;

                    UICommandBuilder ok = new UICommandBuilder();
                    ok.set("#RewardStatusLabel.Text", "¡Canje exitoso! " + reward.name() + " se agrego a tu inventario.");
                    writeProfileStats(ok);
                    sendUpdate(ok, false);
                    fetchAndDisplayPoints();
                })
                .exceptionally(ex -> {
                    redeeming = false;
                    String msg = describeError(ex, "Error al procesar el canje de puntos.");
                    System.err.println("[LSG Main UI] Error en canje: " + msg);
                    UICommandBuilder err = new UICommandBuilder();
                    err.set("#RewardStatusLabel.Text", msg);
                    writeDetailAffordability(err);
                    sendUpdate(err, false);
                    fetchAndDisplayPoints();
                    return null;
                });
    }

    private void giveItem(String itemId) {
        LsgRewardDelivery.giveItem(playerRef, itemId).exceptionally(ex -> {
            System.err.println("[LSG Main UI] No se pudo entregar " + itemId + ": " + ex.getMessage());
            return null;
        });
    }

    private boolean isAppSession() {
        return LsgSessionManager.getInstance().getMode(playerRef.getUuid()) == LsgConnectionMode.APP;
    }

    private void setRewardStatus(String text) {
        UICommandBuilder cmd = new UICommandBuilder();
        cmd.set("#RewardStatusLabel.Text", text);
        sendUpdate(cmd, false);
    }

    // =====================================================================
    // Consulta de puntos
    // =====================================================================

    private void fetchAndDisplayPoints() {
        LoginResponse session = LsgSessionManager.getInstance().getSession(playerRef.getUuid());
        if (session == null || session.getPlayer() == null) {
            UICommandBuilder cmd = new UICommandBuilder();
            cmd.set("#ProfileStatusLabel.Text", "Inicia sesion para ver tus puntos.");
            cmd.set("#SyncStatusLabel.Text", "Sin sesion activa");
            cmd.set("#SyncStatusLabel.Style.TextColor", COLOR_MISSING);
            sendUpdate(cmd, false);
            return;
        }

        UICommandBuilder loading = new UICommandBuilder();
        loading.set("#ProfileStatusLabel.Text", "Consultando tus puntos...");
        sendUpdate(loading, false);

        apiClient.getPlayerAttributePoints(session.getAccessToken(), session.getPlayer().getId())
                .thenAccept(pointsList -> {
                    Map<LsgDimension, Integer> map = new EnumMap<>(LsgDimension.class);
                    for (LsgDimension d : LsgDimension.values()) map.put(d, 0);
                    if (pointsList != null) {
                        for (PlayerAttributePoints p : pointsList) {
                            LsgDimension d = LsgDimension.fromPoints(p);
                            if (d != null) map.put(d, p.getBalanceLedger());
                        }
                    }
                    balances = map;

                    UICommandBuilder update = new UICommandBuilder();
                    writePoints(update);
                    writeCardAffordability(update);
                    writeDetailAffordability(update);
                    update.set("#ProfileStatusLabel.Text", "Puntos actualizados correctamente.");
                    update.set("#SyncStatusLabel.Text", isAppSession()
                            ? "Sincronizado via LSG Client  -  tambien puedes canjear con F3"
                            : "Sincronizado con LifeSync-Games");
                    update.set("#SyncStatusLabel.Style.TextColor", COLOR_OK);
                    sendUpdate(update, false);
                })
                .exceptionally(ex -> {
                    String msg = describeError(ex, "Servidor de puntos offline.");
                    UICommandBuilder err = new UICommandBuilder();
                    for (LsgDimension d : LsgDimension.values()) {
                        err.set("#" + d.getUiKey() + "PointsLabel.Text", "--");
                    }
                    err.set("#ProfileStatusLabel.Text", "(" + msg + ")");
                    err.set("#SyncStatusLabel.Text", "Sin conexion: " + msg);
                    err.set("#SyncStatusLabel.Style.TextColor", COLOR_MISSING);
                    err.set("#DetailStatus.Text", "No se pudieron consultar tus puntos.");
                    err.set("#DetailStatus.Style.TextColor", COLOR_MISSING);
                    sendUpdate(err, false);
                    return null;
                });
    }

    private String describeError(Throwable ex, String fallback) {
        Throwable cause = ex;
        while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
        String msg = cause.getMessage();
        if (msg == null || msg.isBlank()) msg = fallback;
        if (msg.contains("Connection refused") || msg.contains("ConnectException")) {
            msg = "Servidor LSG desconectado (" + apiClient.getCoreApiBaseUrl() + ").";
        }
        return LsgMessage.stripColor(msg);
    }

    // =====================================================================
    // Datos de evento
    // =====================================================================

    public static class PageEventData {
        public static final BuilderCodec<PageEventData> CODEC = BuilderCodec.builder(PageEventData.class, PageEventData::new)
                .append(
                        new KeyedCodec<>("Action", Codec.STRING),
                        (data, str, extra) -> data.action = str,
                        (data, extra) -> data.action
                ).add()
                .append(
                        new KeyedCodec<>("Index", Codec.STRING),
                        (data, str, extra) -> data.index = str,
                        (data, extra) -> data.index
                ).add()
                .build();

        private String action;
        private String index;

        public String getAction() { return action; }
        public String getIndex() { return index; }
    }
}
