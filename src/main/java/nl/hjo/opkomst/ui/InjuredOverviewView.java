/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package nl.hjo.opkomst.ui;

import javafx.animation.PauseTransition;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.util.Duration;
import nl.hjo.opkomst.db.DatabaseService.TrainingHistoryData;
import nl.hjo.opkomst.model.InjuryCalculator;
import nl.hjo.opkomst.model.InjuryCalculator.InjuredPlayerStats;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

public class InjuredOverviewView extends BorderPane {

    private final TrainingHistoryData historyData;
    private final LocalDate upToDate;
    private final Spinner<Integer> minStreakSpinner;
    private final RadioButton rbSummary;
    private final RadioButton rbDetail;
    private final VBox contentContainer;
    private final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    public InjuredOverviewView(TrainingHistoryData historyData, LocalDate upToDate) {
        this.historyData = historyData;
        this.upToDate = upToDate;

        // --- Werkbalk bovenaan ---
        minStreakSpinner = new Spinner<>(1, 20, 2);
        minStreakSpinner.setPrefWidth(65);
        minStreakSpinner.valueProperty().addListener((obs, o, n) -> refreshView());

        ToggleGroup detailGroup = new ToggleGroup();
        rbSummary = new RadioButton("Overzicht");
        rbSummary.setToggleGroup(detailGroup);
        rbSummary.setSelected(true);

        rbDetail = new RadioButton("Detail (opkomst vóór blessure + reeks)");
        rbDetail.setToggleGroup(detailGroup);

        detailGroup.selectedToggleProperty().addListener((obs, o, n) -> refreshView());

        Button copyBtn = new Button("📋 Kopieer voor WhatsApp");
        copyBtn.setOnAction(e -> copyToClipboard(copyBtn));

        HBox toolbar = new HBox(12,
                new Label("Min. reeks 'G':"), minStreakSpinner,
                new Separator(Orientation.VERTICAL),
                new Label("Weergave:"), rbSummary, rbDetail,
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
            contentContainer.getChildren().add(new Label("Geen trainingshistorie beschikbaar tot en met " + upToDate.format(dtf) + "."));
            return;
        }

        int minStreak = minStreakSpinner.getValue();
        boolean isDetail = rbDetail.isSelected();
        List<LocalDate> dates = historyData.trainingDates();

        if (dates.size() < minStreak) {
            contentContainer.getChildren().add(new Label(
                    "Te weinig trainingen (" + dates.size() + ") om een reeks van " + minStreak + " te controleren."));
            return;
        }

        LocalDate firstChecked = dates.get(dates.size() - minStreak);
        LocalDate lastChecked = dates.get(dates.size() - 1);

        Label periodInfo = new Label(String.format(
                "Peildatum t/m %s  •  Gecontroleerde reeks (%d trainingen): %s t/m %s",
                upToDate.format(dtf), minStreak, firstChecked.format(dtf), lastChecked.format(dtf)
        ));
        periodInfo.setStyle("-fx-text-fill: #555555; -fx-font-style: italic;");
        contentContainer.getChildren().add(periodInfo);

        Map<Integer, List<InjuredPlayerStats>> grouped = InjuryCalculator.calculate(historyData, minStreak);

        if (grouped.isEmpty()) {
            Label emptyLbl = new Label("✅ Geen speelsters gevonden met " + minStreak + " of meer opeenvolgende trainingen status 'G'.");
            emptyLbl.setStyle("-fx-font-size: 13px; -fx-padding: 10 0 0 0;");
            contentContainer.getChildren().add(emptyLbl);
            return;
        }

        grouped.forEach((grpId, players) -> {
            Label grpHeader = new Label("🏥 Groep " + grpId + " — " + players.size() + " geblesseerde speelster(s)");
            grpHeader.getStyleClass().add("section-title");

            TableView<InjuredPlayerStats> table = createGroupTable(players, isDetail);
            contentContainer.getChildren().addAll(grpHeader, table);
        });
    }

    private TableView<InjuredPlayerStats> createGroupTable(List<InjuredPlayerStats> players, boolean isDetail) {
        TableView<InjuredPlayerStats> table = new TableView<>(FXCollections.observableArrayList(players));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setFixedCellSize(28);
        table.setPrefHeight(34 + players.size() * 28);

        TableColumn<InjuredPlayerStats, String> colName = new TableColumn<>("Speelster");
        colName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().firstName()));

        TableColumn<InjuredPlayerStats, Number> colStreak = new TableColumn<>("Reeks 'G'");
        colStreak.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().streakG()));

        TableColumn<InjuredPlayerStats, String> colSince = new TableColumn<>("Geblesseerd sinds");
        colSince.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().sinceDate().format(dtf)));

        TableColumn<InjuredPlayerStats, Number> colTotalG = new TableColumn<>("Totaal 'G' (Seizoen)");
        colTotalG.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().totalG()));

        table.getColumns().addAll(List.of(colName, colStreak, colSince));

        if (isDetail) {
            TableColumn<InjuredPlayerStats, String> colAttBefore = new TableColumn<>("Opkomst vóór blessure");
            colAttBefore.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getAttendanceBeforeText()));

            TableColumn<InjuredPlayerStats, String> colPctBefore = new TableColumn<>("Opkomst % vóór");
            colPctBefore.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getAttendanceBeforePctText()));

            TableColumn<InjuredPlayerStats, String> colRaw = new TableColumn<>("Laatste 8 trainingen");
            colRaw.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().rawLast8()));
            colRaw.setStyle("-fx-font-family: 'Monospaced';");

            colRaw.setCellFactory(column -> new TableCell<>() {
                private final Tooltip tooltip = new Tooltip();

                {
                    tooltip.setShowDelay(Duration.millis(200));
                    tooltip.setStyle("-fx-font-family: 'Monospaced'; -fx-font-size: 12px;");
                }

                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null || item.isBlank()) {
                        setText(null);
                        setTooltip(null);
                    } else {
                        setText(item);
                        InjuredPlayerStats player = getTableRow() != null ? getTableRow().getItem() : null;
                        tooltip.setText(buildLast8Tooltip(player, item));
                        setTooltip(tooltip);
                    }
                }
            });

            table.getColumns().addAll(List.of(colAttBefore, colPctBefore, colRaw));
        }

        table.getColumns().add(colTotalG);
        return table;
    }

    private String buildLast8Tooltip(InjuredPlayerStats player, String rawLast8) {List<LocalDate> allDates = historyData.trainingDates();
        // Verwijder spaties en blokhaken zodat alleen de statusletters overblijven
        String cleaned = rawLast8.replace(" ", "")
                                 .replace("[", "")
                                 .replace("]", "");

        if (allDates.isEmpty()) {
            return "Reeks: " + rawLast8;
        }

        int count = Math.min(8, Math.min(allDates.size(), cleaned.length()));
        List<LocalDate> lastDates = allDates.subList(allDates.size() - count, allDates.size());
        String codes = cleaned.substring(cleaned.length() - count);

        StringBuilder sb = new StringBuilder();
        if (player != null) {
            sb.append(player.firstName()).append(" — Laatste ").append(count).append(" trainingen:\n");
        }
        for (int i = 0; i < count; i++) {
            sb.append(lastDates.get(i).format(dtf))
              .append(" : ")
              .append(codes.charAt(i))
              .append("\n");
        }
        return sb.toString().trim();
    }
    
    private void copyToClipboard(Button btn) {
        int minStreak = minStreakSpinner.getValue();
        boolean isDetail = rbDetail.isSelected();
        Map<Integer, List<InjuredPlayerStats>> grouped = InjuryCalculator.calculate(historyData, minStreak);

        StringBuilder sb = new StringBuilder();
        sb.append("🏥 *Langdurig geblesseerden (≥ ").append(minStreak).append("× 'G' achtereen)*\n");
        sb.append("_Peildatum: ").append(upToDate.format(dtf)).append("_\n\n");

        if (grouped.isEmpty()) {
            sb.append("Geen langdurig geblesseerde speelsters.");
        } else {
            grouped.forEach((grpId, players) -> {
                sb.append("📌 *Groep ").append(grpId).append("* (").append(players.size()).append(")\n");
                for (InjuredPlayerStats p : players) {
                    sb.append("• *").append(p.firstName()).append("* — ")
                            .append(p.streakG()).append("× 'G' (sinds ").append(p.sinceDate().format(dtf)).append(")");
                    if (isDetail) {
                        sb.append(" | Opkomst vóór: *").append(p.getAttendanceBeforeText())
                                .append("* (").append(p.getAttendanceBeforePctText()).append(")")
                                .append(" | `").append(p.rawLast8()).append("`");
                    }
                    sb.append("\n");
                }
                sb.append("\n");
            });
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