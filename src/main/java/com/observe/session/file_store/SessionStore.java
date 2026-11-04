package com.observe.session.file_store;

import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

public interface SessionStore extends Closeable {

    Path write(String sessionId, FileSlot slot, SlotWriter writer) throws IOException;

    Optional<Path> find(String sessionId, FileSlot slot);

    String relativePath(String sessionId, FileSlot slot);

    void delete(String sessionId);
}
