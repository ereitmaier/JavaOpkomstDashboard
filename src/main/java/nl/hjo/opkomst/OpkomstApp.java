package nl.hjo.opkomst;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import nl.hjo.opkomst.db.DatabaseService;
import nl.hjo.opkomst.model.PlayerAttendance;
import nl.hjo.opkomst.ui.*;
import nl.hjo.opkomst.util.UiHelper;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

public class OpkomstApp extends Application {

    private final DatabaseService dbService = new DatabaseService();
    private final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private Map<LocalDate, String> activities = new TreeMap<>();
    private LocalDate selectedDate;
    private List<PlayerAttendance> currentPlayers = new ArrayList<>();

    private SidebarPane sidebar;
    private BottomOverviewPane bottomOverview;
    private Label headerTitleLabel;
    private Label subHeaderLabel;
    private StackPane mainContentPane;

    @Override
    public void start(Stage stage) {
        sidebar = new SidebarPane(
                this::refreshAttendanceData,
                this::onDatePicked,
                mode -> renderCurrentView()
        );
        bottomOverview = new BottomOverviewPane();

        BorderPane root = new BorderPane();
        root.setLeft(sidebar);
        root.setCenter(createMainArea());

        // In start(Stage stage):
        Scene scene = new Scene(root, 1100, 720);
        scene.getStylesheets().add(getClass().getResource("/style.css").toExternalForm());
        stage.setTitle("⚽ Opkomst Dashboard");
        stage.setScene(scene);
        stage.show();

        loadInitialData();
    }

    private BorderPane createMainArea() {
        BorderPane mainPane = new BorderPane();
        mainPane.setPadding(new Insets(10)); // Was 20

        VBox headerBox = new VBox(2); // Was 5
        headerTitleLabel = new Label("⚽ Opkomst Dashboard");
        headerTitleLabel.getStyleClass().add("header-title"); // Gebruikt CSS
        subHeaderLabel = new Label();
        subHeaderLabel.setStyle("-fx-text-fill: #555555;");
        headerBox.getChildren().addAll(headerTitleLabel, subHeaderLabel, new Separator());
        mainPane.setTop(headerBox);

        mainContentPane = new StackPane();
        mainContentPane.setPadding(new Insets(8, 0, 8, 0)); // Was 15
        mainPane.setCenter(mainContentPane);
        mainPane.setBottom(bottomOverview);

        return mainPane;
    }

    private void loadInitialData() {
        try {
            activities = dbService.loadActivities();
            if (activities.isEmpty()) {
                UiHelper.showAlert(Alert.AlertType.ERROR, "Geen activiteiten", "Geen activiteiten gevonden in de database.");
                return;
            }

            List<LocalDate> sortedDates = new ArrayList<>(activities.keySet());
            LocalDate today = LocalDate.now();

            selectedDate = sortedDates.contains(today) ? today
                    : sortedDates.stream().filter(d -> !d.isBefore(today)).findFirst().orElse(sortedDates.get(sortedDates.size() - 1));

            sidebar.setDate(selectedDate);
            refreshAttendanceData();
        } catch (SQLException e) {
            UiHelper.showAlert(Alert.AlertType.ERROR, "Database Fout", "Kon activiteiten niet laden: " + e.getMessage());
        }
    }

    private void onDatePicked(LocalDate picked) {
        if (activities.isEmpty()) {
            return;
        }

        if (activities.containsKey(picked)) {
            selectedDate = picked;
            sidebar.hideWarning();
        } else {
            selectedDate = activities.keySet().stream()
                    .min(Comparator.comparingLong(d -> Math.abs(ChronoUnit.DAYS.between(d, picked))))
                    .orElse(picked);
            sidebar.showDateWarning(picked, selectedDate);
        }
        refreshAttendanceData();
    }

    private void refreshAttendanceData() {
        if (selectedDate == null) {
            return;
        }
        try {
            currentPlayers = dbService.loadAttendance(selectedDate);
            bottomOverview.updateData(currentPlayers);

            String matchType = activities.get(selectedDate);
            boolean isPast = selectedDate.isBefore(LocalDate.now());
            String typeText = "T".equals(matchType) ? "Training (T)" : "Wedstrijd (W)";
            String contextText = isPast ? "Aanwezigheid (Werkelijk)" : "Verwachte Opkomst";

            headerTitleLabel.setText("Opkomst voor " + selectedDate.format(dtf) + " — " + typeText);
            subHeaderLabel.setText("Status context: " + contextText);

            renderCurrentView();
        } catch (SQLException e) {
            UiHelper.showAlert(Alert.AlertType.ERROR, "Database Fout", "Kon opkomst niet laden: " + e.getMessage());
        }
    }

    private void renderCurrentView() {
        mainContentPane.getChildren().clear();
        String mode = sidebar.getSelectedMode();

        switch (mode) {
            case "✏️ Snel Invoeren (per Groep)" ->
                mainContentPane.getChildren().add(new QuickInputView(currentPlayers, this::saveChanges));
            case "⚙️ Geavanceerd Bewerken" ->
                mainContentPane.getChildren().add(new AdvancedEditorView(currentPlayers, this::saveChanges));
            case "Ongefilterd" ->
                mainContentPane.getChildren().add(new UnfilteredView(currentPlayers));
            case "📊 Fitheidsgrafieken" -> {
                try {
                    var history = dbService.loadTrainingHistory(selectedDate);
                    mainContentPane.getChildren().add(new FitnessChartsView(history, selectedDate));
                } catch (SQLException e) {
                    UiHelper.showAlert(Alert.AlertType.ERROR, "Database Fout", "Kon trainingshistorie niet laden: " + e.getMessage());
                }
            }
            case "🏥 Geblesseerden Overzicht" -> {
                try {
                    var history = dbService.loadTrainingHistory(selectedDate);
                    mainContentPane.getChildren().add(new InjuredOverviewView(history, selectedDate));
                } catch (SQLException e) {
                    UiHelper.showAlert(Alert.AlertType.ERROR, "Database Fout", "Kon trainingshistorie niet laden: " + e.getMessage());
                }
            }
            case "📝 Wijzigingen Overzicht" -> {
                try {
                    var changes = dbService.loadAttendanceChanges();
                    var stats = dbService.loadAttendanceChangeStats();
                    mainContentPane.getChildren().add(new ChangesOverviewView(changes, stats, selectedDate));
                } catch (SQLException e) {
                    UiHelper.showAlert(Alert.AlertType.ERROR, "Database Fout", "Kon wijzigingen niet laden: " + e.getMessage());
                }
            }
            case "📈 Totaal Overzicht" -> {
                try {
                    var history = dbService.loadTrainingHistory(selectedDate);
                    mainContentPane.getChildren().add(new TotalOverview(history, selectedDate));
                } catch (SQLException e) {
                    UiHelper.showAlert(Alert.AlertType.ERROR, "Database Fout", "Kon trainingshistorie niet laden: " + e.getMessage());
                }
            }
            default ->
                mainContentPane.getChildren().add(new StandardView(currentPlayers, selectedDate, activities.get(selectedDate)));
        }
    }

    private void saveChanges() {
        try {
            dbService.saveAttendance(selectedDate, currentPlayers);
            UiHelper.showAlert(Alert.AlertType.INFORMATION, "Succes", "✅ Opkomst succesvol opgeslagen!");
            refreshAttendanceData();
        } catch (SQLException ex) {
            UiHelper.showAlert(Alert.AlertType.ERROR, "Fout bij opslaan", ex.getMessage());
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
