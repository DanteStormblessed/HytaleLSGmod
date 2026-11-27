package dev.hytalemodding.session;

/** Cómo inició sesión el jugador en LifeSync-Games. */
public enum LsgConnectionMode {

    /** Login con usuario y contraseña desde la interfaz del mod (servicios configurados en AuthUrl/CoreApiUrl). */
    MOD,

    /**
     * Vinculado a LSG Client: usa la sesión de la app de escritorio (API local en AppApiUrl)
     * y recibe los canjes hechos en el panel F3 a través del adaptador de recompensas.
     */
    APP
}
