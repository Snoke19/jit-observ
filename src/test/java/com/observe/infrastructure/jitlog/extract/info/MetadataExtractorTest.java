package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.model.IReadOnlyJITDataModel;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.domain.jitlog.parser.JitLogFormat;
import com.observe.infrastructure.jitlog.extract.info.records.SessionMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class MetadataExtractorTest {

    @Mock
    private ILogParser logParser;

    @Mock
    private IReadOnlyJITDataModel model;

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void extract_populatesAllMetadataFields(boolean parseCompleted) {
        SessionMetadata session = new SessionMetadata("hotspot.log", JitLogFormat.HOTSPOT);
        when(logParser.getVMCommand()).thenReturn("com.example.Main --arg");
        when(model.getBaseTimestamp()).thenReturn(1_700_000_000_000L);

        MetadataExtractor extractor = new MetadataExtractor(logParser, session, model, parseCompleted);
        ParserInfo info = new ParserInfo();

        extractor.extract(info);

        assertThat(info.getLogFile()).isEqualTo("hotspot.log");
        assertThat(info.getMainClass()).isEqualTo("com.example.Main --arg");
        assertThat(info.getBaseTimestamp()).isEqualTo(1_700_000_000_000L);
        assertThat(info.isParseCompleted()).isEqualTo(parseCompleted);
        assertThat(info.getParserName()).isEqualTo("JITWatch");
        assertThat(info.getParserVersion()).isEqualTo("1.7.0");
        assertThat(info.getLogFormat()).isEqualTo(JitLogFormat.HOTSPOT.displayName());

        verify(logParser).getVMCommand();
        verify(model).getBaseTimestamp();
        verifyNoMoreInteractions(logParser, model);
    }

    @Test
    void extract_throwsNullPointerExceptionWhenInfoIsNull() {
        SessionMetadata session = new SessionMetadata("hotspot.log", JitLogFormat.HOTSPOT);
        MetadataExtractor extractor = new MetadataExtractor(logParser, session, model, true);

        assertThatThrownBy(() -> extractor.extract(null))
            .isInstanceOf(NullPointerException.class);
    }

    @Test
    void constructor_rejectsNullDependencies() {
        SessionMetadata session = new SessionMetadata("hotspot.log", JitLogFormat.HOTSPOT);

        assertThatThrownBy(() -> new MetadataExtractor(null, session, model, true))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new MetadataExtractor(logParser, null, model, true))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new MetadataExtractor(logParser, session, null, true))
            .isInstanceOf(NullPointerException.class);
    }
}
