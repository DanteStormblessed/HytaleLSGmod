package dev.hytalemodding.rewards;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Genera el cuerpo de {@code POST /videogames/{id}/mechanics/bulk} a partir de
 * {@link LsgRewardCatalog}: exactamente lo mismo que envía {@code /lsg sync}.
 * Lo usa la tarea {@code ./gradlew exportMechanics} para que un admin pueda registrar
 * las mecánicas sin abrir Hytale ({@code scripts/register-mechanics.ps1}).
 * <p>
 * No depende de clases de Hytale ni de Gson: se ejecuta fuera del servidor.
 */
public final class LsgMechanicsExport {

    private LsgMechanicsExport() {}

    public static void main(String[] args) throws IOException {
        if (args.length != 1) {
            System.err.println("Uso: LsgMechanicsExport <archivo-salida.json>");
            System.exit(2);
        }
        Path out = Path.of(args[0]);
        if (out.getParent() != null) Files.createDirectories(out.getParent());
        Files.writeString(out, toJson(), StandardCharsets.UTF_8);
        System.out.println("Mecanicas exportadas (" + LsgRewardCatalog.REWARDS.size() + ") -> " + out.toAbsolutePath());
    }

    static String toJson() {
        StringBuilder sb = new StringBuilder("{\n  \"mechanics\": [\n");
        for (int i = 0; i < LsgRewardCatalog.REWARDS.size(); i++) {
            LsgReward r = LsgRewardCatalog.REWARDS.get(i);
            sb.append("    {\n")
              .append("      \"name\": ").append(str(r.name())).append(",\n")
              .append("      \"description\": ").append(str(r.mechanicDescription())).append(",\n")
              .append("      \"type\": ").append(str(r.mechanicType())).append(",\n")
              .append("      \"options\": {\n")
              .append("        \"reward_id\": ").append(r.rewardId()).append(",\n")
              .append("        \"attribute_id\": ").append(r.dimension().getAttributeId()).append(",\n")
              .append("        \"cost_amount\": ").append(r.cost()).append(",\n")
              .append("        \"item_id\": ").append(str(r.itemId())).append("\n")
              .append("      }\n")
              .append("    }").append(i < LsgRewardCatalog.REWARDS.size() - 1 ? ",\n" : "\n");
        }
        return sb.append("  ]\n}\n").toString();
    }

    private static String str(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20 || c > 0x7e) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }
}
