package dev.hytalemodding.rewards;

import dev.hytalemodding.models.LsgDimension;

import java.util.List;

/**
 * Recompensa canjeable con los puntos de LifeSync-Games. Cada recompensa pertenece a
 * una dimensión y solo se paga con puntos de esa dimensión, igual que las mecánicas
 * de LSG Client (una mecánica = un attribute_id).
 *
 * @param itemId           ID del item de Hytale que se entrega (también se usa para el icono)
 * @param name             nombre visible (sin tildes: se muestra en la UI)
 * @param rarity           texto de rareza
 * @param category         categoría corta (Vida, Mana, Stamina...)
 * @param shortDescription resumen de una línea para la tarjeta del catálogo
 * @param description      descripción completa del panel de detalle
 * @param effects          hasta 3 líneas de efectos
 * @param cost             puntos de {@code dimension} necesarios
 * @param accentColor      color del nombre y de la categoría
 * @param rewardId         ID estable que LSG Client envía al adaptador (POST /reward)
 * @param dimension        dimensión cuyos puntos se descuentan (en el mod y en LSG Client)
 * @param mechanicType     tipo de mecánica en LSG: buff, nerf, speed, health, economy o modifier
 */
public record LsgReward(
        String itemId,
        String name,
        String rarity,
        String category,
        String shortDescription,
        String description,
        List<String> effects,
        int cost,
        String accentColor,
        int rewardId,
        LsgDimension dimension,
        String mechanicType
) {

    /** Descripción de la mecánica en LifeSync-Games (la usan /lsg sync y el export para admins). */
    public String mechanicDescription() {
        return shortDescription + " (" + cost + " pts " + dimension.getDisplayName() + ")";
    }
}
