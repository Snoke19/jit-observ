package com.observe.domain.analysis.report.methods;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.model.Task;
import com.observe.domain.compiled_methods.model.CompilationEntry;
import com.observe.domain.compiled_methods.model.CompilationTagInfo;
import com.observe.domain.compiled_methods.model.UncommonTrapInfo;
import com.observe.domain.jitlog.extract.CompilationEntryExtractor;
import com.observe.domain.jitlog.extract.CompilationTagsExtractor;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CompilationTagsExtractorTest {

    private static Tag tag(String name, String attributes, Tag... children) {
        Tag tag = new Tag(name, attributes, true);
        for (Tag child : children) {
            tag.addChild(child);
        }
        return tag;
    }

    private static Task task(Tag... children) {
        Task task = new Task("", false);
        for (Tag child : children) {
            task.addChild(child);
        }
        return task;
    }

    private static Compilation compilation(Tag queued, Task task, Tag taskDone, Tag nmethod) {
        Compilation compilation = mock(Compilation.class);
        when(compilation.getTagTaskQueued()).thenReturn(queued);
        when(compilation.getTagTask()).thenReturn(task);
        when(compilation.getTagTaskDone()).thenReturn(taskDone);
        when(compilation.getTagNMethod()).thenReturn(nmethod);
        return compilation;
    }

    private static List<String> names(List<CompilationTagInfo> tags) {
        return tags.stream().map(CompilationTagInfo::tagName).toList();
    }

    @Test
    void assigns_additional_children_to_each_main_record() {
        Tag queued = tag("task_queued", "compile_id='1'",
            tag("queued_detail", "stamp=' 1.0 '",
                tag("queued_leaf", "value='42'"),
                tag("queued_leaf_2", "value='43'")));
        Task task = task(tag("task_detail", "stamp='2.0'", tag("task_leaf", "value='task'")));
        Tag taskDone = tag("task_done", "success='1'",
            tag("done_detail", "stamp='3.0'", tag("done_leaf", "value='done'")));
        Tag nmethod = tag("nmethod", "compile_id='1'",
            tag("nmethod_detail", "address='0x1'", tag("nmethod_leaf", "value='nmethod'")));

        CompilationEntry entry = CompilationEntryExtractor.toEntry(
            compilation(queued, task, taskDone, nmethod));

        assertThat(names(entry.getQueued().getAdditionalTags())).containsExactly("queued_detail");
        assertThat(names(entry.getTask().getAdditionalTags())).containsExactly("task_detail");
        assertThat(names(entry.getTaskDone().getAdditionalTags())).containsExactly("done_detail");
        assertThat(names(entry.getNmethod().getAdditionalTags())).containsExactly("nmethod_detail");

        CompilationTagInfo queuedDetail = entry.getQueued().getAdditionalTags().get(0);
        assertThat(queuedDetail.attributes()).containsEntry("stamp", " 1.0 ");
        assertThat(names(queuedDetail.children())).containsExactly("queued_leaf", "queued_leaf_2");
        assertThat(queuedDetail.children().get(0).attributes()).containsEntry("value", "42");
        assertThat(names(entry.getTask().getAdditionalTags().get(0).children())).containsExactly("task_leaf");
        assertThat(names(entry.getTaskDone().getAdditionalTags().get(0).children())).containsExactly("done_leaf");
        assertThat(names(entry.getNmethod().getAdditionalTags().get(0).children())).containsExactly("nmethod_leaf");
    }

    @Test
    void shared_task_done_subtree_belongs_only_to_task_done() {
        Tag taskDone = tag("task_done", "success='1'",
            tag("done_detail", "stamp='3.0'", tag("done_leaf", "value='done'")));
        Task task = task(tag("task_before", ""), taskDone, tag("task_after", ""));
        assertThat(taskDone.getParent()).isSameAs(task);

        Compilation compilation = new Compilation(null, 0);
        compilation.setTagTask(task);
        compilation.setTagTaskDone(taskDone);
        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation);

        assertThat(names(entry.getTask().getAdditionalTags())).containsExactly("task_before", "task_after");
        assertThat(names(entry.getTaskDone().getAdditionalTags())).containsExactly("done_detail");
        assertThat(names(entry.getTaskDone().getAdditionalTags().get(0).children())).containsExactly("done_leaf");
    }

    @Test
    void task_traps_are_excluded_with_entire_subtree() {
        Tag trap = tag("uncommon_trap", "bci='10' reason='class_check'", tag("jvms", "bci='10'"));
        Task task = task(trap, tag("eliminate_allocation", "type='scalar_replaced'"));

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation(null, task, null, null));

        assertThat(entry.getTask().getUncommonTraps()).hasSize(1);
        assertThat(entry.getTask().getUncommonTraps().get(0).attributes()).containsEntry("reason", "class_check");
        assertThat(names(entry.getTask().getAdditionalTags())).containsExactly("eliminate_allocation");
    }

    @Test
    void traps_in_shared_task_done_belong_to_task_done_and_not_task() {
        Tag trap = tag("uncommon_trap", "bci='10' reason='class_check'", tag("jvms", "bci='10'"));
        Tag taskDone = tag("task_done", "success='1'", trap);
        Task task = task(taskDone);

        Compilation compilation = new Compilation(null, 0);
        compilation.setTagTask(task);
        compilation.setTagTaskDone(taskDone);

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation);

        assertThat(entry.getTask().getUncommonTraps()).isEmpty();
        assertThat(entry.getTask().getAdditionalTags()).isEmpty();
        assertThat(names(entry.getTaskDone().getAdditionalTags())).containsExactly("uncommon_trap");
        CompilationTagInfo trapInfo = entry.getTaskDone().getAdditionalTags().get(0);
        assertThat(names(trapInfo.children())).containsExactly("jvms");
        assertThat(trapInfo.attributes())
            .containsEntry("bci", "10")
            .containsEntry("reason", "class_check");
    }

    @Test
    void task_traps_exclude_shared_task_done_subtree_while_preserving_other_task_traps() {
        Tag directTrap = tag("uncommon_trap", "bci='10' reason='direct'");
        Tag nestedTrap = tag("uncommon_trap", "bci='20' reason='nested'", tag("jvms", "bci='20'"));
        Tag taskChild = tag("phase", "name='parse'", nestedTrap);

        Tag doneTrap1 = tag("uncommon_trap", "bci='30' reason='in_done'", tag("jvms", "bci='30'"));
        Tag doneTrap2 = tag("uncommon_trap", "bci='40' reason='nested_in_done'", tag("jvms", "bci='40'"));
        Tag doneChild = tag("done_detail", "stamp='3.0'", doneTrap2);
        Tag taskDone = tag("task_done", "success='1'", doneTrap1, doneChild);

        Task task = task(directTrap, taskChild, taskDone);

        Compilation compilation = new Compilation(null, 0);
        compilation.setTagTask(task);
        compilation.setTagTaskDone(taskDone);

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation);

        assertThat(entry.getTask().getUncommonTraps()).extracting(UncommonTrapInfo::bci).containsExactly(10, 20);
        assertThat(names(entry.getTask().getAdditionalTags())).containsExactly("phase");
        assertThat(entry.getTask().getAdditionalTags().get(0).children()).isEmpty();
        assertThat(names(entry.getTaskDone().getAdditionalTags())).containsExactly("uncommon_trap", "done_detail");
        assertThat(names(entry.getTaskDone().getAdditionalTags().get(0).children())).containsExactly("jvms");
        assertThat(names(entry.getTaskDone().getAdditionalTags().get(1).children())).containsExactly("uncommon_trap");
        assertThat(names(entry.getTaskDone().getAdditionalTags().get(1).children().get(0).children()))
            .containsExactly("jvms");
    }

    @Test
    void structured_tag_names_are_not_repeated() {
        Task task = task(
            tag("task_queued", "compile_id='1'", tag("queued_child", "")),
            tag("task", "compile_id='1'", tag("task_child", "")),
            tag("task_done", "success='1'", tag("done_child", "")),
            tag("nmethod", "compile_id='1'", tag("nmethod_child", "")),
            tag("keep", "value='yes'")
        );

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation(null, task, null, null));

        assertThat(names(entry.getTask().getAdditionalTags())).containsExactly("keep");
    }

    @Test
    void null_compilation_and_null_roots_produce_empty_collections() {
        CompilationTagsExtractor.Extraction nullResult = CompilationTagsExtractor.extract(null);
        assertThat(nullResult.queuedTags()).isEmpty();
        assertThat(nullResult.taskTags()).isEmpty();
        assertThat(nullResult.taskDoneTags()).isEmpty();
        assertThat(nullResult.nmethodTags()).isEmpty();

        CompilationTagsExtractor.Extraction emptyResult = CompilationTagsExtractor.extract(compilation(null, null, null, null));
        assertThat(emptyResult.queuedTags()).isEmpty();
        assertThat(emptyResult.taskTags()).isEmpty();
        assertThat(emptyResult.taskDoneTags()).isEmpty();
        assertThat(emptyResult.nmethodTags()).isEmpty();

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation(null, null, null, null));
        assertThat(entry.getQueued()).isNull();
        assertThat(entry.getTask()).isNull();
        assertThat(entry.getTaskDone()).isNull();
        assertThat(entry.getNmethod()).isNull();
    }

    @Test
    void null_children_and_attributes_are_safe_and_null_values_are_preserved() {
        Tag nullAttributes = mock(Tag.class);
        when(nullAttributes.getName()).thenReturn("null_attributes");
        when(nullAttributes.getAttributes()).thenReturn(null);
        when(nullAttributes.getChildren()).thenReturn(null);

        Map<String, String> attributes = new LinkedHashMap<>();
        attributes.put("nullable", null);
        attributes.put("stamp", " 1.0 ");
        Tag nullValue = mock(Tag.class);
        when(nullValue.getName()).thenReturn("null_value");
        when(nullValue.getAttributes()).thenReturn(attributes);
        when(nullValue.getChildren()).thenReturn(null);

        Tag root = mock(Tag.class);
        when(root.getChildren()).thenReturn(Arrays.asList(null, nullAttributes, nullValue));

        CompilationTagsExtractor.Extraction result = CompilationTagsExtractor.extract(
            compilation(root, null, null, null));

        assertThat(names(result.queuedTags())).containsExactly("null_attributes", "null_value");
        assertThat(result.queuedTags().get(0).attributes()).isEmpty();
        assertThat(result.queuedTags().get(1).attributes()).containsEntry("nullable", null).containsEntry("stamp", " 1.0 ");
        assertThat(result.taskTags()).isEmpty();
        assertThat(result.taskDoneTags()).isEmpty();
        assertThat(result.nmethodTags()).isEmpty();
    }

    @Test
    void null_root_children_are_ignored() {
        Tag root = mock(Tag.class);
        when(root.getChildren()).thenReturn(null);

        CompilationTagsExtractor.Extraction result = CompilationTagsExtractor.extract(
            compilation(root, null, null, null));

        assertThat(result.queuedTags()).isEmpty();
    }
}
