package com.observe.workspace.file_store.serialization;

import com.observe.analysis.model.AnalysisReport;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public interface ReportSerializer {

    void write(AnalysisReport report, OutputStream out) throws IOException;

    AnalysisReport read(InputStream in) throws IOException;
}