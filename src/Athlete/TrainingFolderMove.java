package Athlete;

import Fit.TrainingFiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;

/**
 * Copies the rides of an athlete whose settings still name a training folder on the computer (from
 * before rides were only uploaded) into their own rides folder, once. The original folder is only
 * read, never changed. Sub-folders (e.g. {@code 2026/}) are kept, and each file keeps its last change
 * time, so the ride summaries already in the cache are reused instead of reading every file again.
 *
 * When the folder cannot be found right now (an unplugged drive, or a Windows path inside Docker) the
 * setting is kept and the copy is tried again on the next start. A file already in the rides folder
 * (from a copy that stopped half way) is not copied again.
 */
final class TrainingFolderMove {
    private TrainingFolderMove() {
    }

    /** How many files were copied (0 when there was nothing to do or the folder was not found). */
    static int run(String athleteName, Path settingsFile, Path ridesFolder, RideCache cache) throws IOException {
        String legacy = AthleteSettings.legacyDataDirectory(settingsFile);
        if (legacy == null) {
            return 0;
        }
        Path source;
        try {
            source = Path.of(legacy).toAbsolutePath().normalize();
        } catch (InvalidPathException exception) {
            System.err.println("The old training folder of " + athleteName + " is not a valid path: " + legacy
                    + ". Upload the rides instead, then remove " + AthleteSettings.LEGACY_DATA_DIRECTORY
                    + " from " + settingsFile + ".");
            return 0;
        }
        if (!Files.isDirectory(source)) {
            System.err.println("The old training folder of " + athleteName + " was not found: " + source
                    + ". Its rides will be copied in when it can be found on a later start.");
            return 0;
        }

        List<Path> files = TrainingFiles.list(source);
        System.out.println("Copying " + files.size() + " training file(s) of " + athleteName + " from " + source
                + " into " + ridesFolder.toAbsolutePath().normalize() + " (only once; the original folder is not changed)...");
        Map<String, RideCache.CachedFile> cached = cache.files();
        int copied = 0;
        for (Path file : files) {
            Path target = ridesFolder.resolve(source.relativize(file).toString()).normalize();
            if (!target.startsWith(ridesFolder.normalize())) {
                continue; // never outside the rides folder
            }
            if (!Files.exists(target)) {
                Files.createDirectories(target.getParent());
                Files.copy(file, target, StandardCopyOption.COPY_ATTRIBUTES);
                copied++;
                if (copied % 100 == 0) {
                    System.out.println("  " + copied + " of " + files.size() + " copied");
                }
            }
            RideCache.CachedFile entry = cached.get(file.toAbsolutePath().normalize().toString());
            if (entry != null) {
                cache.storeFile(target.toAbsolutePath().normalize().toString(), entry);
            }
        }
        AthleteSettings.forgetLegacyDataDirectory(settingsFile);
        System.out.println("Copied " + copied + " training file(s) of " + athleteName + ". From now on rides are added by uploading them.");
        return copied;
    }
}
