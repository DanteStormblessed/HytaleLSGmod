package dev.hytalemodding.rewards;

import dev.hytalemodding.models.LsgDimension;

import java.util.List;

/**
 * Catálogo de recompensas que se muestran en el panel. Para añadir una nueva
 * basta con agregar una entrada aquí: la UI crea la tarjeta automáticamente.
 * Para que aparezca también en LSG Client hay que registrarla con /lsg sync.
 * El rewardId no debe cambiar una vez registrado: es el que la app envía al mod.
 */
public final class LsgRewardCatalog {

    private LsgRewardCatalog() {}

    public static final List<LsgReward> REWARDS = List.of(
            new LsgReward(
                    "Potion_Health_SuperRegen",
                    "Pocion de Super Regeneracion de Vida",
                    "Legendaria",
                    "Vida",
                    "Recupera tu vida a toda velocidad durante 20 s.",
                    "Forjada con la constancia de tus habitos. Regenera una gran parte de tu vida "
                            + "cada segundo: mucho mas potente que cualquier pocion de vida comun.",
                    List.of(
                            "+ 12% de vida maxima por segundo",
                            "+ Dura 20 segundos (hasta 240% de vida)",
                            "+ Ideal contra jefes y emboscadas"
                    ),
                    75,
                    "#ff5c5c",
                    1, LsgDimension.AFECTIVA, "health"
            ),
            new LsgReward(
                    "Potion_Mana_SuperRegen",
                    "Pocion de Super Regeneracion de Mana",
                    "Legendaria",
                    "Mana",
                    "Mana y energia de firma en constante recarga.",
                    "Condensada a partir de tus horas de estudio y concentracion. Recarga tu mana "
                            + "y tu energia de firma cada segundo durante 20 segundos.",
                    List.of(
                            "+ 12% de mana por segundo",
                            "+ 5% de energia de firma por segundo",
                            "+ Dura 20 segundos"
                    ),
                    50,
                    "#4efaff",
                    2, LsgDimension.MENTAL, "buff"
            ),
            new LsgReward(
                    "Potion_Stamina_SuperRegen",
                    "Pocion de Super Regeneracion de Stamina",
                    "Legendaria",
                    "Stamina",
                    "Corre, escala y esquiva casi sin cansarte.",
                    "Un brebaje energizante destilado de tus pasos en la vida real. Tu stamina "
                            + "se recupera a gran velocidad durante 20 segundos.",
                    List.of(
                            "+ 20% de stamina maxima por segundo",
                            "+ Dura 20 segundos",
                            "+ Perfecta para persecuciones y escaladas"
                    ),
                    50,
                    "#ffcc33",
                    3, LsgDimension.FISICA, "buff"
            ),
            new LsgReward(
                    "Food_Blessed_Blueberries",
                    "Arandanos Benditos",
                    "Epica",
                    "Comida",
                    "Mas salto y velocidad, envuelto en destellos dorados.",
                    "Bayas sagradas que brillan con la energia de tus habitos. Al comerlas te "
                            + "mueves y saltas mas durante 75 segundos, rodeado de destellos dorados.",
                    List.of(
                            "+ 20% de velocidad de movimiento",
                            "+ 20% de altura de salto",
                            "+ Dura 75 segundos"
                    ),
                    40,
                    "#ffd36b",
                    4, LsgDimension.FISICA, "speed"
            ),

            // ---- Armadura del Juramento: cada pieza asociada a una dimension ----
            new LsgReward(
                    "Armor_Oathsworn_Head",
                    "Yelmo del Juramento",
                    "Epica",
                    "Armadura",
                    "Yelmo de placas vivas con un visor de luz azul.",
                    "Una mente enfocada protege a todo el cuerpo. Forjado con tus horas de estudio, "
                            + "su visor brilla con una luz azul que se escapa como vapor en combate.",
                    List.of(
                            "+ 14 de vida maxima",
                            "+ 8% de resistencia fisica y a proyectiles",
                            "+ 3% de dano ligero",
                            "+ Set completo: +10% dano, +8% velocidad y salto, regenera vida y stamina"
                    ),
                    100,
                    "#7fb8ff",
                    5, LsgDimension.MENTAL, "buff"
            ),
            new LsgReward(
                    "Armor_Oathsworn_Chest",
                    "Coraza del Juramento",
                    "Epica",
                    "Armadura",
                    "La pieza mas resistente de la armadura.",
                    "Un corazon en equilibrio resiste cualquier golpe. Una flecha alada brilla en el "
                            + "pecho y la coraza pesa menos cuando hay alguien a quien proteger.",
                    List.of(
                            "+ 24 de vida maxima",
                            "+ 14% de resistencia fisica y a proyectiles",
                            "+ 6% de dano ligero",
                            "+ Set completo: +10% dano, +8% velocidad y salto, regenera vida y stamina"
                    ),
                    100,
                    "#7fb8ff",
                    6, LsgDimension.AFECTIVA, "buff"
            ),
            new LsgReward(
                    "Armor_Oathsworn_Hands",
                    "Guanteletes del Juramento",
                    "Epica",
                    "Armadura",
                    "Guanteletes de placas vivas.",
                    "Manos que ayudan a otros, ganadas cooperando con los demas. En el interior "
                            + "llevan grabado: Primero la vida, despues todo lo demas.",
                    List.of(
                            "+ 11 de vida maxima",
                            "+ 6% de resistencia fisica y a proyectiles",
                            "+ 3% de dano ligero",
                            "+ Set completo: +10% dano, +8% velocidad y salto, regenera vida y stamina"
                    ),
                    100,
                    "#7fb8ff",
                    7, LsgDimension.SOCIAL, "buff"
            ),
            new LsgReward(
                    "Armor_Oathsworn_Legs",
                    "Grebas del Juramento",
                    "Epica",
                    "Armadura",
                    "Grebas con vetas de luz azul.",
                    "Cada paso en la vida real te lleva mas lejos. Quien las forjo creia que el "
                            + "camino importa mas que el destino.",
                    List.of(
                            "+ 19 de vida maxima",
                            "+ 11% de resistencia fisica y a proyectiles",
                            "+ 4% de dano ligero",
                            "+ Set completo: +10% dano, +8% velocidad y salto, regenera vida y stamina"
                    ),
                    100,
                    "#7fb8ff",
                    8, LsgDimension.FISICA, "buff"
            )
    );

    /** Recompensa con ese rewardId, o null si no existe. */
    public static LsgReward byRewardId(int rewardId) {
        for (LsgReward r : REWARDS) {
            if (r.rewardId() == rewardId) return r;
        }
        return null;
    }
}
