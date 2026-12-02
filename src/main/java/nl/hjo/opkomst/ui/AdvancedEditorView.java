package nl.hjo.opkomst.ui;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.scene.control.*;
import javafx.scene.control.cell.ComboBoxTableCell;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import nl.hjo.opkomst.model.PlayerAttendance;
import nl.hjo.opkomst.model.StatusOption;
import nl.hjo.opkomst.util.UiHelper;

import java.util.List;

public class AdvancedEditorView extends VBox {

    public AdvancedEditorView(List<PlayerAttendance> players, Runnable onSave) {
        super(15);
        Label info = new Label("Dubbelklik op een status in de tabel om deze aan te passen.");
        info.setStyle("-fx-font-style: italic;");

        TableView<PlayerAttendance> table = new TableView<>(FXCollections.observableArrayList(players));
        table.setEditable(true);

        TableColumn<PlayerAttendance, String> colName = new TableColumn<>("Speelster");
        colName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getFirstName()));

        TableColumn<PlayerAttendance, String> colGrp = new TableColumn<>("Groep");
        colGrp.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getGroupLabel()));

        TableColumn<PlayerAttendance, StatusOption> colStatus = new TableColumn<>("Status (Dubbelklik om te wijzigen)");
        colStatus.setCellValueFactory(c -> c.getValue().statusProperty());
        colStatus.setCellFactory(ComboBoxTableCell.forTableColumn(FXCollections.observableArrayList(StatusOption.getAllOptions())));
        colStatus.setOnEditCommit(event -> event.getRowValue().setStatus(event.getNewValue()));

        table.getColumns().addAll(List.of(colName, colGrp, colStatus));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        Button saveBtn = UiHelper.createSaveButton(onSave);
        getChildren().addAll(info, table, saveBtn);
        VBox.setVgrow(table, Priority.ALWAYS);
    }
}
