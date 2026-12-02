package nl.hjo.opkomst.ui;

import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TitledPane;
import nl.hjo.opkomst.model.PlayerAttendance;

import java.util.List;

public class BottomOverviewPane extends TitledPane {

    private final TableView<PlayerAttendance> table;

    public BottomOverviewPane() {
        table = new TableView<>();
        table.setPrefHeight(220);

        TableColumn<PlayerAttendance, Number> colId = new TableColumn<>("ID");
        colId.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getId()));

        TableColumn<PlayerAttendance, String> colName = new TableColumn<>("Voornaam");
        colName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getFirstName()));

        TableColumn<PlayerAttendance, Number> colGrp = new TableColumn<>("Groep");
        colGrp.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getGroupId()));

        TableColumn<PlayerAttendance, String> colStat = new TableColumn<>("Status");
        colStat.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getStatus().getLabel()));

        table.getColumns().addAll(List.of(colId, colName, colGrp, colStat));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        setText("Bekijk volledige statuslijst van alle spelers op deze datum");
        setContent(table);
        setExpanded(false);
    }

    public void updateData(List<PlayerAttendance> players) {
        table.setItems(FXCollections.observableArrayList(players));
    }
}
