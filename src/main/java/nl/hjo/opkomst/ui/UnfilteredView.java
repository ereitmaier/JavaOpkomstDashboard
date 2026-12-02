package nl.hjo.opkomst.ui;

import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import nl.hjo.opkomst.model.PlayerAttendance;
import nl.hjo.opkomst.model.StatusOption;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

public class UnfilteredView extends ScrollPane {

    public UnfilteredView(List<PlayerAttendance> players) {
        VBox container = new VBox(4);
        container.setPadding(new Insets(4, 8, 8, 4));

        Map<String, List<PlayerAttendance>> byGroup = players.stream()
            .collect(Collectors.groupingBy(PlayerAttendance::getGroupLabel, TreeMap::new, Collectors.toList()));

        // --- Bovenbalk met Kopieer-knop ---
        Button copyBtn = new Button("📋 Kopieer overzicht naar klembord");
        copyBtn.setOnAction(e -> {
            String plainText = buildClipboardText(byGroup);
            ClipboardContent content = new ClipboardContent();
            content.putString(plainText);
            Clipboard.getSystemClipboard().setContent(content);

            // Korte visuele bevestiging op de knop zelf
            copyBtn.setText("✅ Gekopieerd naar klembord!");
            PauseTransition pause = new PauseTransition(Duration.seconds(2));
            pause.setOnFinished(ev -> copyBtn.setText("📋 Kopieer overzicht naar klembord"));
            pause.play();
        });

        HBox topBar = new HBox(copyBtn);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(0, 0, 6, 0));
        container.getChildren().add(topBar);

        // --- Overzicht opbouwen ---
        byGroup.forEach((grp, grpPlayers) -> {
            Label gTitle = new Label("📌 " + grp + " — Totaal: " + grpPlayers.size());
            gTitle.getStyleClass().add("section-title");
            container.getChildren().add(gTitle);

            Map<StatusOption, List<PlayerAttendance>> byStatus = grpPlayers.stream()
                .collect(Collectors.groupingBy(
                    PlayerAttendance::getStatus,
                    () -> new TreeMap<>(Comparator.comparingInt(StatusOption::getSortOrder)),
                    Collectors.toList()
                ));

            byStatus.forEach((statusOpt, stPlayers) -> {
                Label sTitle = new Label(statusOpt.getLabel() + " - " + stPlayers.size());
                sTitle.getStyleClass().add("group-title");
                sTitle.setStyle("-fx-padding: 3 0 0 8;");
                container.getChildren().add(sTitle);

                stPlayers.forEach(p -> {
                    Label pLbl = new Label("• " + p.getFirstName());
                    pLbl.setStyle("-fx-padding: 0 0 0 18;");
                    container.getChildren().add(pLbl);
                });
            });

            Separator sep = new Separator();
            sep.setPadding(new Insets(4, 0, 4, 0));
            container.getChildren().add(sep);
        });

        setContent(container);
        setFitToWidth(true);
    }

    /**
     * Bouwt een nette tekstversie op voor WhatsApp, e-mail of notities.
     */
    private String buildClipboardText(Map<String, List<PlayerAttendance>> byGroup) {
        StringBuilder sb = new StringBuilder();

        byGroup.forEach((grp, grpPlayers) -> {
            sb.append("📌 *").append(grp).append("* — Totaal: ").append(grpPlayers.size()).append("\n");

            Map<StatusOption, List<PlayerAttendance>> byStatus = grpPlayers.stream()
                .collect(Collectors.groupingBy(
                    PlayerAttendance::getStatus,
                    () -> new TreeMap<>(Comparator.comparingInt(StatusOption::getSortOrder)),
                    Collectors.toList()
                ));

            byStatus.forEach((statusOpt, stPlayers) -> {
                sb.append("  ").append(statusOpt.getLabel()).append(" - ").append(stPlayers.size()).append("\n");
                stPlayers.forEach(p -> sb.append("    • ").append(p.getFirstName()).append("\n"));
            });

            sb.append("\n");
        });

        return sb.toString().trim();
    }
}