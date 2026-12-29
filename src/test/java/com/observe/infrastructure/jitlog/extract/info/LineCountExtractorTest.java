package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.model.NumberedLine;
import com.chrisnewland.jitwatch.model.SplitLog;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class LineCountExtractorTest {

    @Mock
    private ILogParser parser;

    @InjectMocks
    private LineCountExtractor extractor;

    @Test
    void extract_populatesAllLineCountsFromSplitLog() {
        SplitLog splitLog = new SplitLog();
        splitLog.addHeaderLine(mock(NumberedLine.class));
        splitLog.addHeaderLine(mock(NumberedLine.class));
        splitLog.addClassLoaderLine(mock(NumberedLine.class));
        splitLog.addCompilationLine(mock(NumberedLine.class));
        splitLog.addCompilationLine(mock(NumberedLine.class));
        splitLog.addCompilationLine(mock(NumberedLine.class));
        when(parser.getSplitLog()).thenReturn(splitLog);

        ParserInfo info = new ParserInfo();
        extractor.extract(info);

        assertThat(info.getHeaderLines()).isEqualTo(2);
        assertThat(info.getClassLoaderLines()).isEqualTo(1);
        assertThat(info.getCompilationLines()).isEqualTo(3);
        assertThat(info.getAssemblyLines()).isZero();
    }

    @Test
    void extract_doesNothingWhenSplitLogIsNull() {
        when(parser.getSplitLog()).thenReturn(null);

        ParserInfo info = new ParserInfo();
        info.setHeaderLines(10);
        info.setClassLoaderLines(20);
        info.setCompilationLines(30);
        info.setAssemblyLines(40);

        extractor.extract(info);

        assertThat(info.getHeaderLines()).isEqualTo(10);
        assertThat(info.getClassLoaderLines()).isEqualTo(20);
        assertThat(info.getCompilationLines()).isEqualTo(30);
        assertThat(info.getAssemblyLines()).isEqualTo(40);
    }

    @Test
    void constructor_rejectsNullParser() {
        assertThatThrownBy(() -> new LineCountExtractor(null))
            .isInstanceOf(NullPointerException.class);
    }

    @Test
    void extract_throwsNullPointerExceptionWhenInfoIsNull() {
        when(parser.getSplitLog()).thenReturn(new SplitLog());

        assertThatThrownBy(() -> extractor.extract(null))
            .isInstanceOf(NullPointerException.class);
    }

    @Test
    void extract_doesNotTouchInfoWhenSplitLogIsNullAndInfoIsNull() {
        when(parser.getSplitLog()).thenReturn(null);

        extractor.extract(null);

        verify(parser).getSplitLog();
        verifyNoMoreInteractions(parser);
    }
}
