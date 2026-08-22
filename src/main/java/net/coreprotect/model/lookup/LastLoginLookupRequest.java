package net.coreprotect.model.lookup;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable state used to repeat a paged last-login lookup. */
public final class LastLoginLookupRequest {

    private final List<String> users;
    private final long inactiveSeconds;
    private final String inactiveInput;
    private final long cutoffTime;
    private final int displayResults;

    public LastLoginLookupRequest(List<String> users, long inactiveSeconds, String inactiveInput, long cutoffTime, int displayResults) {
        this.users = Collections.unmodifiableList(new ArrayList<>(users));
        this.inactiveSeconds = inactiveSeconds;
        this.inactiveInput = inactiveInput;
        this.cutoffTime = cutoffTime;
        this.displayResults = displayResults;
    }

    public List<String> getUsers() {
        return users;
    }

    public long getInactiveSeconds() {
        return inactiveSeconds;
    }

    public String getInactiveInput() {
        return inactiveInput;
    }

    public long getCutoffTime() {
        return cutoffTime;
    }

    public int getDisplayResults() {
        return displayResults;
    }
}
