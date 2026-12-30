package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.model.Tag;
import com.observe.domain.compiled_methods.model.CompilationKind;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.compiled_methods.model.Level;
import org.junit.jupiter.api.Test;

import java.util.*;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class CompilationTagSupportTest {

    private static Tag tagWithAttributes(Map<String, String> attributes) {
        Tag tag = mock(Tag.class);
        when(tag.getAttributes()).thenReturn(attributes);
        return tag;
    }

    @Test
    void compiler_classifies_known_tiers_and_returns_null_otherwise() {
        assertNull(CompilationTagSupport.compiler((Tag) null));
        assertNull(CompilationTagSupport.compiler(tagWithAttributes(Map.of())));
        assertNull(CompilationTagSupport.compiler(tagWithAttributes(Map.of(ATTR_COMPILER, "jvmci"))));
        assertEquals(Compiler.C1, CompilationTagSupport.compiler(tagWithAttributes(Map.of(ATTR_COMPILER, "c1"))));
        assertEquals(Compiler.C2, CompilationTagSupport.compiler(tagWithAttributes(Map.of(ATTR_COMPILER, " C2 "))));
    }

    @Test
    void kind_maps_known_and_unknown_values_and_returns_null_when_missing() {
        assertNull(CompilationTagSupport.kind((Tag) null));
        assertNull(CompilationTagSupport.kind(tagWithAttributes(Map.of())));
        assertEquals(CompilationKind.OSR, CompilationTagSupport.kind(tagWithAttributes(Map.of(ATTR_COMPILE_KIND, "osr"))));
        assertEquals(CompilationKind.UNKNOWN, CompilationTagSupport.kind(tagWithAttributes(Map.of(ATTR_COMPILE_KIND, "nonsense"))));
    }

    @Test
    void level_parses_valid_levels_and_returns_null_otherwise() {
        assertNull(CompilationTagSupport.level((Tag) null));
        assertNull(CompilationTagSupport.level(tagWithAttributes(Map.of())));
        assertNull(CompilationTagSupport.level(tagWithAttributes(Map.of(ATTR_LEVEL, "abc"))));
        assertNull(CompilationTagSupport.level(tagWithAttributes(Map.of(ATTR_LEVEL, "9"))));
        assertEquals(Level.LEVEL_4, CompilationTagSupport.level(tagWithAttributes(Map.of(ATTR_LEVEL, "4"))));
    }

    @Test
    void failureReason_skipsNullChildrenAndUnrelatedTagsBeforeFailureTag() {
        Tag otherTag = mock(Tag.class);
        when(otherTag.getName()).thenReturn("unrelated_tag");

        Tag failureTag = mock(Tag.class);
        when(failureTag.getName()).thenReturn(TAG_FAILURE);
        when(failureTag.getAttributes()).thenReturn(Map.of(ATTR_REASON, "not inlineable"));

        Tag tag = mock(Tag.class);
        when(tag.getChildren()).thenReturn(Arrays.asList(null, otherTag, failureTag));

        assertEquals("not inlineable", CompilationTagSupport.failureReason(tag));
    }

    @Test
    void failureReason_whenTagIsNull_shouldReturnNull() {
        assertNull(CompilationTagSupport.failureReason(null));
    }

    @Test
    void failureReason_whenChildrenIsNull_shouldReturnNull() {
        Tag tag = mock(Tag.class);
        when(tag.getChildren()).thenReturn(null);

        String result = CompilationTagSupport.failureReason(tag);
        assertNull(result);
    }

    @Test
    void failureReason_whenChildrenIsEmpty_shouldReturnNull() {
        Tag tag = mock(Tag.class);
        when(tag.getChildren()).thenReturn(Collections.emptyList());

        String result = CompilationTagSupport.failureReason(tag);
        assertNull(result);
    }

    @Test
    void failureReason_whenNoFailureTagExists_shouldReturnNull() {
        Tag tag = mock(Tag.class);
        Tag otherTag = mock(Tag.class);
        when(otherTag.getName()).thenReturn("unrelated_tag");
        when(tag.getChildren()).thenReturn(List.of(otherTag));

        String result = CompilationTagSupport.failureReason(tag);
        assertNull(result);
    }

    @Test
    void failureReason_whenFailureTagHasNullAttributes_shouldReturnNull() {
        Tag tag = mock(Tag.class);
        Tag failureTag = mock(Tag.class);
        when(failureTag.getName()).thenReturn(TAG_FAILURE);
        when(failureTag.getAttributes()).thenReturn(null);
        when(tag.getChildren()).thenReturn(List.of(failureTag));

        String result = CompilationTagSupport.failureReason(tag);
        assertNull(result);
    }

    @Test
    void failureReason_whenFailureTagHasNoReasonAttribute_shouldReturnNull() {
        Tag tag = mock(Tag.class);
        Tag failureTag = mock(Tag.class);
        when(failureTag.getName()).thenReturn(TAG_FAILURE);
        when(failureTag.getAttributes()).thenReturn(Map.of("other_attr", "value"));
        when(tag.getChildren()).thenReturn(List.of(failureTag));

        String result = CompilationTagSupport.failureReason(tag);
        assertNull(result);
    }

    @Test
    void failureReason_whenFailureTagHasBlankReason_shouldReturnNull() {
        Tag tag = mock(Tag.class);
        Tag failureTag = mock(Tag.class);
        when(failureTag.getName()).thenReturn(TAG_FAILURE);
        when(failureTag.getAttributes()).thenReturn(Map.of(ATTR_REASON, "   "));
        when(tag.getChildren()).thenReturn(List.of(failureTag));

        String result = CompilationTagSupport.failureReason(tag);
        assertNull(result);
    }

    @Test
    void failureReason_whenFailureTagHasValidReason_shouldReturnTrimmedReason() {
        Tag tag = mock(Tag.class);
        Tag failureTag = mock(Tag.class);
        when(failureTag.getName()).thenReturn(TAG_FAILURE);
        when(failureTag.getAttributes()).thenReturn(Map.of(ATTR_REASON, "  inline failed  "));
        when(tag.getChildren()).thenReturn(List.of(failureTag));

        String result = CompilationTagSupport.failureReason(tag);
        assertEquals("inline failed", result);
    }

    @Test
    void map_overloads_match_tag_behavior_for_null_empty_missing_and_unparseable_values() {
        assertNull(CompilationTagSupport.compiler((Map<String, String>) null));
        assertNull(CompilationTagSupport.compiler(Map.of()));
        assertEquals(Compiler.C2, CompilationTagSupport.compiler(Map.of(ATTR_COMPILER, "c2")));
        assertNull(CompilationTagSupport.kind((Map<String, String>) null));
        assertNull(CompilationTagSupport.kind(Map.of()));
        assertEquals(CompilationKind.OSR, CompilationTagSupport.kind(Map.of(ATTR_COMPILE_KIND, "osr")));
        assertNull(CompilationTagSupport.level((Map<String, String>) null));
        assertNull(CompilationTagSupport.level(Map.of()));
        assertNull(CompilationTagSupport.level(Map.of(ATTR_LEVEL, "abc")));
        assertEquals(Level.LEVEL_4, CompilationTagSupport.level(Map.of(ATTR_LEVEL, "4")));
    }

    @Test
    void unmodifiableCopy_returnsMapOfForNullAndEmpty() {
        assertEquals(Map.of(), CompilationTagSupport.unmodifiableCopy(null));
        assertEquals(Map.of(), CompilationTagSupport.unmodifiableCopy(Map.of()));
    }

    @Test
    void unmodifiableCopy_whenAttributesIsNull_shouldReturnEmptyMap() {
        Map<String, String> result = CompilationTagSupport.unmodifiableCopy(null);

        assertNotNull(result);
        assertTrue(result.isEmpty());
        assertEquals(Map.of(), result);
    }

    @Test
    void unmodifiableCopy_whenAttributesIsNotNull_shouldReturnUnmodifiableCopy() {
        Map<String, String> original = new LinkedHashMap<>();
        original.put("key1", "value1");
        original.put("key2", "value2");

        Map<String, String> result = CompilationTagSupport.unmodifiableCopy(original);

        assertEquals("value1", result.get("key1"));
        assertEquals("value2", result.get("key2"));

        assertThrows(UnsupportedOperationException.class, () -> result.put("key3", "value3"));

        original.put("key3", "value3");
        assertFalse(result.containsKey("key3"));
    }
}
