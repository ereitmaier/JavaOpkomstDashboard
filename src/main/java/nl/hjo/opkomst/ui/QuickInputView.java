package nl.hjo.opkomst.ui;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import nl.hjo.opkomst.model.PlayerAttendance;
import nl.hjo.opkomst.model.StatusOption;
import nl.hjo.opkomst.util.UiHelper;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

public class QuickInputView extends VBox {

    public QuickInputView(List<PlayerAttendance> players, Runnable onSave) {
        super(15);
        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        Map<Integer, List<PlayerAttendance>> byGroup = players.stream()
                .collect(Collectors.groupingBy(PlayerAttendance::getGroupId, TreeMap::new, Collectors.toList()));

        ObservableList<StatusOption> options = FXCollections.observableArrayList(StatusOption.getAllOptions());

        byGroup.forEach((grpId, grpPlayers) -> {
            GridPane grid = new GridPane();
            grid.setHgap(15); // Was 25
            grid.setVgap(5);  // Was 12
            grid.setPadding(new Insets(8)); // Was 15

            for (int i = 0; i < grpPlayers.size(); i++) {
                PlayerAttendance p = grpPlayers.get(i);
                int col = (i % 2) * 2;
                int row = i / 2;

                Label nameLbl = new Label(p.getFirstName());
                nameLbl.setStyle("-fx-font-weight: bold; -fx-min-width: 105;");

                ComboBox<StatusOption> combo = new ComboBox<>(options);
                combo.setValue(p.getStatus());
                combo.setPrefWidth(250); // Iets breder zodat de grotere tekst er goed in past

                combo.setOnAction(e -> p.setStatus(combo.getValue()));

                grid.add(nameLbl, col, row);
                grid.add(combo, col + 1, row);
            }

            ScrollPane sp = new ScrollPane(grid);
            sp.setFitToWidth(true);
            tabPane.getTabs().add(new Tab("📌 Groep " + grpId + " (" + grpPlayers.size() + ")", sp));
        });

        Button saveBtn = UiHelper.createSaveButton(onSave);
        getChildren().addAll(tabPane, saveBtn);
        VBox.setVgrow(tabPane, Priority.ALWAYS);
    }
}
