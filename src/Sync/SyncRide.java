package Sync;

import java.time.Instant;

/**
 * A ride as a service lists it, before its file is fetched.
 *
 * @param id              the service's own id of the ride
 * @param start           when it started
 * @param durationSeconds how long it lasted, with pauses
 * @param link            where its file is, or null when the service has to be asked for that first
 */
public record SyncRide(String id, Instant start, long durationSeconds, String link) {
}
