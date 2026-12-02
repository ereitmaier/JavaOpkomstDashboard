package nl.hjo.opkomst.model;

/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */

/**
 *
 * @author ericreitmaier
 */

import nl.hjo.opkomst.db.DatabaseService.TrainingHistoryData;
import nl.hjo.opkomst.db.DatabaseService.TrainingHistoryData.PlayerHistory;

import java.time.LocalDate;
import java.util.*;

public class FitnessCalculator {

    private static final Set<String> INACTIVE_CODES = Set.of("N", "", "NAN", "NONE", "-");

    public record PlayerFitnessStats(
            String firstName,
            int groupId,
            int totalPresent,
            int totalPossible,
            int lastNPresent,
            List<Boolean> lastNFlags,
            List<Double> periodScores,
            List<Double> cumulativeScores,
            double totalWeightedScore,
            double weightedPct
    ) {}

    public record GroupFitnessReport(
            int groupId,
            int totalSeasonTrainings,
            int effectiveLastN,
            List<LocalDate> lastNDates,
            int numPeriods,
            List<Integer> weights,
            double maxWeightedScore,
            List<PlayerFitnessStats> players,
            long countAbove80,
            long countAbove50,
            long countBelow50
    ) {}

    public static List<GroupFitnessReport> calculate(TrainingHistoryData data, int lastN, int periodSize) {
        List<LocalDate> allDates = data.trainingDates();
        int totalSeason = allDates.size();
        int effLastN = Math.min(lastN, totalSeason);
        List<LocalDate> lastNDates = effLastN > 0
                ? allDates.subList(totalSeason - effLastN, totalSeason)
                : List.of();

        int numPeriods = periodSize > 0 ? totalSeason / periodSize : 0;
        List<List<LocalDate>> periods = new ArrayList<>();
        for (int i = 0; i < numPeriods; i++) {
            periods.add(allDates.subList(i * periodSize, (i + 1) * periodSize));
        }

        List<Integer> weights = new ArrayList<>();
        double maxWeightedScore = 0.0;
        for (int i = 0; i < numPeriods; i++) {
            int w = (i + 1) * numPeriods;
            weights.add(w);
            maxWeightedScore += w;
        }

        Map<Integer, List<PlayerHistory>> byGroup = new TreeMap<>();
        for (PlayerHistory p : data.players()) {
            byGroup.computeIfAbsent(p.groupId(), k -> new ArrayList<>()).add(p);
        }

        List<GroupFitnessReport> reports = new ArrayList<>();
        final double finalMaxScore = maxWeightedScore;

        byGroup.forEach((grpId, grpPlayers) -> {
            List<PlayerFitnessStats> statsList = new ArrayList<>();
            long above80 = 0;
            long above50 = 0;
            long below50 = 0;

            for (PlayerHistory p : grpPlayers) {
                int present = 0;
                int possible = 0;
                for (LocalDate d : allDates) {
                    String st = p.statusByDate().getOrDefault(d, "O").trim().toUpperCase();
                    if ("X".equals(st)) present++;
                    if (!INACTIVE_CODES.contains(st)) possible++;
                }

                double pct = possible > 0 ? (present * 100.0 / possible) : 0.0;
                if (pct >= 80.0) above80++;
                if (pct >= 50.0) above50++;
                else below50++;

                int lastNCount = 0;
                List<Boolean> flags = new ArrayList<>();
                for (LocalDate d : lastNDates) {
                    boolean isX = "X".equalsIgnoreCase(p.statusByDate().getOrDefault(d, "O").trim());
                    if (isX) lastNCount++;
                    flags.add(isX);
                }

                List<Double> pScores = new ArrayList<>();
                List<Double> cumScores = new ArrayList<>();
                double running = 0.0;
                for (int i = 0; i < numPeriods; i++) {
                    List<LocalDate> pDates = periods.get(i);
                    long pPresent = pDates.stream()
                            .filter(d -> "X".equalsIgnoreCase(p.statusByDate().getOrDefault(d, "O").trim()))
                            .count();
                    double score = ((double) pPresent / pDates.size()) * weights.get(i);
                    pScores.add(score);
                    running += score;
                    cumScores.add(running);
                }

                double wPct = finalMaxScore > 0 ? (running / finalMaxScore) * 100.0 : 0.0;

                statsList.add(new PlayerFitnessStats(
                        p.firstName(), grpId, present, possible,
                        lastNCount, flags, pScores, cumScores, running, wPct
                ));
            }

            statsList.sort(Comparator.comparing(PlayerFitnessStats::firstName, String.CASE_INSENSITIVE_ORDER));

            reports.add(new GroupFitnessReport(
                    grpId, totalSeason, effLastN, lastNDates,
                    numPeriods, weights, finalMaxScore, statsList,
                    above80, above50, below50
            ));
        });

        return reports;
    }
}