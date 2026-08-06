package hsts.common.protocol;

import java.io.Serializable;

/**
 * Deleting a course bot, and what happens to what the students already asked it.
 *
 * <p>The teacher makes the call, on the screen, before anything is destroyed.
 * {@code תיאור מערכת} §6.3 says the system keeps the questions and the answers and
 * that each girl may read her own history; a plain delete throws that away. Rather
 * than pick one of those for her, the screen asks.</p>
 *
 * <p>{@code keepHistory = true} retires the bot but leaves every conversation
 * readable. {@code false} is the older behaviour: the bot and its history go
 * together.</p>
 */
public class BotDeleteRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private final int botId;
    private final boolean keepHistory;

    public BotDeleteRequest(int botId, boolean keepHistory) {
        this.botId = botId;
        this.keepHistory = keepHistory;
    }

    public int getBotId()          { return botId; }
    public boolean isKeepHistory() { return keepHistory; }
}
