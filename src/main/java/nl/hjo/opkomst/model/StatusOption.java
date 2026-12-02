package nl.hjo.opkomst.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class StatusOption {
    private final String code;
    private final String label;
    private final int sortOrder;

    public StatusOption(String code, String label, int sortOrder) {
        this.code = code;
        this.label = label;
        this.sortOrder = sortOrder;
    }

    public String getCode() { return code; }
    public String getLabel() { return label; }
    public int getSortOrder() { return sortOrder; }

    @Override
    public String toString() {
        return label;
    }

    private static final Map<String, StatusOption> STATUS_MAP = new LinkedHashMap<>();

    static {
        add("B",       "🟢 Bevestigd (B)", 1);
        add("X",       "🟢 Werkelijk aanwezig (X)", 2);
        add("S1",      "🔵 Geselecteerd Vr1 (S1)", 3);
        add("S2",      "🟡 Geselecteerd Vr2 (S2)", 4);
        add("S1 / S2", "🔵🟡 Geselecteerd Vr1 & Vr2 (S1 / S2)", 5);
        add("T",       "🟠 Twijfel (T)", 6);
        add("W",       "💼 Werk / School (W)", 7);
        add("Z",       "🤒 Ziek (Z)", 8);
        add("V",       "✈️ Vakantie (V)", 9);
        add("G",       "🏥 Geblesseerd (G)", 10);
        add("ZW",      "🤰 Zwanger (ZW)", 11);
        add("A",       "❌ Afwezig (A)", 12);
        add("O",       "❓ Onbekend / Niet ingevuld (O)", 13);
        add("H",       "🩹 Herstel", 14);
    }

    private static void add(String code, String label, int order) {
        STATUS_MAP.put(code, new StatusOption(code, label, order));
    }

    public static StatusOption fromCode(String code) {
        if (code == null) return STATUS_MAP.get("O");
        // Vangt zowel "S1 / S2" als eventuele varianten zonder spaties ("S1/S2") op
        String normalized = code.trim();
        if ("S1/S2".equalsIgnoreCase(normalized)) {
            normalized = "S1 / S2";
        }
        return STATUS_MAP.getOrDefault(normalized, STATUS_MAP.get("O"));
    }

    public static List<StatusOption> getAllOptions() {
        return List.copyOf(STATUS_MAP.values());
    }
}