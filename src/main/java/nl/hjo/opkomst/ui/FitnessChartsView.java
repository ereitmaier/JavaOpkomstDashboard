/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
    package nl.hjo.opkomst.ui;

import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import javafx.stage.FileChooser;
import nl.hjo.opkomst.db.DatabaseService.TrainingHistoryData;
import nl.hjo.opkomst.model.FitnessCalculator;
import nl.hjo.opkomst.model.FitnessCalculator.GroupFitnessReport;
import nl.hjo.opkomst.model.FitnessCalculator.PlayerFitnessStats;
import nl.hjo.opkomst.util.UiHelper;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

public class FitnessChartsView extends BorderPane {

    private final TrainingHistoryData historyData;
    private final LocalDate upToDate;
    private final Spinner<Integer> lastNSpinner;
    private final Spinner<Integer> periodSizeSpinner;
    private final TabPane chartTabs;

    private static final String[] PERIOD_COLORS = {
            "#a6cee3", "#1f78b4", "#b2df8a", "#33a02c", "#fb9a99", "#e31a1c"
    };

    public FitnessChartsView(TrainingHistoryData historyData, LocalDate upToDate) {
        this.historyData = historyData;
        this.upToDate = upToDate;

        // Werkbalk met instellingen en PNG-export
        lastNSpinner = new Spinner<>(1, 30, 8);
        lastNSpinner.setPrefWidth(70);
        lastNSpinner.valueProperty().addListener((obs, o, n) -> rebuildCharts());

        periodSizeSpinner = new Spinner<>(2, 12, 4);
        periodSizeSpinner.setPrefWidth(70);
        periodSizeSpinner.valueProperty().addListener((obs, o, n) -> rebuildCharts());

        Button exportPngBtn = new Button("📸 Exporteer huidige grafiek (PNG)");
        exportPngBtn.setOnAction(e -> exportCurrentTabToPng());

        HBox toolbar = new HBox(12,
                new Label("Laatste N trainingen:"), lastNSpinner,
                new Label("Periodegrootte (P):"), periodSizeSpinner,
                new Separator(javafx.geometry.Orientation.VERTICAL),
                exportPngBtn
        );
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(0, 0, 8, 0));
        setTop(toolbar);

        chartTabs = new TabPane();
        chartTabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        setCenter(chartTabs);

        rebuildCharts();
    }

    private void rebuildCharts() {
        int selectedTab = chartTabs.getSelectionModel().getSelectedIndex();
        chartTabs.getTabs().clear();

        if (historyData == null || historyData.trainingDates().isEmpty()) {
            chartTabs.getTabs().add(new Tab("Geen data", new Label("Geen trainingen gevonden tot en met deze datum.")));
            return;
        }

        int lastN = lastNSpinner.getValue();
        int periodSize = periodSizeSpinner.getValue();
        List<GroupFitnessReport> reports = FitnessCalculator.calculate(historyData, lastN, periodSize);

        chartTabs.getTabs().addAll(
                new Tab("📊 1. Geblokte Aanwezigheid", wrapInScroll(buildBlockedAttendanceTab(reports))),
                new Tab("📈 2. Histogram Laatste " + lastN, wrapInScroll(buildHistogramTab(reports))),
                new Tab("📉 3. Gewogen Scoreverloop", wrapInScroll(buildWeightedLineTab(reports))),
                new Tab("🧱 4. Gestapelde Fitheidsscore", wrapInScroll(buildStackedScoreTab(reports)))
        );

        if (selectedTab >= 0 && selectedTab < chartTabs.getTabs().size()) {
            chartTabs.getSelectionModel().select(selectedTab);
        }
    }

    private ScrollPane wrapInScroll(Node content) {
        ScrollPane sp = new ScrollPane(content);
        sp.setFitToWidth(true);
        sp.setStyle("-fx-background-color: white;");
        return sp;
    }

    // =========================================================================
    // GRAFIEK 1: Geblokte aanwezigheidsgrafiek (Blauwe balk + Gele blokjes)
    // =========================================================================
    private Node buildBlockedAttendanceTab(List<GroupFitnessReport> reports) {
        VBox box = new VBox(20);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: white;");

        for (GroupFitnessReport rep : reports) {
            VBox groupCard = new VBox(8);

            Label title = new Label("Aanwezigheid — Groep " + rep.groupId()
                    + " (Totaal trainingen: " + rep.totalSeasonTrainings() + ")");
            title.getStyleClass().add("section-title");

            Canvas canvas = drawBlockedCanvas(rep);

            Label statsLbl = new Label(String.format(
                    "Statistieken Groep %d (%d speelsters):   🟢 ≥ 80%% aanwezig: %d   |   🟠 ≥ 50%% aanwezig: %d   |   🔴 < 50%% aanwezig: %d",
                    rep.groupId(), rep.players().size(),
                    rep.countAbove80(), rep.countAbove50(), rep.countBelow50()
            ));
            statsLbl.setStyle("-fx-background-color: #f4f6f9; -fx-padding: 8; -fx-background-radius: 5; -fx-font-weight: bold;");

            groupCard.getChildren().addAll(title, canvas, statsLbl);
            box.getChildren().add(groupCard);
        }
        return box;
    }

    private Canvas drawBlockedCanvas(GroupFitnessReport rep) {
        int totalSeason = Math.max(1, rep.totalSeasonTrainings());
        int lastN = rep.effectiveLastN();
        List<PlayerFitnessStats> players = rep.players();

        double leftMargin = 130;
        double rightMargin = 45;
        double topMargin = 35;
        double bottomMargin = 35;
        double rowHeight = 32;
        double barHeight = 18;
        double chartWidth = 650;

        double width = leftMargin + chartWidth + rightMargin;
        double height = topMargin + (players.size() * rowHeight) + bottomMargin;

        Canvas canvas = new Canvas(width, height);
        GraphicsContext gc = canvas.getGraphicsContext2D();

        gc.setFill(Color.WHITE);
        gc.fillRect(0, 0, width, height);

        double unitW = chartWidth / totalSeason;
        double chartBottom = topMargin + players.size() * rowHeight;

        // 50% en 80% normlijnen
        double norm50 = 0.50 * totalSeason;
        double norm80 = 0.80 * totalSeason;
        double x50 = leftMargin + norm50 * unitW;
        double x80 = leftMargin + norm80 * unitW;

        gc.setLineWidth(1.8);
        gc.setLineDashes(6, 4);

        gc.setStroke(Color.web("#ff7f0e"));
        gc.strokeLine(x50, topMargin - 5, x50, chartBottom);
        gc.setFill(Color.web("#ff7f0e"));
        gc.setFont(Font.font("System", FontWeight.BOLD, 11));
        gc.setTextAlign(TextAlignment.CENTER);
        gc.fillText(String.format("50%% (%.1f)", norm50), x50, topMargin - 10);

        gc.setStroke(Color.web("#2ca02c"));
        gc.strokeLine(x80, topMargin - 5, x80, chartBottom);
        gc.setFill(Color.web("#2ca02c"));
        gc.fillText(String.format("80%% (%.1f)", norm80), x80, topMargin - 10);

        gc.setLineDashes(null);

        // Speelsters + balken
        for (int i = 0; i < players.size(); i++) {
            PlayerFitnessStats p = players.get(i);
            double yCenter = topMargin + i * rowHeight + (rowHeight / 2.0);
            double yBar = yCenter - (barHeight / 2.0);

            // Naam links
            gc.setFill(Color.BLACK);
            gc.setFont(Font.font("System", FontWeight.BOLD, 12));
            gc.setTextAlign(TextAlignment.RIGHT);
            gc.fillText(p.firstName(), leftMargin - 10, yCenter + 4);

            // Blauwe hoofdbalk
            double blueW = p.totalPresent() * unitW;
            gc.setFill(Color.web("#2b66f6"));
            gc.fillRect(leftMargin, yBar, blueW, barHeight);

            // Gele blokjes voor laatste N trainingen
            for (int j = 0; j < p.lastNFlags().size(); j++) {
                if (p.lastNFlags().get(j)) {
                    double bx = leftMargin + (j * unitW);
                    gc.setFill(Color.web("#f3c642"));
                    gc.fillRect(bx, yBar, unitW, barHeight);
                    gc.setStroke(Color.web("#2b66f6"));
                    gc.setLineWidth(0.8);
                    gc.strokeRect(bx, yBar, unitW, barHeight);
                }
            }

            // Aantallabel op of naast de balk
            String lbl = p.totalPossible() < totalSeason
                    ? p.totalPresent() + "/" + p.totalPossible()
                    : String.valueOf(p.totalPresent());
            gc.setFont(Font.font("System", FontWeight.BOLD, 11));
            if (p.totalPresent() > 0 && blueW > 24) {
                gc.setFill(Color.BLACK);
                gc.setTextAlign(TextAlignment.RIGHT);
                gc.fillText(lbl, leftMargin + blueW - 5, yCenter + 4);
            } else {
                gc.setFill(Color.web("#2b66f6"));
                gc.setTextAlign(TextAlignment.LEFT);
                gc.fillText(lbl, leftMargin + blueW + 5, yCenter + 4);
            }
        }

        // Zwarte scheidingslijnen (0, Laatste N, Totaal)
        gc.setStroke(Color.BLACK);
        gc.setLineWidth(2.0);
        gc.strokeLine(leftMargin, topMargin - 5, leftMargin, chartBottom);
        double xLastN = leftMargin + lastN * unitW;
        gc.strokeLine(xLastN, topMargin - 5, xLastN, chartBottom);
        double xEnd = leftMargin + chartWidth;
        gc.strokeLine(xEnd, topMargin - 5, xEnd, chartBottom);
        gc.strokeLine(leftMargin, chartBottom, xEnd, chartBottom);

        gc.setFill(Color.BLACK);
        gc.setFont(Font.font("System", FontWeight.BOLD, 12));
        gc.setTextAlign(TextAlignment.CENTER);
        gc.fillText(String.valueOf(totalSeason), xEnd, topMargin - 10);
        gc.fillText("Laatste " + lastN + " trainingen", leftMargin + (lastN * unitW) / 2.0, chartBottom + 20);
        gc.fillText("Totaal aantal trainingen (" + totalSeason + ")", leftMargin + chartWidth / 2.0, chartBottom + 20);

        return canvas;
    }

    // =========================================================================
    // GRAFIEK 2: Histogram Laatste N trainingen per groep
    // =========================================================================
    private Node buildHistogramTab(List<GroupFitnessReport> reports) {
        HBox row = new HBox(20);
        row.setPadding(new Insets(12));
        row.setStyle("-fx-background-color: white;");

        String[] colors = {"#2b66f6", "#2ca02c"};

        for (int idx = 0; idx < reports.size(); idx++) {
            GroupFitnessReport rep = reports.get(idx);
            int lastN = rep.effectiveLastN();

            CategoryAxis xAxis = new CategoryAxis();
            xAxis.setLabel("Aantal bezochte trainingen (van laatste " + lastN + ")");

            NumberAxis yAxis = new NumberAxis();
            yAxis.setLabel("Aantal speelsters");
            yAxis.setTickUnit(1);
            yAxis.setMinorTickVisible(false);

            BarChart<String, Number> chart = new BarChart<>(xAxis, yAxis);
            chart.setTitle("Groep " + rep.groupId() + " (" + rep.players().size() + " speelsters)");
            chart.setLegendVisible(false);
            chart.setAnimated(false);
            chart.setPrefWidth(500);
            chart.setPrefHeight(420);

            XYChart.Series<String, Number> series = new XYChart.Series<>();
            for (int k = 0; k <= lastN; k++) {
                final int target = k;
                long count = rep.players().stream().filter(p -> p.lastNPresent() == target).count();
                series.getData().add(new XYChart.Data<>(k + "/" + lastN, count));
            }
            chart.getData().add(series);

            String barColor = colors[idx % colors.length];
            for (XYChart.Data<String, Number> d : series.getData()) {
                if (d.getNode() != null) {
                    d.getNode().setStyle("-fx-bar-fill: " + barColor + ";");
                }
            }

            double avg = rep.players().stream().mapToInt(PlayerFitnessStats::lastNPresent).average().orElse(0.0);
            DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd-MM");
            String rangeStr = rep.lastNDates().isEmpty() ? ""
                    : " (" + rep.lastNDates().get(0).format(dtf) + " t/m "
                    + rep.lastNDates().get(rep.lastNDates().size() - 1).format(dtf) + ")";

            Label avgLbl = new Label(String.format("Gemiddelde Groep %d: %.1f / %d%s", rep.groupId(), avg, lastN, rangeStr));
            avgLbl.setStyle("-fx-font-weight: bold; -fx-text-fill: #ff7f0e;");

            VBox card = new VBox(6, chart, avgLbl);
            card.setAlignment(Pos.CENTER);
            row.getChildren().add(card);
        }
        return row;
    }

    // =========================================================================
    // GRAFIEK 3: Cumulatief gewogen scoreverloop vs. Ideaallijn
    // =========================================================================
    private Node buildWeightedLineTab(List<GroupFitnessReport> reports) {
        VBox box = new VBox(20);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: white;");

        for (GroupFitnessReport rep : reports) {
            if (rep.numPeriods() == 0) {
                box.getChildren().add(new Label("Te weinig trainingen voor periodeblokken in Groep " + rep.groupId()));
                continue;
            }

            CategoryAxis xAxis = new CategoryAxis();
            xAxis.setLabel("Trainingsperiode");
            NumberAxis yAxis = new NumberAxis(0, rep.maxWeightedScore() + 2, Math.max(1, Math.round(rep.maxWeightedScore() / 5.0)));
            yAxis.setLabel("Cumulatieve Score (Max = " + (int) rep.maxWeightedScore() + ")");

            LineChart<String, Number> lineChart = new LineChart<>(xAxis, yAxis);
            lineChart.setTitle("Cumulatief Gewogen Scoreverloop — Groep " + rep.groupId());
            lineChart.setAnimated(false);
            lineChart.setPrefHeight(430);

            // Ideaallijn (100%)
            XYChart.Series<String, Number> idealSeries = new XYChart.Series<>();
            idealSeries.setName("Ideaal (100%)");
            idealSeries.getData().add(new XYChart.Data<>("Start", 0));
            double cumIdeal = 0;
            for (int i = 0; i < rep.numPeriods(); i++) {
                cumIdeal += rep.weights().get(i);
                idealSeries.getData().add(new XYChart.Data<>("P" + (i + 1) + " (×" + rep.weights().get(i) + ")", cumIdeal));
            }
            lineChart.getData().add(idealSeries);
            if (idealSeries.getNode() != null) {
                idealSeries.getNode().setStyle("-fx-stroke: black; -fx-stroke-width: 2.5px; -fx-stroke-dash-array: 6 4;");
            }

            // Speelsters gesorteerd op hoogste eindscore
            List<PlayerFitnessStats> sorted = rep.players().stream()
                    .sorted(Comparator.comparingDouble(PlayerFitnessStats::totalWeightedScore).reversed())
                    .toList();

            for (PlayerFitnessStats p : sorted) {
                XYChart.Series<String, Number> s = new XYChart.Series<>();
                s.setName(String.format("%s (%.0f%%)", p.firstName(), p.weightedPct()));
                s.getData().add(new XYChart.Data<>("Start", 0));
                for (int i = 0; i < rep.numPeriods(); i++) {
                    String xLbl = "P" + (i + 1) + " (×" + rep.weights().get(i) + ")";
                    s.getData().add(new XYChart.Data<>(xLbl, p.cumulativeScores().get(i)));
                }
                lineChart.getData().add(s);
            }

            box.getChildren().add(lineChart);
        }
        return box;
    }

    // =========================================================================
    // GRAFIEK 4: Gestapelde gewogen fitheidsscore per speler
    // =========================================================================
    private Node buildStackedScoreTab(List<GroupFitnessReport> reports) {
        HBox row = new HBox(24);
        row.setPadding(new Insets(12));
        row.setStyle("-fx-background-color: white;");

        for (GroupFitnessReport rep : reports) {
            if (rep.numPeriods() == 0) {
                row.getChildren().add(new Label("Te weinig trainingen voor Groep " + rep.groupId()));
                continue;
            }

            // Oplopend gesorteerd zoals in Python (hoogste bovenaan)
            List<PlayerFitnessStats> sorted = rep.players().stream()
                    .sorted(Comparator.comparingDouble(PlayerFitnessStats::totalWeightedScore))
                    .toList();

            double leftMargin = 115;
            double rightMargin = 55;
            double topMargin = 35;
            double bottomMargin = 55;
            double rowHeight = 28;
            double barHeight = 18;
            double chartWidth = 360;

            double width = leftMargin + chartWidth + rightMargin;
            double height = topMargin + (sorted.size() * rowHeight) + bottomMargin;

            Canvas canvas = new Canvas(width, height);
            GraphicsContext gc = canvas.getGraphicsContext2D();
            gc.setFill(Color.WHITE);
            gc.fillRect(0, 0, width, height);

            double maxScore = Math.max(1.0, rep.maxWeightedScore());
            double unitW = chartWidth / maxScore;
            double chartBottom = topMargin + sorted.size() * rowHeight;

            // 80% normlijn
            double x80 = leftMargin + (0.8 * maxScore) * unitW;
            gc.setStroke(Color.GREEN);
            gc.setLineWidth(1.5);
            gc.setLineDashes(5, 4);
            gc.strokeLine(x80, topMargin - 5, x80, chartBottom);
            gc.setLineDashes(null);
            gc.setFill(Color.GREEN);
            gc.setFont(Font.font("System", FontWeight.BOLD, 10));
            gc.setTextAlign(TextAlignment.CENTER);
            gc.fillText("Norm 80%", x80, topMargin - 10);

            for (int i = 0; i < sorted.size(); i++) {
                PlayerFitnessStats p = sorted.get(i);
                double yCenter = topMargin + i * rowHeight + (rowHeight / 2.0);
                double yBar = yCenter - (barHeight / 2.0);

                gc.setFill(Color.BLACK);
                gc.setFont(Font.font("System", FontWeight.BOLD, 11));
                gc.setTextAlign(TextAlignment.RIGHT);
                gc.fillText(p.firstName(), leftMargin - 8, yCenter + 4);

                double curX = leftMargin;
                for (int periodIdx = 0; periodIdx < p.periodScores().size(); periodIdx++) {
                    double segW = p.periodScores().get(periodIdx) * unitW;
                    gc.setFill(Color.web(PERIOD_COLORS[periodIdx % PERIOD_COLORS.length]));
                    gc.fillRect(curX, yBar, segW, barHeight);
                    gc.setStroke(Color.WHITE);
                    gc.setLineWidth(1.0);
                    gc.strokeRect(curX, yBar, segW, barHeight);
                    curX += segW;
                }

                gc.setFill(Color.BLACK);
                gc.setFont(Font.font("System", FontWeight.BOLD, 10));
                gc.setTextAlign(TextAlignment.LEFT);
                gc.fillText(String.format("%.1f%%", p.weightedPct()), curX + 5, yCenter + 4);
            }

            // Assen
            gc.setStroke(Color.GRAY);
            gc.setLineWidth(1.2);
            gc.strokeLine(leftMargin, topMargin - 5, leftMargin, chartBottom);
            gc.strokeLine(leftMargin, chartBottom, leftMargin + chartWidth, chartBottom);

            // Legenda onderaan
            double legX = leftMargin;
            double legY = chartBottom + 22;
            gc.setFont(Font.font("System", 10));
            gc.setTextAlign(TextAlignment.LEFT);
            for (int pIdx = 0; pIdx < rep.numPeriods(); pIdx++) {
                gc.setFill(Color.web(PERIOD_COLORS[pIdx % PERIOD_COLORS.length]));
                gc.fillRect(legX, legY - 9, 10, 10);
                gc.setFill(Color.BLACK);
                String lbl = "P" + (pIdx + 1) + " (×" + rep.weights().get(pIdx) + ")";
                gc.fillText(lbl, legX + 14, legY);
                legX += 68;
                if (legX > width - 70) {
                    legX = leftMargin;
                    legY += 16;
                }
            }

            Label grpTitle = new Label("Gestapelde Fitheidsscore — Groep " + rep.groupId());
            grpTitle.getStyleClass().add("section-title");
            row.getChildren().add(new VBox(6, grpTitle, canvas));
        }

        return row;
    }

    // =========================================================================
    // PNG-export voor WhatsApp / rapportages
    // =========================================================================
    private void exportCurrentTabToPng() {
        Tab currentTab = chartTabs.getSelectionModel().getSelectedItem();
        if (currentTab == null || !(currentTab.getContent() instanceof ScrollPane sp)) return;

        Node content = sp.getContent();
        FileChooser fc = new FileChooser();
        fc.setTitle("Grafiek opslaan als PNG");
        fc.setInitialFileName("fitheid_" + upToDate + ".png");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("PNG Afbeelding", "*.png"));

        File file = fc.showSaveDialog(getScene().getWindow());
        if (file == null) return;

        SnapshotParameters params = new SnapshotParameters();
        params.setTransform(javafx.scene.transform.Transform.scale(2.0, 2.0)); // Hoge DPI (Retina/300dpi)
        WritableImage image = content.snapshot(params, null);

        try {
            ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", file);
            UiHelper.showAlert(Alert.AlertType.INFORMATION, "Geëxporteerd", "✅ Grafiek opgeslagen als:\n" + file.getAbsolutePath());
        } catch (IOException ex) {
            UiHelper.showAlert(Alert.AlertType.ERROR, "Export mislukt", ex.getMessage());
        }
    }
}