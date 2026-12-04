package com.modernchat.util;

import lombok.extern.slf4j.Slf4j;
import net.runelite.client.util.Filepath;

import java.io.IOException;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

@Slf4j
public final class FilepathUtil
{
    private FilepathUtil() {}

    /**
     * Writes a sibling temp file and swaps it in, so a crash mid-write can never
     * leave the target empty or half written.
     */
    public static void writeAtomic(Filepath file, String content) throws IOException {
        Filepath tmp = file.getParent().createTempFile(file.getFileName() + ".", ".tmp");
        try {
            tmp.write(content, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            try {
                tmp.moveTo(file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                // Not every file system can move atomically; fall back to a plain replace,
                // which rethrows if the move itself is what failed
                log.debug("Atomic move unavailable for {}, replacing instead", file, e);
                tmp.moveTo(file, StandardCopyOption.REPLACE_EXISTING);
            }
            tmp = null;
        } finally {
            if (tmp != null) {
                try {
                    tmp.deleteIfExists();
                } catch (IOException e) {
                    log.debug("Failed to delete temp file: {}", tmp, e);
                }
            }
        }
    }
}
