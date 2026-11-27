package dev.hytalemodding.profile;

import java.util.List;
import java.util.UUID;

/**
 * Fotos de perfil disponibles: retratos oficiales de criaturas de Hytale
 * ({@code Common/Icons/ModelsGenerated}), mostrados con AssetImage.
 */
public final class LsgPortraits {

    public record Portrait(String id, String label) {
        public String assetPath() {
            return "Icons/ModelsGenerated/" + id + ".png";
        }
    }

    public static final List<Portrait> ALL = List.of(
            new Portrait("Fox", "Zorro"),
            new Portrait("Kweebec_Sapling", "Kweebec"),
            new Portrait("Feran_Civilian", "Feran"),
            new Portrait("Bunny", "Conejo"),
            new Portrait("Owl_Snow", "Buho Nival"),
            new Portrait("Wolf_White", "Lobo Blanco"),
            new Portrait("Bear_Polar", "Oso Polar"),
            new Portrait("Penguin", "Pinguino"),
            new Portrait("Kitten", "Gatito"),
            new Portrait("Tiger_Sabertooth", "Dientes de Sable"),
            new Portrait("Trork_Warrior", "Trork"),
            new Portrait("Goblin_Miner", "Goblin"),
            new Portrait("Outlander_Hunter", "Cazador"),
            new Portrait("Yeti", "Yeti"),
            new Portrait("Golem_Crystal_Earth", "Golem"),
            new Portrait("Dragon_Frost", "Dragon de Hielo")
    );

    private LsgPortraits() {}

    public static int indexOf(String id) {
        for (int i = 0; i < ALL.size(); i++) {
            if (ALL.get(i).id().equals(id)) return i;
        }
        return -1;
    }

    /** Foto guardada del jugador o, si no eligió ninguna, una asignada según su UUID. */
    public static Portrait forPlayer(UUID playerUuid, String savedId) {
        int i = savedId != null ? indexOf(savedId) : -1;
        if (i < 0) i = Math.floorMod(playerUuid.hashCode(), ALL.size());
        return ALL.get(i);
    }
}
