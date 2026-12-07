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
import nl.hjo.opkomst.db.DatabaseService.AttendanceChange;
import nl.hjo.opkomst.db.DatabaseService.AttendanceChangeStat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

public class ChangesOverviewView extends BorderPane {

    private final List<AttendanceChange> allChanges;
    private final List<AttendanceChangeStat> changeStats;
    private final LocalDate selectedDate;

    private final RadioButton rbSelectedDate;
    private final RadioButton rbAllDates;
    private final RadioButton rbStats;
    private final TextField searchField;
    private final VBox contentContainer;

    private final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private final DateTimeFormatter tsFmt = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");

    public ChangesOverviewView(List<AttendanceChange> allChanges,
                               List<AttendanceChangeStat> changeStats,
                               LocalDate selectedDate) {
        this.allChanges = allChanges != null ? allChanges : List.of();
        this.changeStats = changeStats != null ? changeStats : List.of();
        this.selectedDate = selectedDate;

        // --- Werkbalk bovenaan ---
        ToggleGroup scopeGroup = new ToggleGroup();
        rbSelectedDate = new RadioButton("Alleen " + selectedDate.format(dtf));
        rbSelectedDate.setToggleGroup(scopeGroup);
        rbSelectedDate.setSelected(true);

        rbAllDates = new RadioButton("Alle datums");
        rbAllDates.setToggleGroup(scopeGroup);

        rbStats = new RadioButton("📊 Statistieken per speelster");
        rbStats.setToggleGroup(scopeGroup);

        scopeGroup.selectedToggleProperty().addListener((obs, o, n) -> refreshView());

        searchField = new TextField();
        searchField.setPromptText("Zoek speelster of reden...");
        searchField.setPrefWidth(200);
        searchField.textProperty().addListener((obs, o, n) -> refreshView());

        Button copyBtn = new Button("📋 Kopieer voor WhatsApp");
        copyBtn.setOnAction(e -> copyToClipboard(copyBtn));

        HBox toolbar = new HBox(12,
                new Label("Weergave:"), rbSelectedDate, rbAllDates, rbStats,
                new Separator(Orientation.VERTICAL),
                new Label("Filter:"), searchField,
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

    private List<AttendanceChange> getFilteredChanges() {
        boolean onlySelected = rbSelectedDate.isSelected();
        String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();

        return allChanges.stream()
                .filter(c -> !onlySelected || c.activityDate().equals(selectedDate))
                .filter(c -> query.isEmpty()
                        || c.firstName().toLowerCase().contains(query)
                        || (c.comment() != null && c.comment().toLowerCase().contains(query)))
                .toList();
    }

    private List<AttendanceChangeStat> getFilteredStats() {
        String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
        return changeStats.stream()
                .filter(s -> query.isEmpty() || s.firstName().toLowerCase().contains(query))
                .toList();
    }

    private void refreshView() {
        contentContainer.getChildren().clear();

        if (rbStats.isSelected()) {
            renderStatsView();
        } else {
            renderLogView();
        }
    }

    private void renderLogView() {
        List<AttendanceChange> filtered = getFilteredChanges();
        String scopeText = rbSelectedDate.isSelected()
                ? "Activiteit op " + selectedDate.format(dtf)
                : "Alle activiteiten in de database";

        Label periodInfo = new Label(String.format(
                "%s  •  Aantal last-minute wijzigingen: %d",
                scopeText, filtered.size()
        ));
        periodInfo.setStyle("-fx-text-fill: #555555; -fx-font-style: italic;");
        contentContainer.getChildren().add(periodInfo);

        if (filtered.isEmpty()) {
            Label emptyLbl = new Label("✅ Geen last-minute wijzigingen gevonden voor deze selectie.");
            emptyLbl.setStyle("-fx-font-size: 13px; -fx-padding: 10 0 0 0;");
            contentContainer.getChildren().add(emptyLbl);
            return;
        }

        Map<Integer, List<AttendanceChange>> grouped = filtered.stream()
                .collect(Collectors.groupingBy(
                        AttendanceChange::groupId,
                        TreeMap::new,
                        Collectors.toList()
                ));

        boolean showActivityColumn = rbAllDates.isSelected();

        grouped.forEach((grpId, changes) -> {
            Label grpHeader = new Label("📝 Groep " + grpId + " — " + changes.size() + " wijziging(en)");
            grpHeader.getStyleClass().add("section-title");

            TableView<AttendanceChange> table = createLogTable(changes, showActivityColumn);
            contentContainer.getChildren().addAll(grpHeader, table);
        });
    }

    private void renderStatsView() {
        List<AttendanceChangeStat> filtered = getFilteredStats();

        Label infoLbl = new Label(String.format(
                "Totaaloverzicht wijzigingsgedrag per speelster  •  %d speelster(s) met wijzigingen",
                filtered.size()
        ));
        infoLbl.setStyle("-fx-text-fill: #555555; -fx-font-style: italic;");
        contentContainer.getChildren().add(infoLbl);

        if (filtered.isEmpty()) {
            Label emptyLbl = new Label("✅ Geen wijzigingsstatistieken beschikbaar.");
            emptyLbl.setStyle("-fx-font-size: 13px; -fx-padding: 10 0 0 0;");
            contentContainer.getChildren().add(emptyLbl);
            return;
        }

        Map<Integer, List<AttendanceChangeStat>> grouped = filtered.stream()
                .collect(Collectors.groupingBy(
                        AttendanceChangeStat::groupId,
                        TreeMap::new,
                        Collectors.toList()
                ));

        grouped.forEach((grpId, statsList) -> {
            Label grpHeader = new Label("📊 Groep " + grpId + " — " + statsList.size() + " speelster(s)");
            grpHeader.getStyleClass().add("section-title");

            TableView<AttendanceChangeStat> table = createStatsTable(statsList);
            contentContainer.getChildren().addAll(grpHeader, table);
        });
    }

    private TableView<AttendanceChange> createLogTable(List<AttendanceChange> changes, boolean showActivityColumn) {
        TableView<AttendanceChange> table = new TableView<>(FXCollections.observableArrayList(changes));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setFixedCellSize(28);
        table.setPrefHeight(34 + changes.size() * 28);

        TableColumn<AttendanceChange, String> colName = new TableColumn<>("Speelster");
        colName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().firstName()));
        colName.setPrefWidth(140);
        table.getColumns().add(colName);

        if (showActivityColumn) {
            TableColumn<AttendanceChange, String> colActDate = new TableColumn<>("Activiteit");
            colActDate.setCellValueFactory(c -> {
                String type = "W".equals(c.getValue().activityType()) ? "W" : "T";
                return new SimpleStringProperty(c.getValue().activityDate().format(dtf) + " (" + type + ")");
            });
            colActDate.setPrefWidth(120);
            table.getColumns().add(colActDate);
        }

        TableColumn<AttendanceChange, String> colStatus = new TableColumn<>("Nieuwe status");
        colStatus.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().status()));
        colStatus.setPrefWidth(100);

        TableColumn<AttendanceChange, String> colComment = new TableColumn<>("Wijziging & Reden");
        colComment.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().comment() != null ? c.getValue().comment() : "-"
        ));
        colComment.setPrefWidth(320);
        
        // Tooltip voor de volledige tekst bij mouse-over
        colComment.setCellFactory(column -> new TableCell<>() {
            private final Tooltip tooltip = new Tooltip();

            {
                tooltip.setWrapText(true);
                tooltip.setMaxWidth(450);
                tooltip.setShowDelay(Duration.millis(250));
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || item.isBlank() || "-".equals(item)) {
                    setText(null);
                    setTooltip(null);
                } else {
                    setText(item);
                    tooltip.setText(item);
                    setTooltip(tooltip);
                }
            }
        });

        TableColumn<AttendanceChange, String> colRecorded = new TableColumn<>("Gewijzigd op");
        colRecorded.setCellValueFactory(c -> {
            if (c.getValue().recordedAt() == null) return new SimpleStringProperty("-");
            String formatted = c.getValue().recordedAt()
                    .atZoneSameInstant(ZoneId.systemDefault())
                    .format(tsFmt);
            return new SimpleStringProperty(formatted);
        });
        colRecorded.setPrefWidth(135);

        table.getColumns().addAll(List.of(colStatus, colComment, colRecorded));
        return table;
    }

    private TableView<AttendanceChangeStat> createStatsTable(List<AttendanceChangeStat> statsList) {
        TableView<AttendanceChangeStat> table = new TableView<>(FXCollections.observableArrayList(statsList));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setFixedCellSize(28);
        table.setPrefHeight(34 + statsList.size() * 28);

        TableColumn<AttendanceChangeStat, String> colName = new TableColumn<>("Speelster");
        colName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().firstName()));

        TableColumn<AttendanceChangeStat, Number> colTotal = new TableColumn<>("Aantal wijzigingen");
        colTotal.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().totalChanges()));

        TableColumn<AttendanceChangeStat, Number> colAbsent = new TableColumn<>("Naar A / Z");
        colAbsent.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().changesToAbsent()));

        TableColumn<AttendanceChangeStat, Number> colLastMin = new TableColumn<>("Last-minute (< 24u)");
        colLastMin.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().lastMinute24h()));

        TableColumn<AttendanceChangeStat, String> colAvgInit = new TableColumn<>("Gem. tijd na initieel");
        colAvgInit.setCellValueFactory(c -> new SimpleStringProperty(formatHours(c.getValue().avgHoursAfterInitial())));

        TableColumn<AttendanceChangeStat, String> colMaxInit = new TableColumn<>("Max. tijd na initieel");
        colMaxInit.setCellValueFactory(c -> new SimpleStringProperty(formatHours(c.getValue().maxHoursAfterInitial())));

        TableColumn<AttendanceChangeStat, String> colAvgBetween = new TableColumn<>("Gem. tussen wijzigingen");
        colAvgBetween.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().avgHoursBetweenChanges() != null ? formatHours(c.getValue().avgHoursBetweenChanges()) : "-"
        ));

        table.getColumns().addAll(List.of(colName, colTotal, colAbsent, colLastMin, colAvgInit, colMaxInit, colAvgBetween));
        return table;
    }

    private String formatHours(double hours) {
        if (hours < 24.0) {
            return String.format(Locale.US, "%.1f uur", hours);
        }
        double days = hours / 24.0;
        return String.format(Locale.US, "%.1f dgn (%.0f u)", days, hours);
    }

    private void copyToClipboard(Button btn) {
        StringBuilder sb = new StringBuilder();

        if (rbStats.isSelected()) {
            List<AttendanceChangeStat> filtered = getFilteredStats();
            sb.append("📊 *Statistieken opkomstwijzigingen*\n\n");

            if (filtered.isEmpty()) {
                sb.append("Geen statistieken beschikbaar.");
            } else {
                Map<Integer, List<AttendanceChangeStat>> grouped = filtered.stream()
                        .collect(Collectors.groupingBy(AttendanceChangeStat::groupId, TreeMap::new, Collectors.toList()));

                grouped.forEach((grpId, statsList) -> {
                    sb.append("📌 *Groep ").append(grpId).append("*\n");
                    for (AttendanceChangeStat s : statsList) {
                        sb.append("• *").append(s.firstName()).append("* — ")
                                .append(s.totalChanges()).append("× gewijzigd (waarvan ")
                                .append(s.changesToAbsent()).append("× A/Z, ")
                                .append(s.lastMinute24h()).append("× <24u) | Gem. na initieel: ")
                                .append(formatHours(s.avgHoursAfterInitial())).append("\n");
                    }
                    sb.append("\n");
                });
            }
        } else {
            List<AttendanceChange> filtered = getFilteredChanges();
            boolean isAll = rbAllDates.isSelected();

            sb.append("📝 *Last-minute wijzigingen*\n");
            if (isAll) {
                sb.append("_Overzicht alle datums_\n\n");
            } else {
                sb.append("_Activiteit: ").append(selectedDate.format(dtf)).append("_\n\n");
            }

            if (filtered.isEmpty()) {
                sb.append("Geen last-minute wijzigingen.");
            } else {
                Map<Integer, List<AttendanceChange>> grouped = filtered.stream()
                        .collect(Collectors.groupingBy(AttendanceChange::groupId, TreeMap::new, Collectors.toList()));

                grouped.forEach((grpId, changes) -> {
                    sb.append("📌 *Groep ").append(grpId).append("* (").append(changes.size()).append(")\n");
                    for (AttendanceChange c : changes) {
                        sb.append("• *").append(c.firstName()).append("* — ");
                        if (isAll) {
                            sb.append("[").append(c.activityDate().format(dtf)).append("] ");
                        }
                        sb.append(c.comment() != null ? c.comment() : "status: " + c.status())
                                .append("\n");
                    }
                    sb.append("\n");
                });
            }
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