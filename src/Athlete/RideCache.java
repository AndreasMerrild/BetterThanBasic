package Athlete;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * A small SQLite file per athlete that remembers what was worked out from their training files, so
 * the files are not all read again on every start, plus what the rider typed in (notes, distances).
 *
 * It holds no ride data of its own: the training files in the athlete's folder are the only source
 * and are never changed. Deleting this file loses only the notes and typed-in distances.
 *
 * <ul>
 *   <li>{@code files}: per training file (absolute path), its size and last change when it was read,
 *       and the ride summary worked out from it (null when the file could not be read).</li>
 *   <li>{@code edits}: per ride (start time in epoch ms, so it survives renaming or moving the
 *       file), the rider's notes and typed-in distance.</li>
 * </ul>
 */
final class RideCache {
    /** What was worked out from one training file when it had this size and last change. */
    record CachedFile(long size, long modified, int version, Long startTime, String summary) {
        boolean matches(long size, long modified, int version) {
            return this.size == size && this.modified == modified && this.version == version;
        }
    }

    private final String url;

    RideCache(Path file) throws IOException {
        this.url = "jdbc:sqlite:" + file.toAbsolutePath();
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
        } catch (IOException exception) {
            throw new IOException("Could not create the folder for " + file + ": " + exception.getMessage(), exception);
        }
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS files ("
                    + "path TEXT PRIMARY KEY, size INTEGER, modified INTEGER, version INTEGER,"
                    + " start_time INTEGER, summary TEXT)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS edits ("
                    + "start_time INTEGER PRIMARY KEY, notes TEXT, distance_km REAL)");
        } catch (SQLException exception) {
            throw new IOException("Could not open the ride cache: " + exception.getMessage(), exception);
        }
    }

    /** Every remembered training file, by absolute path. */
    Map<String, CachedFile> files() throws IOException {
        try (Connection connection = connect(); Statement statement = connection.createStatement();
             ResultSet r = statement.executeQuery(
                     "SELECT path, size, modified, version, start_time, summary FROM files")) {
            Map<String, CachedFile> files = new HashMap<>();
            while (r.next()) {
                long start = r.getLong(5);
                Long startTime = r.wasNull() ? null : start;
                files.put(r.getString(1), new CachedFile(r.getLong(2), r.getLong(3), r.getInt(4), startTime,
                        r.getString(6)));
            }
            return files;
        } catch (SQLException exception) {
            throw new IOException("Could not read the ride cache: " + exception.getMessage(), exception);
        }
    }

    void storeFile(String path, CachedFile file) throws IOException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT OR REPLACE INTO files (path, size, modified, version, start_time, summary)"
                             + " VALUES (?,?,?,?,?,?)")) {
            set(statement, path, file.size(), file.modified(), file.version(), file.startTime(), file.summary());
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new IOException("Could not write the ride cache: " + exception.getMessage(), exception);
        }
    }

    /** Forgets every training file that is not in {@code paths} (it was deleted, or another folder was chosen). */
    void keepOnly(Set<String> paths) throws IOException {
        try (Connection connection = connect()) {
            connection.setAutoCommit(false);
            try (Statement select = connection.createStatement();
                 ResultSet r = select.executeQuery("SELECT path FROM files");
                 PreparedStatement delete = connection.prepareStatement("DELETE FROM files WHERE path = ?")) {
                while (r.next()) {
                    if (!paths.contains(r.getString(1))) {
                        delete.setString(1, r.getString(1));
                        delete.addBatch();
                    }
                }
                delete.executeBatch();
                connection.commit();
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            }
        } catch (SQLException exception) {
            throw new IOException("Could not write the ride cache: " + exception.getMessage(), exception);
        }
    }

    /** Every typed-in distance in km, by ride start time. */
    Map<Long, Double> editedDistances() throws IOException {
        try (Connection connection = connect(); Statement statement = connection.createStatement();
             ResultSet r = statement.executeQuery(
                     "SELECT start_time, distance_km FROM edits WHERE distance_km IS NOT NULL")) {
            Map<Long, Double> distances = new HashMap<>();
            while (r.next()) {
                distances.put(r.getLong(1), r.getDouble(2));
            }
            return distances;
        } catch (SQLException exception) {
            throw new IOException("Could not read the ride cache: " + exception.getMessage(), exception);
        }
    }

    /** The rider's notes on the ride starting at {@code startTime}; "" when there are none. */
    String notes(long startTime) throws IOException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("SELECT notes FROM edits WHERE start_time = ?")) {
            statement.setLong(1, startTime);
            try (ResultSet r = statement.executeQuery()) {
                String notes = r.next() ? r.getString(1) : null;
                return notes == null ? "" : notes;
            }
        } catch (SQLException exception) {
            throw new IOException("Could not read the ride cache: " + exception.getMessage(), exception);
        }
    }

    /** Saves the rider's notes (empty text clears them). */
    void storeNotes(long startTime, String notes) throws IOException {
        storeEdit(startTime, "notes", notes == null || notes.isBlank() ? null : notes);
    }

    /** Saves a typed-in distance; null goes back to the recorded one. */
    void storeEditedDistance(long startTime, Double kilometers) throws IOException {
        storeEdit(startTime, "distance_km", kilometers);
    }

    /** Forgets the rider's notes and typed-in distance of the ride starting at {@code startTime}, as when it is deleted. */
    void forgetEdits(long startTime) throws IOException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM edits WHERE start_time = ?")) {
            statement.setLong(1, startTime);
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new IOException("Could not write the ride cache: " + exception.getMessage(), exception);
        }
    }

    /** Sets one column of a ride's edits, and drops the row when nothing is left in it. */
    private void storeEdit(long startTime, String column, Object value) throws IOException {
        try (Connection connection = connect();
             PreparedStatement insert = connection.prepareStatement(
                     "INSERT OR IGNORE INTO edits (start_time) VALUES (?)");
             PreparedStatement update = connection.prepareStatement(
                     "UPDATE edits SET " + column + " = ? WHERE start_time = ?");
             PreparedStatement clean = connection.prepareStatement(
                     "DELETE FROM edits WHERE start_time = ? AND notes IS NULL AND distance_km IS NULL")) {
            insert.setLong(1, startTime);
            insert.executeUpdate();
            set(update, value, startTime);
            update.executeUpdate();
            clean.setLong(1, startTime);
            clean.executeUpdate();
        } catch (SQLException exception) {
            throw new IOException("Could not write the ride cache: " + exception.getMessage(), exception);
        }
    }

    /**
     * Copies the notes and typed-in distances out of an old training database (from before rides were
     * read straight from the athlete's folder), once: only while this cache has no edits yet.
     * The old database is only read; it can be deleted afterwards. Returns how many rides were copied.
     */
    int copyEditsFrom(Path legacyDatabase) throws IOException {
        if (legacyDatabase == null || !Files.isRegularFile(legacyDatabase)) {
            return 0;
        }
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            try (ResultSet r = statement.executeQuery("SELECT COUNT(*) FROM edits")) {
                if (r.next() && r.getLong(1) > 0) {
                    return 0;
                }
            }
            statement.executeUpdate("ATTACH DATABASE '" + legacyDatabase.toAbsolutePath().toString().replace("'", "''")
                    + "' AS legacy");
            try {
                if (!hasEditColumns(statement)) {
                    return 0;
                }
                return statement.executeUpdate("INSERT OR IGNORE INTO edits (start_time, notes, distance_km)"
                        + " SELECT start_time, notes, edited_distance_km FROM legacy.activities"
                        + " WHERE start_time IS NOT NULL AND (notes IS NOT NULL OR edited_distance_km IS NOT NULL)");
            } finally {
                statement.executeUpdate("DETACH DATABASE legacy");
            }
        } catch (SQLException exception) {
            System.err.println("Could not copy notes from " + legacyDatabase + ": " + exception.getMessage());
            return 0;
        }
    }

    /** Whether the attached old database has the notes and edited-distance columns. */
    private static boolean hasEditColumns(Statement statement) throws SQLException {
        boolean notes = false;
        boolean distance = false;
        try (ResultSet columns = statement.executeQuery("PRAGMA legacy.table_info(activities)")) {
            while (columns.next()) {
                String name = columns.getString("name");
                notes |= "notes".equalsIgnoreCase(name);
                distance |= "edited_distance_km".equalsIgnoreCase(name);
            }
        }
        return notes && distance;
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(url);
    }

    private static void set(PreparedStatement statement, Object... values) throws SQLException {
        for (int index = 0; index < values.length; index++) {
            if (values[index] == null) {
                statement.setNull(index + 1, Types.NULL);
            } else {
                statement.setObject(index + 1, values[index]);
            }
        }
    }
}
