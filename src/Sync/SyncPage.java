package Sync;

import java.util.List;

/**
 * One page of the rides a service lists.
 *
 * @param rides the rides on it, latest first
 * @param last  whether there are no more pages after it
 */
public record SyncPage(List<SyncRide> rides, boolean last) {
    public SyncPage {
        rides = List.copyOf(rides);
    }
}
