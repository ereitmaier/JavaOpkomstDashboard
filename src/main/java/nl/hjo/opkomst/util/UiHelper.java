package nl.hjo.opkomst.util;

import javafx.scene.control.Alert;
import javafx.scene.control.Button;

public class UiHelper {

    public static Button createSaveButton(Runnable onSaveAction) {
        Button saveBtn = new Button("💾 Statussen Opslaan in Database");
        saveBtn.setStyle("-fx-background-color: #ff4b4b; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 14px; -fx-padding: 10 20;");
        saveBtn.setMaxWidth(Double.MAX_VALUE);
        saveBtn.setOnAction(e -> onSaveAction.run());
        return saveBtn;
    }

    public static void showAlert(Alert.AlertType type, String title, String content) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(content);
        alert.showAndWait();
    }
}