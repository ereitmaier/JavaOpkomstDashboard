/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package nl.hjo.opkomst.model;

import nl.hjo.opkomst.db.DatabaseService.TrainingHistoryData;
import nl.hjo.opkomst.db.DatabaseService.TrainingHistoryData.PlayerHistory;

import java.time.LocalDate;
import java.util.*;

public class InjuryCalculator {

    private static final Set<String> INACTIVE_CODES = Set.of("N", "", "NAN", "NONE", "-");

    public record InjuredPlayerStats(
            int groupId,
            String firstName,
            int streakG,
            LocalDate sinceDate,
            int presentBefore,
            int possibleBefore,
            double pctBefore,
            int totalG,
            String rawLast8
    ) {
        public String getAttendanceBeforeText() {
            return presentBefore + "/" + possibleBefore;
        }

        public String getAttendanceBeforePctText() {
            return String.format("%.1f%%", pctBefore);
        }
    }

    public static Map<Integer, List<InjuredPlayerStats>> calculate(TrainingHistoryData data, int minStreak) {
        List<LocalDate> allDates = data.trainingDates();
        int totalTrainings = allDates.size();
        if (totalTrainings < minStreak) {
            return Collections.emptyMap();
        }

        List<LocalDate> lastNCheckDates = allDates.subList(totalTrainings - minStreak, totalTrainings);
        int last8Start = Math.max(0, totalTrainings - 8);
        List<LocalDate> last8Dates = allDates.subList(last8Start, totalTrainings);

        List<InjuredPlayerStats> results = new ArrayList<>();

        for (PlayerHistory p : data.players()) {
            // Controleer of de laatste N trainingen allemaal 'G' zijn
            boolean allG = true;
            for (LocalDate d : lastNCheckDates) {
                String st = p.statusByDate().getOrDefault(d, "O").trim().toUpperCase();
                if (!"G".equals(st)) {
                    allG = false;
                    break;
                }
            }

            if (!allG) {
                continue;
            }

            // Bepaal startindex van de aaneengesloten reeks 'G'
            int startIdx = totalTrainings;
            for (int i = totalTrainings - 1; i >= 0; i--) {
                String st = p.statusByDate().getOrDefault(allDates.get(i), "O").trim().toUpperCase();
                if ("G".equals(st)) {
                    startIdx = i;
                } else {
                    break;
                }
            }

            int streakG = totalTrainings - startIdx;
            LocalDate sinceDate = allDates.get(startIdx);

            // Opkomst tot aan het begin van de huidige blessurereeks
            int presentBefore = 0;
            int possibleBefore = 0;
            for (int i = 0; i < startIdx; i++) {
                String st = p.statusByDate().getOrDefault(allDates.get(i), "O").trim().toUpperCase();
                if (!INACTIVE_CODES.contains(st)) {
                    possibleBefore++;
                    if ("X".equals(st)) {
                        presentBefore++;
                    }
                }
            }
            double pctBefore = possibleBefore > 0 ? (presentBefore * 100.0 / possibleBefore) : 0.0;

            // Totaal aantal 'G' over het hele seizoen
            int totalG = 0;
            for (LocalDate d : allDates) {
                String st = p.statusByDate().getOrDefault(d, "O").trim().toUpperCase();
                if ("G".equals(st)) {
                    totalG++;
                }
            }

            // Rauwe statusreeks van de laatste 8 trainingen
            StringBuilder rawSb = new StringBuilder();
            for (LocalDate d : last8Dates) {
                String st = p.statusByDate().getOrDefault(d, "").trim().toUpperCase();
                rawSb.append("[").append(st.isEmpty() ? "-" : st).append("]");
            }

            results.add(new InjuredPlayerStats(
                    p.groupId(),
                    p.firstName(),
                    streakG,
                    sinceDate,
                    presentBefore,
                    possibleBefore,
                    pctBefore,
                    totalG,
                    rawSb.toString()
            ));
        }

        // Sorteer zoals in Python: Groep oplopend, Reeks G aflopend, Opkomst % voor blessure aflopend, Voornaam oplopend
        results.sort(Comparator
                .comparingInt(InjuredPlayerStats::groupId)
                .thenComparing(Comparator.comparingInt(InjuredPlayerStats::streakG).reversed())
                .thenComparing(Comparator.comparingDouble(InjuredPlayerStats::pctBefore).reversed())
                .thenComparing(InjuredPlayerStats::firstName, String.CASE_INSENSITIVE_ORDER));

        Map<Integer, List<InjuredPlayerStats>> grouped = new TreeMap<>();
        for (InjuredPlayerStats item : results) {
            grouped.computeIfAbsent(item.groupId(), k -> new ArrayList<>()).add(item);
        }
        return grouped;
    }
}