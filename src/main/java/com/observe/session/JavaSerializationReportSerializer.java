package com.observe.session;

import com.observe.analysis.report.ReportRunner;

import java.io.*;

public final class JavaSerializationReportSerializer implements ReportSerializer {

    @Override
    public void write(ReportRunner report, OutputStream out) throws IOException {
        try (ObjectOutputStream oos = new ObjectOutputStream(out)) {
            oos.writeObject(report);
        }
    }

    @Override
    public ReportRunner read(InputStream in) throws IOException {
        try (ObjectInputStream ois = new ObjectInputStream(in)) {
            return (ReportRunner) ois.readObject();
        } catch (ClassNotFoundException e) {
            throw new IOException("Report class not found during deserialization", e);
        }
    }
}