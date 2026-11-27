package dev.hytalemodding.models;

/**
 * Dimensiones humanas de LifeSync-Games. El orden de declaración es el orden
 * en que se muestran en la interfaz.
 */
public enum LsgDimension {

    FISICA(2, "Fisica", "fisic", "#ffaa33",
            "Atleta Incansable", "Tu cuerpo es tu mejor herramienta: dominas la actividad fisica."),
    MENTAL(4, "Mental", "ment", "#4fc8ff",
            "Erudito", "Tu mente es afilada: estudio, lectura y foco son tu fuerte."),
    SOCIAL(1, "Social", "soc", "#55e07a",
            "Embajador", "Brillas en comunidad y cooperando con los demas."),
    AFECTIVA(3, "Afectiva", "afect", "#ff6fae",
            "Guardian del Bienestar", "Cuidas tu descanso y equilibrio emocional.");

    private final int attributeId;
    private final String uiKey;
    private final String nameMatcher;
    private final String color;
    private final String title;
    private final String titleDescription;

    LsgDimension(int attributeId, String uiKey, String nameMatcher, String color, String title, String titleDescription) {
        this.attributeId = attributeId;
        this.uiKey = uiKey;
        this.nameMatcher = nameMatcher;
        this.color = color;
        this.title = title;
        this.titleDescription = titleDescription;
    }

    public int getAttributeId() { return attributeId; }
    /** Prefijo usado en los IDs de la UI (#FisicaFill, #ShowFisicaValue, ...). */
    public String getUiKey() { return uiKey; }
    public String getDisplayName() { return "Dimension " + uiKey; }
    public String getColor() { return color; }
    public String getTitle() { return title; }
    public String getTitleDescription() { return titleDescription; }

    /**
     * Resuelve la dimensión de un registro de puntos de la API, primero por nombre
     * y, si no coincide, por id de atributo.
     */
    public static LsgDimension fromPoints(PlayerAttributePoints p) {
        String name = p.getAttributeName() != null ? p.getAttributeName().toLowerCase() : "";
        for (LsgDimension d : values()) {
            if (!name.isEmpty() && name.contains(d.nameMatcher)) return d;
        }
        for (LsgDimension d : values()) {
            if (d.attributeId == p.getAttributeId()) return d;
        }
        return null;
    }
}
