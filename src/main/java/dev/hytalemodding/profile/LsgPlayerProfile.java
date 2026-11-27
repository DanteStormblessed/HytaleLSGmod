package dev.hytalemodding.profile;

import java.util.ArrayList;
import java.util.List;

/** Datos locales del jugador en el mod: foto de perfil elegida e historial de canjes. */
public class LsgPlayerProfile {

    /** Máximo de canjes que se guardan en el historial. */
    public static final int MAX_HISTORY = 10;

    private String portrait;
    private int totalRedemptions;
    private int totalPointsSpent;
    private List<Redemption> history = new ArrayList<>();

    public String getPortrait() { return portrait; }
    public void setPortrait(String portrait) { this.portrait = portrait; }
    public int getTotalRedemptions() { return totalRedemptions; }
    public int getTotalPointsSpent() { return totalPointsSpent; }

    /** Historial, del más reciente al más antiguo. */
    public List<Redemption> getHistory() {
        if (history == null) history = new ArrayList<>();
        return history;
    }

    public void addRedemption(String itemId, String name, int cost) {
        getHistory().add(0, new Redemption(itemId, name, cost, System.currentTimeMillis()));
        while (history.size() > MAX_HISTORY) history.remove(history.size() - 1);
        totalRedemptions++;
        totalPointsSpent += cost;
    }

    public static class Redemption {
        private String itemId;
        private String name;
        private int cost;
        private long timestamp;

        public Redemption() {}

        public Redemption(String itemId, String name, int cost, long timestamp) {
            this.itemId = itemId;
            this.name = name;
            this.cost = cost;
            this.timestamp = timestamp;
        }

        public String getItemId() { return itemId; }
        public String getName() { return name; }
        public int getCost() { return cost; }
        public long getTimestamp() { return timestamp; }
    }
}
