package dev.hytalemodding.armor;

import com.hypixel.hytale.assetstore.map.AssetMapWithIndexes;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.DelayedEntitySystem;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.modules.entity.player.PlayerSettings;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.effects.LsgJumpBonus;
import dev.hytalemodding.util.LsgMessage;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bonus del set completo de la Armadura del Juramento. Cada medio segundo revisa
 * la armadura de cada jugador: con las cuatro piezas equipadas mantiene activo el
 * efecto infinito {@value #EFFECT_ID} (fuerza, velocidad, regeneración y el aura
 * de luz) y el multiplicador de salto; si falta una pieza los quita.
 * Se vuelve a aplicar solo si algo lo borra (morir limpia los efectos).
 */
public class LsgOathswornSetBonusSystem extends DelayedEntitySystem<EntityStore> {

    public static final String EFFECT_ID = "LSG_Oathsworn_SetBonus";
    public static final double JUMP_MULTIPLIER = 1.08;
    private static final String JUMP_SOURCE = "oathsworn_set";
    private static final float INTERVAL_SECONDS = 0.5f;

    private static final Set<String> SET_PIECES = Set.of(
            "Armor_Oathsworn_Head", "Armor_Oathsworn_Chest", "Armor_Oathsworn_Hands", "Armor_Oathsworn_Legs");

    /** Jugadores con el set completo, para avisar en el chat solo al completarlo o romperlo. */
    private static final Set<UUID> WEARING_SET = ConcurrentHashMap.newKeySet();

    /**
     * Última combinación de piezas ocultas (opción "ocultar armadura") vista por jugador.
     * Ocultar o mostrar una pieza hace que el cliente reconstruya el modelo del jugador y
     * pierda las partículas del efecto; como el efecto sigue activo, no las vuelve a crear.
     * Al detectar el cambio se quita el efecto y el siguiente ciclo lo aplica de nuevo.
     */
    private static final Map<UUID, Integer> HIDDEN_ARMOR = new ConcurrentHashMap<>();

    private final Query<EntityStore> query;

    public LsgOathswornSetBonusSystem() {
        super(INTERVAL_SECONDS);
        this.query = Query.and(PlayerRef.getComponentType(), InventoryComponent.Armor.getComponentType());
    }

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        return query;
    }

    @Override
    public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
                     @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        PlayerRef playerRef = chunk.getComponent(index, PlayerRef.getComponentType());
        InventoryComponent.Armor armor = chunk.getComponent(index, InventoryComponent.Armor.getComponentType());
        if (playerRef == null || armor == null) return;
        Ref<EntityStore> ref = chunk.getReferenceTo(index);
        if (ref == null || !ref.isValid()) return;

        UUID uuid = playerRef.getUuid();
        boolean fullSet = isWearingFullSet(armor.getInventory());

        int hiddenArmor = hiddenArmorMask(store, ref);
        Integer previousHidden = HIDDEN_ARMOR.put(uuid, hiddenArmor);
        boolean visibilityChanged = previousHidden != null && previousHidden != hiddenArmor;

        EffectControllerComponent effects = store.getComponent(ref, EffectControllerComponent.getComponentType());
        int effectIndex = EntityEffect.getAssetMap().getIndex(EFFECT_ID);
        EntityEffect effect = effectIndex == AssetMapWithIndexes.NOT_FOUND ? null : EntityEffect.getAssetMap().getAsset(effectIndex);
        if (effects != null && effect != null) {
            boolean active = effects.getActiveEffects().containsKey(effectIndex);
            if (fullSet && !active) {
                effects.addEffect(ref, effectIndex, effect, commandBuffer);
            } else if (fullSet && visibilityChanged) {
                // El modelo se reconstruyó: se quita ahora y el próximo ciclo lo vuelve a aplicar con el aura.
                effects.removeEffect(ref, effectIndex, commandBuffer);
            } else if (!fullSet && active) {
                effects.removeEffect(ref, effectIndex, commandBuffer);
            }
        }

        if (fullSet) {
            LsgJumpBonus.set(uuid, JUMP_SOURCE, JUMP_MULTIPLIER);
        } else {
            LsgJumpBonus.clear(uuid, JUMP_SOURCE);
        }
        LsgJumpBonus.apply(ref, store, playerRef);

        if (fullSet && WEARING_SET.add(uuid)) {
            playerRef.sendMessage(LsgMessage.format(
                    "§b[LSG] El juramento esta completo: Obtienes todo el poder de tu armadura."));
        } else if (!fullSet && WEARING_SET.remove(uuid)) {
            playerRef.sendMessage(LsgMessage.format("§7[LSG] El juramento se rompe: el bonus del conjunto se apaga."));
        }
    }

    /** Bits de las piezas que el jugador tiene ocultas: casco, coraza, guanteletes y grebas. */
    private static int hiddenArmorMask(Store<EntityStore> store, Ref<EntityStore> ref) {
        PlayerSettings settings = store.getComponent(ref, PlayerSettings.getComponentType());
        if (settings == null) return 0;
        return (settings.hideHelmet() ? 1 : 0)
                | (settings.hideCuirass() ? 2 : 0)
                | (settings.hideGauntlets() ? 4 : 0)
                | (settings.hidePants() ? 8 : 0);
    }

    private static boolean isWearingFullSet(ItemContainer container) {
        if (container == null) return false;
        int found = 0;
        for (short slot = 0; slot < container.getCapacity(); slot++) {
            ItemStack stack = container.getItemStack(slot);
            if (!ItemStack.isEmpty(stack) && SET_PIECES.contains(stack.getItemId())) found++;
        }
        return found == SET_PIECES.size();
    }
}
