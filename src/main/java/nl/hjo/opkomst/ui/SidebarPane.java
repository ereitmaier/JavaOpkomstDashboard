package nl.hjo.opkomst.ui;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;

public class SidebarPane extends VBox {

    private final DatePicker datePicker;
    private final Label warningLabel;
    private final ToggleGroup viewModeGroup;
    private boolean programmaticDateChange = false;
    private final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    public SidebarPane(Runnable onRefresh, Consumer<LocalDate> onDateChange, Consumer<String> onViewModeChange) {
        super(8); // Was 15
        setPadding(new Insets(12)); // Was 20
        setPrefWidth(240); // Was 280
        setStyle("-fx-background-color: #f4f6f9; -fx-border-color: #dce1e7; -fx-border-width: 0 1 0 0;");

        Label sideTitle = new Label("🗓️ Instellingen");
        sideTitle.getStyleClass().add("section-title");

        Button refreshBtn = new Button("🔄 Data Verversen");
        refreshBtn.setMaxWidth(Double.MAX_VALUE);
        refreshBtn.setOnAction(e -> onRefresh.run());

        Label dateLabel = new Label("Kies een datum:");
        dateLabel.setStyle("-fx-font-weight: bold;");

        datePicker = new DatePicker();
        datePicker.setMaxWidth(Double.MAX_VALUE);

        datePicker.setOnAction(e -> {
            if (!programmaticDateChange && datePicker.getValue() != null) {
                onDateChange.accept(datePicker.getValue());
            }
        });

        warningLabel = new Label();
        warningLabel.setWrapText(true);
        warningLabel.setStyle("-fx-background-color: #fff3cd; -fx-text-fill: #856404; -fx-padding: 10; -fx-background-radius: 5;");
        hideWarning();

        Label modeLabel = new Label("Weergave:");
        modeLabel.setStyle("-fx-font-weight: bold;");

        viewModeGroup = new ToggleGroup();
        RadioButton rbStandaard = createRadio("Standaard", true);
        RadioButton rbOngefilterd = createRadio("Ongefilterd", false);
        RadioButton rbSnel = createRadio("✏️ Snel Invoeren (per Groep)", false);
        RadioButton rbGeavanceerd = createRadio("⚙️ Geavanceerd Bewerken", false);
        RadioButton rbGrafieken = createRadio("📊 Fitheidsgrafieken", false);
        RadioButton rbGeblesseerd = createRadio("🏥 Geblesseerden Overzicht", false);
        RadioButton rbWijzigingen = createRadio("📝 Wijzigingen Overzicht", false);
        RadioButton rbTotaal = createRadio("📈 Totaal Overzicht", false);

        viewModeGroup.selectedToggleProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                onViewModeChange.accept(((RadioButton) newVal).getText());
            }
        });

        getChildren().addAll(
                sideTitle, refreshBtn, new Separator(),
                dateLabel, datePicker, warningLabel, new Separator(),
                modeLabel, rbStandaard, rbOngefilterd, rbSnel, rbGeavanceerd, rbGrafieken, rbGeblesseerd, rbWijzigingen, rbTotaal
        );
    }

    private RadioButton createRadio(String text, boolean selected) {
        RadioButton rb = new RadioButton(text);
        rb.setToggleGroup(viewModeGroup);
        rb.setSelected(selected);
        return rb;
    }

// In setDate(LocalDate date):
    public void setDate(LocalDate date) {
        programmaticDateChange = true;
        try {
            datePicker.setValue(date);
        } finally {
            programmaticDateChange = false;
        }
    }

    public void showDateWarning(LocalDate picked, LocalDate closest) {
        warningLabel.setText("Geen activiteit op " + picked.format(dtf) + ".\nDichtstbijzijnde activiteit getoond: " + closest.format(dtf));
        warningLabel.setVisible(true);
        warningLabel.setManaged(true);
    }

    public void hideWarning() {
        warningLabel.setVisible(false);
        warningLabel.setManaged(false);
    }

    public String getSelectedMode() {
        RadioButton rb = (RadioButton) viewModeGroup.getSelectedToggle();
        return rb != null ? rb.getText() : "Standaard";
    }
}
