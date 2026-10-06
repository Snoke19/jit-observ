package com.observe.session.serialization;

import com.observe.analysis.report.ReportMapper;
import com.observe.analysis.report.ReportRunner;
import com.observe.analysis.report.proto.ReportProto;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public final class ProtobufReportSerializer implements ReportSerializer {

    @Override
    public void write(ReportRunner report, OutputStream out) throws IOException {
        ReportMapper.toProto(report).writeTo(out);
    }

    @Override
    public ReportRunner read(InputStream in) throws IOException {
        return ReportMapper.fromProto(ReportProto.Report.parseFrom(in));
    }
}
