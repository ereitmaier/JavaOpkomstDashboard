package nl.hjo.opkomst.ui;

import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import nl.hjo.opkomst.db.DatabaseService.TrainingHistoryData;
import nl.hjo.opkomst.db.DatabaseService.TrainingHistoryData.PlayerHistory;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class TotalOverview extends BorderPane {

    private final TrainingHistoryData historyData;
    private final LocalDate upToDate;
    private final RadioButton rbStackedBar;
    private final RadioButton rbLine;
    private final VBox contentContainer;
    private final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private final DateTimeFormatter shortDtf = DateTimeFormatter.ofPattern("dd-MM");

    public TotalOverview(TrainingHistoryData historyData, LocalDate upToDate) {
        this.historyData = historyData;
        this.upToDate = upToDate;

        // --- Werkbalk bovenaan ---
        ToggleGroup chartTypeGroup = new ToggleGroup();
        rbStackedBar = new RadioButton("Staafdiagram (gestapeld)");
        rbStackedBar.setToggleGroup(chartTypeGroup);
        rbStackedBar.setSelected(true);

        rbLine = new RadioButton("Lijngrafiek (totaal + groepen)");
        rbLine.setToggleGroup(chartTypeGroup);

        chartTypeGroup.selectedToggleProperty().addListener((obs, o, n) -> refreshView());

        Button copyBtn = new Button("📋 Kopieer voor WhatsApp");
        copyBtn.setOnAction(e -> copyToClipboard(copyBtn));

        HBox toolbar = new HBox(12,
                new Label("Grafiektype:"), rbStackedBar, rbLine,
                new Separator(Orientation.VERTICAL),
                copyBtn
        );
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(0, 0, 10, 0));
        setTop(toolbar);

        contentContainer = new VBox(16);
        contentContainer.setPadding(new Insets(4, 8, 8, 4));

        ScrollPane scrollPane = new ScrollPane(contentContainer);
        scrollPane.setFitToWidth(true);
        setCenter(scrollPane);

        refreshView();
    }

    private void refreshView() {
        contentContainer.getChildren().clear();

        if (historyData == null || historyData.trainingDates().isEmpty()) {
            contentContainer.getChildren().add(
                    new Label("Geen trainingshistorie beschikbaar tot en met " + upToDate.format(dtf) + ".")
            );
            return;
        }

        List<LocalDate> dates = historyData.trainingDates();
        List<PlayerHistory> players = historyData.players();

        // Bereken aantallen 'X' per datum
        Map<LocalDate, Integer> totalCounts = new LinkedHashMap<>();
        Map<LocalDate, Integer> grp1Counts = new LinkedHashMap<>();
        Map<LocalDate, Integer> grp2Counts = new LinkedHashMap<>();

        int sumTotal = 0;
        int sumGrp1 = 0;
        int sumGrp2 = 0;

        for (LocalDate dt : dates) {
            int g1 = 0;
            int g2 = 0;
            for (PlayerHistory p : players) {
                String st = p.statusByDate().getOrDefault(dt, "O");
                if ("X".equalsIgnoreCase(st)) {
                    if (p.groupId() == 1) g1++;
                    else if (p.groupId() == 2) g2++;
                }
            }
            int tot = g1 + g2;
            grp1Counts.put(dt, g1);
            grp2Counts.put(dt, g2);
            totalCounts.put(dt, tot);

            sumGrp1 += g1;
            sumGrp2 += g2;
            sumTotal += tot;
        }

        int n = dates.size();
        Label infoLabel = new Label(String.format(
                "Peildatum t/m %s  •  %d trainingen  •  Gemiddeld aanwezig ('X'): %.1f totaal (Groep 1: %.1f | Groep 2: %.1f)",
                upToDate.format(dtf),
                n,
                (double) sumTotal / n,
                (double) sumGrp1 / n,
                (double) sumGrp2 / n
        ));
        infoLabel.setStyle("-fx-text-fill: #555555; -fx-font-style: italic;");
        contentContainer.getChildren().add(infoLabel);

        // Kies grafiektype
        XYChart<String, Number> chart = rbStackedBar.isSelected()
                ? createStackedBarChart(dates, grp1Counts, grp2Counts, totalCounts)
                : createLineChart(dates, grp1Counts, grp2Counts, totalCounts);

        chart.setPrefHeight(460);
        chart.setAnimated(false);
        contentContainer.getChildren().add(chart);
    }

    private StackedBarChart<String, Number> createStackedBarChart(
            List<LocalDate> dates,
            Map<LocalDate, Integer> grp1Counts,
            Map<LocalDate, Integer> grp2Counts,
            Map<LocalDate, Integer> totalCounts
    ) {
        CategoryAxis xAxis = new CategoryAxis();
        xAxis.setLabel("Trainingsdatum");

        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("Aantal speelsters ('X')");
        yAxis.setTickUnit(2);
        yAxis.setMinorTickVisible(false);

        StackedBarChart<String, Number> chart = new StackedBarChart<>(xAxis, yAxis);
        chart.setTitle("Opkomst ('X') per training — Groep 1 + Groep 2 = Totaal");
        chart.setLegendSide(javafx.geometry.Side.TOP);

        XYChart.Series<String, Number> sGrp1 = new XYChart.Series<>();
        sGrp1.setName("Groep 1");

        XYChart.Series<String, Number> sGrp2 = new XYChart.Series<>();
        sGrp2.setName("Groep 2");

        for (LocalDate dt : dates) {
            String label = dt.format(shortDtf);
            XYChart.Data<String, Number> d1 = new XYChart.Data<>(label, grp1Counts.get(dt));
            XYChart.Data<String, Number> d2 = new XYChart.Data<>(label, grp2Counts.get(dt));
            sGrp1.getData().add(d1);
            sGrp2.getData().add(d2);
        }

        chart.getData().addAll(sGrp1, sGrp2);

        // Tooltips met exacte aantallen en totaal op de balken zetten
        for (int i = 0; i < dates.size(); i++) {
            LocalDate dt = dates.get(i);
            String tipText = String.format(
                    "%s\nTotaal 'X': %d\n• Groep 1: %d\n• Groep 2: %d",
                    dt.format(dtf), totalCounts.get(dt), grp1Counts.get(dt), grp2Counts.get(dt)
            );
            installTooltip(sGrp1.getData().get(i), tipText);
            installTooltip(sGrp2.getData().get(i), tipText);
        }

        return chart;
    }

    private LineChart<String, Number> createLineChart(
            List<LocalDate> dates,
            Map<LocalDate, Integer> grp1Counts,
            Map<LocalDate, Integer> grp2Counts,
            Map<LocalDate, Integer> totalCounts
    ) {
        CategoryAxis xAxis = new CategoryAxis();
        xAxis.setLabel("Trainingsdatum");

        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("Aantal speelsters ('X')");
        yAxis.setMinorTickVisible(false);

        LineChart<String, Number> chart = new LineChart<>(xAxis, yAxis);
        chart.setTitle("Opkomst ('X') per training — Totaal & per groep");
        chart.setLegendSide(javafx.geometry.Side.TOP);

        XYChart.Series<String, Number> sTotal = new XYChart.Series<>();
        sTotal.setName("Totaal");

        XYChart.Series<String, Number> sGrp1 = new XYChart.Series<>();
        sGrp1.setName("Groep 1");

        XYChart.Series<String, Number> sGrp2 = new XYChart.Series<>();
        sGrp2.setName("Groep 2");

        for (LocalDate dt : dates) {
            String label = dt.format(shortDtf);
            sTotal.getData().add(new XYChart.Data<>(label, totalCounts.get(dt)));
            sGrp1.getData().add(new XYChart.Data<>(label, grp1Counts.get(dt)));
            sGrp2.getData().add(new XYChart.Data<>(label, grp2Counts.get(dt)));
        }

        chart.getData().addAll(sTotal, sGrp1, sGrp2);

        for (int i = 0; i < dates.size(); i++) {
            LocalDate dt = dates.get(i);
            String tipText = String.format(
                    "%s\nTotaal 'X': %d\n• Groep 1: %d\n• Groep 2: %d",
                    dt.format(dtf), totalCounts.get(dt), grp1Counts.get(dt), grp2Counts.get(dt)
            );
            installTooltip(sTotal.getData().get(i), tipText);
            installTooltip(sGrp1.getData().get(i), tipText);
            installTooltip(sGrp2.getData().get(i), tipText);
        }

        return chart;
    }

    private void installTooltip(XYChart.Data<String, Number> data, String text) {
        Tooltip tooltip = new Tooltip(text);
        tooltip.setShowDelay(Duration.millis(150));
        if (data.getNode() != null) {
            Tooltip.install(data.getNode(), tooltip);
        } else {
            data.nodeProperty().addListener((obs, oldNode, newNode) -> {
                if (newNode != null) {
                    Tooltip.install(newNode, tooltip);
                }
            });
        }
    }

    private void copyToClipboard(Button btn) {
        if (historyData == null || historyData.trainingDates().isEmpty()) {
            return;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("📈 *Opkomstoverzicht per training ('X')*\n");
        sb.append("_Peildatum t/m: ").append(upToDate.format(dtf)).append("_\n\n");

        List<LocalDate> dates = historyData.trainingDates();
        List<PlayerHistory> players = historyData.players();

        for (LocalDate dt : dates) {
            int g1 = 0, g2 = 0;
            for (PlayerHistory p : players) {
                if ("X".equalsIgnoreCase(p.statusByDate().getOrDefault(dt, "O"))) {
                    if (p.groupId() == 1) g1++;
                    else if (p.groupId() == 2) g2++;
                }
            }
            sb.append("• ").append(dt.format(dtf))
              .append(": *").append(g1 + g2).append("* totaal")
              .append(" (Gr1: ").append(g1).append(" | Gr2: ").append(g2).append(")\n");
        }

        ClipboardContent content = new ClipboardContent();
        content.putString(sb.toString().trim());
        Clipboard.getSystemClipboard().setContent(content);

        String orig = btn.getText();
        btn.setText("✅ Gekopieerd!");
        PauseTransition pause = new PauseTransition(Duration.seconds(2));
        pause.setOnFinished(e -> btn.setText(orig));
        pause.play();
    }
}