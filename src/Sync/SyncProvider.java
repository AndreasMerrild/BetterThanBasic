package Sync;

import java.util.List;

/**
 * A service that an athlete's rides can be fetched from, e.g. {@link WahooProvider}. It only knows how to talk
 * to that service; everything else (logging in, what was fetched before, saving the rides) is the same for all
 * of them and done by {@link SyncService}.
 *
 * To add a service, write a class that implements this and add it to {@link SyncService#PROVIDERS}. The sync
 * page shows every service in that list, so nothing in the frontend has to change.
 */
public interface SyncProvider {
    /** A short name for files and addresses, only lower-case letters; never change it, saved accounts use it. */
    String id();

    /** The name people know the service by. */
    String name();

    /** Where a developer app is made for this service; its ID is needed to log in. */
    String developerSite();

    /** Whether the service only accepts a redirect address that starts with https. */
    boolean needsHttps();

    /** What to do on the {@link #developerSite} before the first login, one sentence per step. */
    List<String> setupSteps();

    /** How to log in at this service. */
    OAuth oauth();

    /** The name on the account that was logged in to, to show whose rides are fetched. */
    String accountName(SyncTokens tokens) throws SyncException;

    /** One page of the account's rides, latest first; the first page is 1. Only rides on a bike. */
    SyncPage rides(SyncTokens tokens, int page) throws SyncException;

    /** The ride's FIT file, or null when the service has none for it. */
    byte[] download(SyncTokens tokens, SyncRide ride) throws SyncException;

    /** Tells the service that this app may no longer read the account. */
    void disconnect(SyncTokens tokens) throws SyncException;
}
