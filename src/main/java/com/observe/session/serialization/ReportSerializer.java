package com.observe.session.serialization;

import com.observe.analysis.report.ReportRunner;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public interface ReportSerializer {

    void write(ReportRunner report, OutputStream out) throws IOException;

    ReportRunner read(InputStream in) throws IOException;
}