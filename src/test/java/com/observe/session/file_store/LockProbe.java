package com.observe.session.file_store;

import com.observe.domain.session.file_store.SessionFileStore;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Spawned by tests to claim the store lock from a second JVM.
 */
public final class LockProbe {

    private LockProbe() {
    }

    public static void main(String[] args) {
        try (SessionFileStore ignored = SessionFileStore.atPath(Path.of(args[0]))) {
            System.out.println("ACQUIRED");
        } catch (IOException e) {
            System.out.println("LOCKED");
            System.exit(1);
        }
    }
}
