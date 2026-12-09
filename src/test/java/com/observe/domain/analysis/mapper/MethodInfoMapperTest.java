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

    @Test
    void timeline_entry_maps_the_new_compilation_fields() {
        CompilationEntry entry = CompilationEntry.builder()
            .osrBci(12)
            .bytes(320L)
            .count(4000L)
            .backEdgeCount(25L)
            .blocking(true)
            .taskSuccess(false)
            .nativeSize(256L)
            .iicount(15000L)
            .build();

        var dto = MethodInfoMapper.INSTANCE.toTimelineEntryDto(entry);

        assertThat(dto.getOsrBci()).isEqualTo(12);
        assertThat(dto.getBytes()).isEqualTo(320L);
        assertThat(dto.getCount()).isEqualTo(4000L);
        assertThat(dto.getBackEdgeCount()).isEqualTo(25L);
        assertThat(dto.getBlocking()).isTrue();
        assertThat(dto.isFailed()).isFalse();
        assertThat(dto.getNativeSize()).isEqualTo(256L);
        assertThat(dto.getIicount()).isEqualTo(15000L);
    }
}
