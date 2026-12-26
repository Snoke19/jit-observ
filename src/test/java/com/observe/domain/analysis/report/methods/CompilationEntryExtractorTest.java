package com.observe.domain.analysis.report.methods;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.model.Task;
import com.observe.domain.compiled_methods.model.CompilationEntry;
import com.observe.domain.compiled_methods.model.CompilationKind;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.compiled_methods.model.Level;
import com.observe.domain.jitlog.extract.methods.CompilationEntryExtractor;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.*;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.ATTR_REASON;
import static com.chrisnewland.jitwatch.core.JITWatchConstants.TAG_FAILURE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class CompilationEntryExtractorTest {

    @Test
    void toEntry_whenFullyPopulatedCompilation_shouldMapAllFieldsCorrectly() {
        Map<String, String> validAttributes = Map.of(
            "stamp", "123.456",
            "iicount", "100",
            "level", "4",
            "compiler", "C2",
            "compile_kind", "osr",
            "success", "true",
            "nmsize", "2048"
        );

        Tag nmethodTag = mock(Tag.class);
        when(nmethodTag.getAttributes()).thenReturn(validAttributes);
        when(nmethodTag.getChildren()).thenReturn(Collections.emptyList());

        Tag queuedTag = mock(Tag.class);
        when(queuedTag.getAttributes()).thenReturn(validAttributes);
        when(queuedTag.getChildren()).thenReturn(Collections.emptyList());

        Task task = mock(Task.class);
        when(task.getAttributes()).thenReturn(validAttributes);

        Tag failureTag = mock(Tag.class);
        when(failureTag.getName()).thenReturn("failure");
        when(failureTag.getAttributes()).thenReturn(Map.of("reason", "  inline failed  "));
        when(task.getChildren()).thenReturn(List.of(failureTag));

        Tag taskDoneTag = mock(Tag.class);
        when(taskDoneTag.getAttributes()).thenReturn(validAttributes);
        when(taskDoneTag.getChildren()).thenReturn(Collections.emptyList());

        Compilation compilation = mock(Compilation.class);
        when(compilation.getCompileID()).thenReturn("42");
        when(compilation.getTagNMethod()).thenReturn(nmethodTag);
        when(compilation.getTagTaskQueued()).thenReturn(queuedTag);
        when(compilation.getTagTask()).thenReturn(task);
        when(compilation.getTagTaskDone()).thenReturn(taskDoneTag);

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation);

        assertNotNull(entry);
        assertEquals("42", entry.getCompileId());

        assertNotNull(entry.getQueued());
        assertEquals(123456.0, entry.getQueued().getStampMillis());
        assertEquals(100L, entry.getQueued().getIicount());
        assertEquals(Level.fromValue(4).orElse(null), entry.getQueued().getLevel());
        assertFalse(entry.getQueued().getAttributes().isEmpty());

        assertNotNull(entry.getTask());
        assertEquals(123456.0, entry.getTask().getStampMillis());
        assertEquals(100L, entry.getTask().getIicount());
        assertEquals(Compiler.C2, entry.getTask().getCompiler());
        assertEquals(CompilationKind.OSR, entry.getTask().getCompilationKind()); // Assumes CompilationKind.OSR exists
        assertEquals(Level.fromValue(4).orElse(null), entry.getTask().getLevel());
        assertEquals("inline failed", entry.getTask().getFailureReason()); // Verifies trimming worked

        assertNotNull(entry.getTaskDone());
        assertTrue(entry.getTaskDone().getSuccess());
        assertEquals(2048L, entry.getTaskDone().getNativeSize());
        assertEquals(123456.0, entry.getTaskDone().getStampMillis());
        assertFalse(entry.getTaskDone().getAttributes().isEmpty());

        assertNotNull(entry.getNmethod());
        assertEquals(123456.0, entry.getNmethod().getStampMillis());
        assertEquals(Compiler.C2, entry.getNmethod().getCompiler());
        assertEquals(CompilationKind.OSR, entry.getNmethod().getCompilationKind());
        assertEquals(Level.fromValue(4).orElse(null), entry.getNmethod().getLevel());
        assertFalse(entry.getNmethod().getAttributes().isEmpty());
    }

    @Test
    void toEntry_whenAllTagsAreNull_shouldReturnEntryWithNullNestedObjects() {
        Compilation compilation = mock(Compilation.class);
        when(compilation.getCompileID()).thenReturn("99");
        when(compilation.getTagNMethod()).thenReturn(null);
        when(compilation.getTagTaskQueued()).thenReturn(null);
        when(compilation.getTagTask()).thenReturn(null);
        when(compilation.getTagTaskDone()).thenReturn(null);

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation);

        assertNotNull(entry);
        assertEquals("99", entry.getCompileId());
        assertNull(entry.getQueued());
        assertNull(entry.getTask());
        assertNull(entry.getTaskDone());
        assertNull(entry.getNmethod());
    }

    @Test
    void taskDone_whenStampIsMissing_shouldHaveNullStampSeconds() {
        Tag taskDoneTag = mock(Tag.class);
        when(taskDoneTag.getAttributes()).thenReturn(Map.of("success", "true", "nmsize", "256"));
        when(taskDoneTag.getChildren()).thenReturn(Collections.emptyList());

        Compilation compilation = mock(Compilation.class);
        when(compilation.getCompileID()).thenReturn("7");
        when(compilation.getTagTaskDone()).thenReturn(taskDoneTag);
        when(compilation.getTagNMethod()).thenReturn(null);
        when(compilation.getTagTaskQueued()).thenReturn(null);
        when(compilation.getTagTask()).thenReturn(null);

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation);

        assertNotNull(entry.getTaskDone());
        assertTrue(entry.getTaskDone().getSuccess());
        assertNull(entry.getTaskDone().getStampMillis());
    }

    @Test
    void failureReason_whenTagIsNull_shouldReturnNull() throws Exception {
        Method method = getPrivateMethod("failureReason", Tag.class);
        String result = (String) method.invoke(null, (Tag) null);
        assertNull(result);
    }

    @Test
    void failureReason_whenChildrenIsNull_shouldReturnNull() throws Exception {
        Tag tag = mock(Tag.class);
        when(tag.getChildren()).thenReturn(null);

        Method method = getPrivateMethod("failureReason", Tag.class);
        String result = (String) method.invoke(null, tag);
        assertNull(result);
    }

    @Test
    void failureReason_whenChildrenIsEmpty_shouldReturnNull() throws Exception {
        Tag tag = mock(Tag.class);
        when(tag.getChildren()).thenReturn(Collections.emptyList());

        Method method = getPrivateMethod("failureReason", Tag.class);
        String result = (String) method.invoke(null, tag);
        assertNull(result);
    }

    @Test
    void failureReason_whenNoFailureTagExists_shouldReturnNull() throws Exception {
        Tag tag = mock(Tag.class);
        Tag otherTag = mock(Tag.class);
        when(otherTag.getName()).thenReturn("unrelated_tag");
        when(tag.getChildren()).thenReturn(List.of(otherTag));

        Method method = getPrivateMethod("failureReason", Tag.class);
        String result = (String) method.invoke(null, tag);
        assertNull(result);
    }

    @Test
    void failureReason_whenFailureTagHasNullAttributes_shouldReturnNull() throws Exception {
        Tag tag = mock(Tag.class);
        Tag failureTag = mock(Tag.class);
        when(failureTag.getName()).thenReturn(TAG_FAILURE);
        when(failureTag.getAttributes()).thenReturn(null);
        when(tag.getChildren()).thenReturn(List.of(failureTag));

        Method method = getPrivateMethod("failureReason", Tag.class);
        String result = (String) method.invoke(null, tag);
        assertNull(result);
    }

    @Test
    void failureReason_whenFailureTagHasNoReasonAttribute_shouldReturnNull() throws Exception {
        Tag tag = mock(Tag.class);
        Tag failureTag = mock(Tag.class);
        when(failureTag.getName()).thenReturn(TAG_FAILURE);
        when(failureTag.getAttributes()).thenReturn(Map.of("other_attr", "value"));
        when(tag.getChildren()).thenReturn(List.of(failureTag));

        Method method = getPrivateMethod("failureReason", Tag.class);
        String result = (String) method.invoke(null, tag);
        assertNull(result);
    }

    @Test
    void failureReason_whenFailureTagHasBlankReason_shouldReturnNull() throws Exception {
        Tag tag = mock(Tag.class);
        Tag failureTag = mock(Tag.class);
        when(failureTag.getName()).thenReturn(TAG_FAILURE);
        when(failureTag.getAttributes()).thenReturn(Map.of(ATTR_REASON, "   "));
        when(tag.getChildren()).thenReturn(List.of(failureTag));

        Method method = getPrivateMethod("failureReason", Tag.class);
        String result = (String) method.invoke(null, tag);
        assertNull(result);
    }

    @Test
    void failureReason_whenFailureTagHasValidReason_shouldReturnTrimmedReason() throws Exception {
        Tag tag = mock(Tag.class);
        Tag failureTag = mock(Tag.class);
        when(failureTag.getName()).thenReturn(TAG_FAILURE);
        when(failureTag.getAttributes()).thenReturn(Map.of(ATTR_REASON, "  inline failed  "));
        when(tag.getChildren()).thenReturn(List.of(failureTag));

        Method method = getPrivateMethod("failureReason", Tag.class);
        String result = (String) method.invoke(null, tag);
        assertEquals("inline failed", result);
    }

    @Test
    void copyOf_whenAttributesIsNull_shouldReturnEmptyMap() throws Exception {
        Method method = getPrivateMethod("copyOf", Map.class);
        @SuppressWarnings("unchecked")
        Map<String, String> result = (Map<String, String>) method.invoke(null, (Map<String, String>) null);

        assertNotNull(result);
        assertTrue(result.isEmpty());
        assertEquals(Map.of(), result);
    }

    @Test
    void copyOf_whenAttributesIsNotNull_shouldReturnUnmodifiableCopy() throws Exception {
        Map<String, String> original = new LinkedHashMap<>();
        original.put("key1", "value1");
        original.put("key2", "value2");

        Method method = getPrivateMethod("copyOf", Map.class);
        @SuppressWarnings("unchecked")
        Map<String, String> result = (Map<String, String>) method.invoke(null, original);

        assertEquals("value1", result.get("key1"));
        assertEquals("value2", result.get("key2"));

        assertThrows(UnsupportedOperationException.class, () -> result.put("key3", "value3"));

        original.put("key3", "value3");
        assertFalse(result.containsKey("key3"));
    }

    @Test
    void toTaskInfo_whenTaskChildrenIsNull_shouldNotThrowNPE() {
        Task task = mock(Task.class);
        when(task.getAttributes()).thenReturn(createValidAttributes());

        when(task.getChildren()).thenReturn(null);

        Compilation compilation = mockCompilationWithTask(task);

        assertDoesNotThrow(() -> {
            CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation);
            assertNotNull(entry.getTask());
            assertNull(entry.getTask().getFailureReason());
        });
    }

    @Test
    void toTaskInfo_whenTaskChildrenContainNull_shouldIgnoreNullAndFindFailure() {
        Tag failureTag = new Tag("failure", "reason='size limit exceeded'", true);
        Task task = new Task("compile_id='123'", false) {
            @Override
            public List<Tag> getChildren() {
                return Arrays.asList(null, failureTag);
            }
        };

        CompilationEntry entry = CompilationEntryExtractor.toEntry(mockCompilationWithTask(task));

        assertNotNull(entry.getTask());
        assertEquals("size limit exceeded", entry.getTask().getFailureReason());
        assertEquals(1, entry.getTask().getAdditionalTags().size());
        assertEquals("failure", entry.getTask().getAdditionalTags().get(0).tagName());
    }

    @Test
    void toTaskInfo_whenFailureTagHasNullAttributes_shouldReturnNullReason() {
        Task task = mock(Task.class);
        when(task.getAttributes()).thenReturn(createValidAttributes());

        Tag failureTag = mock(Tag.class);
        when(failureTag.getName()).thenReturn("failure");
        when(failureTag.getAttributes()).thenReturn(null);

        when(task.getChildren()).thenReturn(List.of(failureTag));

        CompilationEntry entry = CompilationEntryExtractor.toEntry(mockCompilationWithTask(task));

        assertNotNull(entry.getTask());
        assertNull(entry.getTask().getFailureReason());
    }

    @Test
    void toTaskInfo_whenFailureTagHasBlankReason_shouldReturnNullReason() {
        Task task = mock(Task.class);
        when(task.getAttributes()).thenReturn(createValidAttributes());

        Tag failureTag = mock(Tag.class);
        when(failureTag.getName()).thenReturn("failure");
        when(failureTag.getAttributes()).thenReturn(Map.of("reason", "   "));

        when(task.getChildren()).thenReturn(List.of(failureTag));

        CompilationEntry entry = CompilationEntryExtractor.toEntry(mockCompilationWithTask(task));

        assertNotNull(entry.getTask());
        assertNull(entry.getTask().getFailureReason());
    }

    @Test
    void toTaskInfo_whenFailureTagHasValidReason_shouldReturnTrimmedReason() {
        Task task = mock(Task.class);
        when(task.getAttributes()).thenReturn(createValidAttributes());

        Tag failureTag = mock(Tag.class);
        when(failureTag.getName()).thenReturn("failure");
        when(failureTag.getAttributes()).thenReturn(Map.of("reason", "  some error  "));

        when(task.getChildren()).thenReturn(List.of(failureTag));

        CompilationEntry entry = CompilationEntryExtractor.toEntry(mockCompilationWithTask(task));

        assertNotNull(entry.getTask());
        assertEquals("some error", entry.getTask().getFailureReason());
    }

    @Test
    void toEntry_whenCompilationIsNull_shouldThrowNPE() {
        assertThrows(NullPointerException.class, () -> CompilationEntryExtractor.toEntry(null));
    }

    @Test
    void copyOf_whenAttributesContainsNullValues_shouldHandleConsistently() {
        Map<String, String> attrs = new HashMap<>();
        attrs.put("key", null);

        Task task = mock(Task.class);
        when(task.getAttributes()).thenReturn(attrs);
        when(task.getChildren()).thenReturn(Collections.emptyList());

        assertDoesNotThrow(() -> {
            CompilationEntry entry = CompilationEntryExtractor.toEntry(mockCompilationWithTask(task));
            assertNotNull(entry.getTask().getAttributes());
        });
    }

    private Compilation mockCompilationWithTask(Task task) {
        Compilation compilation = mock(Compilation.class);
        when(compilation.getCompileID()).thenReturn("123");
        when(compilation.getTagTask()).thenReturn(task);
        return compilation;
    }

    private Method getPrivateMethod(String methodName, Class<?>... parameterTypes) throws Exception {
        Method method = CompilationEntryExtractor.class.getDeclaredMethod(methodName, parameterTypes);
        method.setAccessible(true);
        return method;
    }

    private Map<String, String> createValidAttributes() {
        Map<String, String> attrs = new HashMap<>();
        attrs.put("stamp", "1234567890.123");
        attrs.put("iicount", "10");
        attrs.put("level", "4");
        attrs.put("compiler", "C2");
        attrs.put("compile_kind", "osr");
        attrs.put("success", "true");
        attrs.put("nmsize", "1024");
        return attrs;
    }
}
