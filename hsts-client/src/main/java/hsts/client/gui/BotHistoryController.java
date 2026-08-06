package hsts.client.gui;

import hsts.common.entity.BotConversation;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A student's own questions and the answers she got, grouped by the bot she asked.
 *
 * <p>Requirement 74 and {@code תיאור מערכת} §6.3: the question asked, the answer
 * received, and when. All three are here; what changed is the shape.</p>
 *
 * <p>It was a flat list on the asking screen - every bot mixed together, newest
 * first - which is fine for five questions and useless for fifty. Grouping by bot
 * is the grouping that matters, because a course may have several bots and what
 * the Geometry bot said is a different thing from what the Mechanics one said.</p>
 *
 * <p>No server calls of its own. It is handed the conversations the asking screen
 * has already fetched, which keeps this a view and nothing more.</p>
 */
public class BotHistoryController {

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm");

    @FXML private Label    subtitleLabel;
    @FXML private Button   closeButton;
    @FXML private ListView<BotGroup> botList;
    @FXML private Label    chosenBotLabel;
    @FXML private VBox     exchangeBox;

    /** One bot, and everything she asked it - newest first. */
    private record BotGroup(String name, String courseName, List<BotConversation> asked) {

        String describe() {
            String label = (name == null || name.isBlank()) ? "A deleted bot" : name;
            return label + "\n" + courseName + "  ·  "
                 + asked.size() + (asked.size() == 1 ? " question" : " questions");
        }
    }

    @FXML
    private void initialize() {
        botList.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(BotGroup group, boolean empty) {
                super.updateItem(group, empty);
                if (empty || group == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Label text = new Label(group.describe());
                text.setWrapText(true);
                text.maxWidthProperty().bind(list.widthProperty().subtract(36));
                setGraphic(text);
                setText(null);
            }
        });

        botList.getSelectionModel().selectedItemProperty()
                .addListener((obs, old, group) -> showGroup(group));
    }

    /**
     * Fills the window. Called once, by the screen that opened it.
     *
     * <p>Grouped by bot id rather than by name: two bots on the same course may be
     * called similar things, and one of them may since have been deleted, which
     * leaves the name blank rather than wrong.</p>
     */
    public void setHistory(List<BotConversation> history) {
        List<BotConversation> all = (history == null) ? List.of() : history;

        // LinkedHashMap so the bots come out in the order she last asked them -
        // the list arrives newest first, so the bot she used most recently is top.
        Map<Integer, List<BotConversation>> byBot = new LinkedHashMap<>();
        Map<Integer, BotConversation> anyOf = new LinkedHashMap<>();
        for (BotConversation c : all) {
            byBot.computeIfAbsent(c.getBotId(), k -> new ArrayList<>()).add(c);
            anyOf.putIfAbsent(c.getBotId(), c);
        }

        List<BotGroup> groups = new ArrayList<>();
        for (Map.Entry<Integer, List<BotConversation>> entry : byBot.entrySet()) {
            BotConversation sample = anyOf.get(entry.getKey());
            groups.add(new BotGroup(sample.getBotName(), sample.getCourseName(),
                                    entry.getValue()));
        }

        botList.setItems(FXCollections.observableArrayList(groups));
        botList.setPlaceholder(new Label("You have not asked a bot anything yet."));

        subtitleLabel.setText(all.isEmpty()
                ? "Nothing yet. Ask one of your course bots a question."
                : all.size() + (all.size() == 1 ? " question" : " questions")
                  + " across " + groups.size()
                  + (groups.size() == 1 ? " bot." : " bots."));

        if (!groups.isEmpty()) {
            botList.getSelectionModel().select(0);
        } else {
            showGroup(null);
        }
    }

    /** Every exchange with one bot, newest first, question above answer. */
    private void showGroup(BotGroup group) {
        exchangeBox.getChildren().clear();
        if (group == null) {
            chosenBotLabel.setText("Choose a bot on the left.");
            return;
        }
        chosenBotLabel.setText(
                ((group.name() == null || group.name().isBlank())
                        ? "A deleted bot" : group.name())
                + "   ·   " + group.courseName());

        for (BotConversation c : group.asked()) {
            Label when = new Label(c.getAskedAt() == null ? "" : c.getAskedAt().format(WHEN));
            when.getStyleClass().add("caption");
            when.setWrapText(true);

            Label question = new Label("You asked:  " + c.getQuestion());
            question.getStyleClass().add("field-label");
            question.setWrapText(true);
            question.maxWidthProperty().bind(exchangeBox.widthProperty().subtract(20));

            Label answer = new Label(c.getAnswer());
            answer.setWrapText(true);
            answer.maxWidthProperty().bind(exchangeBox.widthProperty().subtract(20));

            VBox one = new VBox(4, when, question, answer);
            one.getStyleClass().add("card");
            exchangeBox.getChildren().add(one);
        }
    }

    @FXML
    private void onClose() {
        ((Stage) closeButton.getScene().getWindow()).close();
    }
}
