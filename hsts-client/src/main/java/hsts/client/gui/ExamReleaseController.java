package hsts.client.gui;

import hsts.common.entity.Exam;
import hsts.common.entity.ExamExecution;
import hsts.common.protocol.ExamReleaseRequest;
import hsts.common.protocol.Request;
import hsts.common.protocol.RequestType;
import hsts.common.protocol.Response;
import hsts.common.util.ExecutionCode;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * SUC-6 / מתווה scenario 5: the release screen.
 *
 * <p>Pick an approved exam, choose when students may start, choose the code, and
 * release. The same exam may be released again later for another class - each
 * release is a separate sitting.</p>
 */
public class ExamReleaseController extends GUIScreen {

    private static final String REQ_RELEASABLE = "r.releasable";
    private static final String REQ_MINE       = "r.mine";
    private static final String REQ_CODE       = "r.code";
    private static final String REQ_RELEASE    = "r.release";

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm");

    @FXML private Label  subtitleLabel;
    @FXML private Button backButton;

    @FXML private Label            releasableCountLabel;
    @FXML private javafx.scene.layout.VBox approvedFilterHolder;

    /** Everything the server sent, before filtering. */
    private final java.util.List<Exam> allApproved = new java.util.ArrayList<>();

    /** Search, plus a button per course and per author. */
    private final FilterBar<Exam> approvedFilter = new FilterBar<>();
    @FXML private ListView<Exam>   approvedList;

    @FXML private Label      chosenExamLabel;
    @FXML private Label      chosenExamMetaLabel;
    @FXML private DatePicker openDate;
    @FXML private Spinner<Integer> openHour;
    @FXML private Spinner<Integer> openMinute;
    @FXML private Button     nowButton;
    @FXML private DatePicker closeDate;
    @FXML private Spinner<Integer> closeHour;
    @FXML private Spinner<Integer> closeMinute;
    @FXML private TextField  codeField;
    @FXML private Button     generateButton;
    @FXML private Spinner<Integer> durationSpinner;
    @FXML private Spinner<Integer> attemptsSpinner;
    @FXML private Button     releaseButton;
    @FXML private Label      statusLabel;

    @FXML private ListView<ExamExecution> executionList;
    @FXML private Button releaseAgainButton;

    // ----- the four steps -----
    @FXML private Label  stepCountLabel;
    @FXML private Label  stepTitleLabel;
    @FXML private javafx.scene.layout.HBox step1Pane;
    @FXML private javafx.scene.layout.VBox step2Pane;
    @FXML private javafx.scene.layout.VBox step3Pane;
    @FXML private javafx.scene.layout.VBox step4Pane;
    @FXML private Button prevStepButton;
    @FXML private Button nextStepButton;
    @FXML private Label  reviewLabel;

    private static final int LAST_STEP = 4;

    private static final String[] STEP_TITLES = {
            "Which exam are you releasing?",
            "When may they sit it?",
            "The code, the time and the tries",
            "Check it, then release"
    };

    /** 1-based, because that is what the screen says. */
    private int currentStep = 1;

    /** The approved exam version chosen on the left, or null. */
    private Exam chosen;

    @FXML
    private void initialize() {
        bindStatusLabel(statusLabel);
        subtitleLabel.setText("Only approved exams can be released. "
                            + "The same exam may be released more than once.");

        openHour.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 23, 9));
        openMinute.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 59, 0, 5));
        closeHour.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 23, 12));
        closeMinute.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 59, 0, 5));
        durationSpinner.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 600, 60, 5));
        attemptsSpinner.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 10, 1));

        openDate.setValue(LocalDate.now());
        closeDate.setValue(LocalDate.now());

        // The dot marks an exam of HERS approved since she last opened this screen.
        // The badge on the menu counts the same exams; this says which they are.
        useWrappingCells(approvedList, e ->
                e.describe() + "  ·  v" + e.getVersion() + "  ·  " + e.getCourseName()
              + "\nby " + e.getAuthorName() + "  ·  " + e.getDurationMinutes() + " min"
              + (e.isNewlyApproved() ? "\nApproved since you last looked." : ""),
                Exam::isNewlyApproved);

        useWrappingCells(executionList, x ->
                "Code " + x.getExecutionCode() + "  ·  " + x.describeExam()
                        + " v" + x.getExamVersion()
              + "\n" + x.getOpenTime().format(WHEN) + "  →  " + x.getCloseTime().format(WHEN)
              + "\n" + x.getAllocatedDuration() + " min  ·  "
                     + attemptsText(x.getMaxAttempts()) + "  ·  " + describeState(x));

        approvedList.getSelectionModel().selectedItemProperty()
                .addListener((obs, old, exam) -> chooseExam(exam));

        executionList.getSelectionModel().selectedItemProperty()
                .addListener((obs, old, sitting) ->
                        releaseAgainButton.setDisable(sitting == null));

        approvedFilterHolder.getChildren().add(approvedFilter);
        approvedFilter.searchingIn(e -> e.describe() + " " + e.getCourseName()
                                      + " " + e.getAuthorName())
                      .onChanged(this::showApproved);

        controller.setResponseHandler(this::onServerResponse);
        controller.setConnectionLostHandler(this::showError);

        chooseExam(null);
        showStep(1);
        reload();
        send(RequestType.EXECUTION_SUGGEST_CODE, null, REQ_CODE);
    }

    // -----------------------------------------------------------------
    //  Moving between the steps
    // -----------------------------------------------------------------

    /**
     * Shows one step and hides the other three.
     *
     * <p>The panes hold the controls this screen has always had. Only which of
     * them is on screen changes, so nothing here alters what a button does.</p>
     */
    private void showStep(int step) {
        currentStep = Math.max(1, Math.min(LAST_STEP, step));

        javafx.scene.Node[] panes = { step1Pane, step2Pane, step3Pane, step4Pane };
        for (int i = 0; i < panes.length; i++) {
            boolean showing = (i + 1) == currentStep;
            panes[i].setVisible(showing);
            panes[i].setManaged(showing);
        }

        stepCountLabel.setText("STEP " + currentStep + " OF " + LAST_STEP);
        stepTitleLabel.setText(STEP_TITLES[currentStep - 1]);

        prevStepButton.setDisable(currentStep == 1);
        nextStepButton.setVisible(currentStep < LAST_STEP);
        nextStepButton.setManaged(currentStep < LAST_STEP);

        if (currentStep == LAST_STEP) {
            describeForReview();
        }
    }

    @FXML
    private void onNextStep() {
        String problem = whyCannotLeave(currentStep);
        if (problem != null) {
            showError(problem);
            return;
        }
        clearMessage();
        showStep(currentStep + 1);
    }

    @FXML
    private void onPreviousStep() {
        clearMessage();
        showStep(currentStep - 1);
    }

    /**
     * Why she cannot move on yet, or null when she can.
     *
     * <p>These are the same rules {@code onRelease} has always enforced, said at
     * the moment they are broken rather than at the end. The prerequisite the old
     * layout never stated is the first of them: nothing about a sitting can be
     * decided until there is an approved exam to sit.</p>
     *
     * <p>The server checks every one of these again, and that is the check that
     * decides. This only saves her a round trip and puts the cursor in the right
     * place.</p>
     */
    private String whyCannotLeave(int step) {
        switch (step) {
            case 1 -> {
                if (chosen == null) {
                    return "Choose an approved exam from the list first. If the list "
                         + "is empty, none of your exams has been approved yet.";
                }
            }
            case 2 -> {
                LocalDateTime open = readMoment(openDate, openHour, openMinute);
                LocalDateTime close = readMoment(closeDate, closeHour, closeMinute);
                if (open == null || close == null) {
                    return "Set both dates.";
                }
                if (!close.isAfter(open)) {
                    return "The closing moment must be after the opening moment.";
                }
            }
            case 3 -> {
                String codeProblem = ExecutionCode.describeProblem(codeField.getText());
                if (codeProblem != null) {
                    codeField.requestFocus();
                    return codeProblem;
                }
            }
            default -> { }
        }
        return null;
    }

    /** Step 4 in words: exactly what the class is about to be given. */
    private void describeForReview() {
        if (chosen == null) {
            reviewLabel.setText("No exam chosen. Go back to step 1.");
            return;
        }
        LocalDateTime open = readMoment(openDate, openHour, openMinute);
        LocalDateTime close = readMoment(closeDate, closeHour, closeMinute);

        StringBuilder text = new StringBuilder();
        text.append("Exam:  ").append(chosen.describe())
            .append("  ·  version ").append(chosen.getVersion())
            .append("\nCourse:  ").append(chosen.getCourseName())
            .append("\nWritten by:  ").append(chosen.getAuthorName())
            .append("\n\nOpens:  ").append(open == null ? "(not set)" : open.format(WHEN))
            .append("\nCloses:  ").append(close == null ? "(not set)" : close.format(WHEN))
            .append("\n\nCode you read out:  ").append(
                    codeField.getText() == null || codeField.getText().isBlank()
                            ? "(none)" : codeField.getText().trim().toUpperCase())
            .append("\nMinutes allowed:  ").append(durationSpinner.getValue())
            .append("\nAttempts allowed:  ").append(attemptsText(attemptsSpinner.getValue()))
            .append("\n\nThe minutes start when each girl types her identity number. ")
            .append("Anybody still working when the closing moment arrives is handed in ")
            .append("automatically, however much of her own time is left.");
        reviewLabel.setText(text.toString());
    }

    private void reload() {
        send(RequestType.EXECUTION_RELEASABLE_EXAMS, null, REQ_RELEASABLE);
        send(RequestType.EXECUTION_LIST_MINE, null, REQ_MINE);
    }

    // -----------------------------------------------------------------
    //  Buttons
    // -----------------------------------------------------------------

    /** Re-applies the filters to the approved list. */
    private void showApproved() {
        approvedList.setItems(FXCollections.observableArrayList(
                approvedFilter.apply(allApproved)));
    }

    @FXML
    private void onSetNow() {
        LocalDateTime now = LocalDateTime.now();
        openDate.setValue(now.toLocalDate());
        openHour.getValueFactory().setValue(now.getHour());
        openMinute.getValueFactory().setValue(now.getMinute());

        // ...and an end an hour later, because a sitting that opens now and closes
        // at whatever the boxes happened to hold is either already over or open for
        // days. An hour is a sensible default for a class sitting down now; she can
        // still type anything she likes over it.
        LocalDateTime end = now.plusHours(1);
        closeDate.setValue(end.toLocalDate());
        closeHour.getValueFactory().setValue(end.getHour());
        closeMinute.getValueFactory().setValue(end.getMinute());

        showMessage("Opens now and closes at " + String.format("%02d:%02d", end.getHour(),
                end.getMinute()) + ". Change either if you need to.");
    }

    @FXML
    private void onGenerate() {
        send(RequestType.EXECUTION_SUGGEST_CODE, null, REQ_CODE);
    }

    /**
     * Release the same exam again - a second class, or a re-sit (requirement 36).
     *
     * <p>The sitting already knows which exam it was, so making her find it again in
     * the list on the left is work the screen can do for her. Her minutes and
     * attempts come across too, because "release it again" usually means the same
     * way.</p>
     *
     * <p>Two things deliberately do <b>not</b> come across. The <b>window</b>, because
     * a sitting that ran last Tuesday cannot run then again and a copied date would
     * be wrong every single time. And the <b>code</b>, because it is the one thing
     * that must differ: two live sittings sharing a code is two classes able to open
     * each other's paper. A fresh one is fetched instead.</p>
     */
    @FXML
    private void onReleaseAgain() {
        ExamExecution previous = executionList.getSelectionModel().getSelectedItem();
        if (previous == null) {
            showError("Choose one of your released sittings first.");
            return;
        }

        Exam sameVersion = null;
        Exam anyVersion = null;
        for (Exam approved : allApproved) {
            if (!approved.getExamId().equals(previous.getExamId())) {
                continue;
            }
            if (approved.getVersion() == previous.getExamVersion()) {
                sameVersion = approved;
            }
            if (anyVersion == null || approved.getVersion() > anyVersion.getVersion()) {
                anyVersion = approved;
            }
        }

        Exam target = (sameVersion != null) ? sameVersion : anyVersion;
        if (target == null) {
            // It was approved when it went out; it need not still be. An edit since
            // then makes a new version that needs approving on its own.
            showError("No approved version of " + previous.describeExam()
                    + " can be released now. It may have been edited since, and the "
                    + "new version still needs the coordinator's approval.");
            return;
        }

        // Show it as chosen in the list too when the filters have not hidden it, so
        // the left and right sides agree about what is happening.
        if (approvedList.getItems().contains(target)) {
            approvedList.getSelectionModel().select(target);
        }
        chooseExam(target);

        durationSpinner.getValueFactory().setValue(previous.getAllocatedDuration());
        attemptsSpinner.getValueFactory().setValue(previous.getMaxAttempts());
        send(RequestType.EXECUTION_SUGGEST_CODE, null, REQ_CODE);

        showStep(2);
        if (sameVersion == null) {
            showMessage("Version " + previous.getExamVersion() + " is no longer approved, "
                    + "so this is version " + target.getVersion() + ". Set a new date - "
                    + "the code will be a new one.");
        } else {
            showMessage("Same exam, same " + previous.getAllocatedDuration()
                    + " minutes and " + attemptsText(previous.getMaxAttempts())
                    + ". Set a new date - the code will be a new one.");
        }
    }

    @FXML
    private void onRelease() {
        if (chosen == null) {
            showError("Choose an approved exam from the list on the left.");
            return;
        }

        LocalDateTime open = readMoment(openDate, openHour, openMinute);
        LocalDateTime close = readMoment(closeDate, closeHour, closeMinute);
        if (open == null || close == null) {
            showError("Set both dates.");
            return;
        }

        // Checked here for speed; the server checks all of it again, and that is
        // the check that decides.
        String codeProblem = ExecutionCode.describeProblem(codeField.getText());
        if (codeProblem != null) {
            showError(codeProblem);
            codeField.requestFocus();
            return;
        }
        if (!close.isAfter(open)) {
            showError("The closing moment must be after the opening moment.");
            return;
        }

        releaseButton.setDisable(true);
        showMessage("Releasing...");
        send(RequestType.EXECUTION_RELEASE,
             new ExamReleaseRequest(chosen.getExamId(), chosen.getVersion(), open, close,
                                    codeField.getText().trim(),
                                    durationSpinner.getValue(), attemptsSpinner.getValue()),
             REQ_RELEASE);
    }

    @FXML
    private void onBack() {
        switchTo("/fxml/MainMenu.fxml");
    }

    // -----------------------------------------------------------------
    //  Replies
    // -----------------------------------------------------------------

    @SuppressWarnings("unchecked")
    private void onServerResponse(Response response) {
        String id = response.getRequestId();
        if (id == null) {
            return;
        }
        if (!response.isOk()) {
            releaseButton.setDisable(false);
            showError(response.getMessage());
            return;
        }

        switch (id) {
            case REQ_RELEASABLE -> {
                List<Exam> approved = (List<Exam>) response.getPayload();
                allApproved.clear();
                allApproved.addAll(approved);
                // Buttons built from what actually arrived: a course with no approved
                // exam should not have a button that can only ever show nothing.
                approvedFilter.clearGroups();
                approvedFilter.withButtons("COURSE",
                        FilterBar.distinct(approved, Exam::describeCourse),
                        (exam, choice) -> choice.equals(exam.describeCourse()));
                approvedFilter.withButtons("WRITTEN BY",
                        FilterBar.distinct(approved, Exam::getAuthorName),
                        (exam, choice) -> choice.equals(exam.getAuthorName()));
                showApproved();
                releasableCountLabel.setText(approved.size() + " ready");
                if (approved.isEmpty()) {
                    showMessage(response.getMessage());
                }
            }
            case REQ_MINE -> executionList.setItems(
                    FXCollections.observableArrayList((List<ExamExecution>) response.getPayload()));
            case REQ_CODE -> codeField.setText((String) response.getPayload());
            case REQ_RELEASE -> {
                releaseButton.setDisable(false);
                ExamExecution released = (ExamExecution) response.getPayload();
                showSuccess(response.getMessage());
                reload();
                // A fresh code, so releasing again for another class does not
                // silently reuse the one just handed out.
                send(RequestType.EXECUTION_SUGGEST_CODE, null, REQ_CODE);
                if (released != null) {
                    chosenExamMetaLabel.setText("Last released with code "
                            + released.getExecutionCode() + ".");
                }
                // Back to the start, where the sitting she has just created is now
                // in "already released by you" - which is the proof it worked, and
                // the place she would begin from to release it to another class.
                showStep(1);
            }
            default -> { }
        }
    }

    // -----------------------------------------------------------------
    //  Display
    // -----------------------------------------------------------------

    private void chooseExam(Exam exam) {
        chosen = exam;
        if (exam == null) {
            chosenExamLabel.setText("No exam chosen");
            chosenExamMetaLabel.setText("Pick an approved exam on the left.");
            releaseButton.setDisable(true);
            return;
        }
        chosenExamLabel.setText("Exam " + exam.getExamId() + "   ·   version " + exam.getVersion());
        chosenExamMetaLabel.setText(exam.getCourseName() + "   ·   written by "
                + exam.getAuthorName() + "   ·   " + exam.getDurationMinutes()
                + " minutes as written");
        // Default the allotted time to what the exam itself says, which is what
        // the teacher almost always wants.
        durationSpinner.getValueFactory().setValue(exam.getDurationMinutes());
        releaseButton.setDisable(false);
        // Deliberately not jumping to step 2. Choosing is the work of step 1, and
        // she may well want to check the "already released" list beside it before
        // moving on. Saying what comes next is enough.
        showMessage("Chosen. Press Next to say when they may sit it.");
    }

    private LocalDateTime readMoment(DatePicker date, Spinner<Integer> hour, Spinner<Integer> minute) {
        LocalDate day = date.getValue();
        if (day == null) {
            return null;
        }
        return LocalDateTime.of(day, LocalTime.of(hour.getValue(), minute.getValue()));
    }

    /** Past, running, or still to come - at a glance. */
    private String describeState(ExamExecution execution) {
        LocalDateTime now = LocalDateTime.now();
        if (execution.isNotYetOpenAt(now)) {
            return "opens later";
        }
        if (execution.hasClosedAt(now)) {
            return "closed to new starts";
        }
        return "OPEN NOW";
    }

    private static String attemptsText(int attempts) {
        return attempts == 1 ? "1 attempt" : attempts + " attempts";
    }

    private void send(RequestType type, Object payload, String requestId) {
        try {
            controller.send(new Request(type, payload, requestId));
        } catch (Exception e) {
            showError("Could not reach the server: " + e.getMessage());
        }
    }
}
