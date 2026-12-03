package com.observe.domain.analysis.mapper;

import com.observe.domain.analysis.model.methods.CompilationEntry;
import com.observe.domain.analysis.model.methods.CompilationEntry.CompilationTags;
import com.observe.domain.analysis.model.methods.CompilationEntry.TagData;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MethodInfoMapperTest {

    @Test
    void compilation_with_nmethod_but_no_timestamp_is_emitted() {
        CompilationEntry entry = CompilationEntry.builder()
            .tags(CompilationTags.builder()
                .nmethod(TagData.builder().tagName("nmethod").build())
                .build())
            .build();

        var dto = MethodInfoMapper.INSTANCE.toTimelineEntryDto(entry);

        assertThat(dto.isEmitted()).isTrue();
        assertThat(dto.getMethodEmitSeconds()).isNull();
    }

    @Test
    void compilation_without_nmethod_is_not_emitted() {
        CompilationEntry entry = CompilationEntry.builder().build();

        assertThat(MethodInfoMapper.INSTANCE.toTimelineEntryDto(entry).isEmitted()).isFalse();
    }
}
