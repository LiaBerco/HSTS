package hsts.common.protocol;

import hsts.common.enums.DifficultyLevel;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One line of an automatic exam request: "five medium questions on Fractions".
 *
 * <p>מתווה scenario 3 and requirement 28 ask for automatic building by
 * "מספר שאלות כולל, פילוח על פי נושאים ורמת קושי" - a total number, split by
 * topic and difficulty. A list of these expresses exactly that: each line fixes
 * the topics, a difficulty and a count, and the total is their sum.</p>
 *
 * <p>Either constraint may be left blank to mean "any", so a teacher who only
 * cares about the mix of difficulty is not forced to name topics she does not
 * mind about.</p>
 *
 * <h2>Why a line may name several topics</h2>
 *
 * <p>It used to hold exactly one. A teacher who wanted "four hard questions, from
 * Fractions or Decimals" had to write two lines and split the four herself - and
 * splitting it two and two is <em>not</em> what she asked for, because it forces a
 * shape on the paper that the bank may not be the right size for. Requirement 28
 * says the split is "על פי נושאים", topics plural, and one topic per line could
 * not express it. Several topics on a line mean <b>any of these</b>.</p>
 */
public class QuestionQuota implements Serializable {

    private static final long serialVersionUID = 2L;

    /** Empty means any topic. Never null. */
    private final List<String> topics;

    /** Null means any difficulty. */
    private final DifficultyLevel difficulty;

    private final int count;

    /** One topic, or null for any. Kept because most lines still name just one. */
    public QuestionQuota(String topic, DifficultyLevel difficulty, int count) {
        this(topic == null || topic.isBlank() ? List.of() : List.of(topic.trim()),
             difficulty, count);
    }

    /**
     * Any of these topics, or an empty list for any topic at all.
     *
     * <p>A named method rather than a second constructor on purpose.
     * {@code new QuestionQuota(null, null, 3)} - which several callers write to
     * mean "any topic, any difficulty" - would otherwise be ambiguous between
     * {@code String} and {@code List<String>} and stop compiling.</p>
     */
    public static QuestionQuota anyOfTopics(List<String> topics,
                                            DifficultyLevel difficulty, int count) {
        return new QuestionQuota(topics, difficulty, count);
    }

    private QuestionQuota(List<String> topics, DifficultyLevel difficulty, int count) {
        List<String> cleaned = new ArrayList<>();
        if (topics != null) {
            for (String topic : topics) {
                if (topic != null && !topic.isBlank()) {
                    cleaned.add(topic.trim());
                }
            }
        }
        this.topics = Collections.unmodifiableList(cleaned);
        this.difficulty = difficulty;
        this.count = count;
    }

    /** Every topic this line accepts. Empty means any. Never null. */
    public List<String> getTopics() {
        return topics;
    }

    /**
     * The first topic, or null.
     *
     * <p>Here because a line named exactly one topic for most of this project's
     * life and several places still read it that way. Anything deciding whether a
     * question <em>fits</em> must use {@link #matchesTopic} instead, or a line
     * naming three topics would silently match only the first.</p>
     */
    public String getTopic() {
        return topics.isEmpty() ? null : topics.get(0);
    }

    public DifficultyLevel getDifficulty() { return difficulty; }
    public int getCount()                  { return count; }

    public boolean isAnyTopic() {
        return topics.isEmpty();
    }

    public boolean isAnyDifficulty() {
        return difficulty == null;
    }

    /** True when a question on this topic belongs to this line. */
    public boolean matchesTopic(String questionTopic) {
        if (isAnyTopic()) {
            return true;
        }
        for (String wanted : topics) {
            if (wanted.equalsIgnoreCase(questionTopic)) {
                return true;
            }
        }
        return false;
    }

    /** Wording used both on screen and inside the "not enough questions" message. */
    public String describe() {
        String topicPart;
        if (isAnyTopic()) {
            topicPart = "any topic";
        } else if (topics.size() == 1) {
            topicPart = "\"" + topics.get(0) + "\"";
        } else {
            // "or", not a bare list: she needs to see that one question from any of
            // them satisfies the line, not one from each.
            topicPart = "\"" + String.join("\" or \"", topics) + "\"";
        }
        String levelPart = isAnyDifficulty() ? "any difficulty" : difficulty.getDisplayName();
        return count + " × " + topicPart + " / " + levelPart;
    }

    @Override
    public String toString() {
        return describe();
    }
}
