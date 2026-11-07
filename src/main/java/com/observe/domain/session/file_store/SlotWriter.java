package com.observe.domain.session.file_store;

import java.io.IOException;
import java.io.OutputStream;

@FunctionalInterface
public interface SlotWriter {
    void writeTo(OutputStream out) throws IOException;
}
