package com.example.app.storage;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Makes sure Monday runs only once. Two running copies would overwrite each other's data, and
 * since Monday can hide in the tray, starting it twice happens easily.
 * The first copy locks a file. A second copy can't, so it leaves a "please show yourself"
 * file for the first one and exits.
 */
public final class SingleInstance {

    private static final Path LOCK_FILE = StickerStorage.dataFolder().resolve("running.lock");
    private static final Path SHOW_REQUEST = StickerStorage.dataFolder().resolve("show-request");

    /** Kept in a field, because the lock is released when this object is garbage collected. */
    private static FileLock lock;

    private SingleInstance() {
    }

    /** True if this is the only running copy. */
    public static boolean claim() {
        try {
            Files.createDirectories(LOCK_FILE.getParent());
            FileChannel channel = FileChannel.open(LOCK_FILE, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            lock = channel.tryLock();
            if (lock == null) {
                channel.close();
                Files.writeString(SHOW_REQUEST, "");
                return false;
            }
            Files.deleteIfExists(SHOW_REQUEST);
            return true;
        } catch (IOException e) {
            System.err.println("Could not check for a second copy: " + e.getMessage());
            return true; // better to run twice than not at all
        }
    }

    /** True once after another copy was started. */
    public static boolean wasAskedToShow() {
        try {
            return Files.deleteIfExists(SHOW_REQUEST);
        } catch (IOException e) {
            return false;
        }
    }
}
