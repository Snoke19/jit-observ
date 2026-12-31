package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.model.Task;
import com.observe.domain.compiled_methods.model.CompilationEntry;
import com.observe.domain.compiled_methods.model.CompilationTagInfo;
import com.observe.domain.compiled_methods.model.UncommonTrapInfo;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
    void task_done_nested_in_task_is_preserved_and_task_done_still_populated() {
        Tag taskDone = tag("task_done", "success='1'",
            tag("done_detail", "stamp='3.0'", tag("done_leaf", "value='done'")));
        Task task = task(
            tag("phase", "name='setup'", tag("phase_done", "")),
            tag("code_cache", "nmethods='1'"),
            taskDone);
        assertThat(taskDone.getParent()).isSameAs(task);

        Compilation compilation = new Compilation(null, 0);
        compilation.setTagTask(task);
        compilation.setTagTaskDone(taskDone);
        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation);

        assertThat(names(entry.getTask().getAdditionalTags()))
            .containsExactly("phase", "code_cache", "task_done");
        CompilationTagInfo taskDoneChild = entry.getTask().getAdditionalTags().get(2);
        assertThat(names(taskDoneChild.children())).containsExactly("done_detail");
        assertThat(names(taskDoneChild.children().get(0).children())).containsExactly("done_leaf");

        assertThat(entry.getTaskDone()).isNotNull();
        assertThat(names(entry.getTaskDone().getAdditionalTags())).containsExactly("done_detail");
        assertThat(names(entry.getTaskDone().getAdditionalTags().get(0).children())).containsExactly("done_leaf");
    }

    @Test
    void shared_references_are_represented_at_each_position() {
        Tag child = tag("child", "value='1'");
        Tag parent = tag("phase", "", child, child);
        assertThat(parent.getChildren()).hasSize(2);

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation(null, task(parent), null, null));

        CompilationTagInfo phaseInfo = entry.getTask().getAdditionalTags().get(0);
        assertThat(names(phaseInfo.children())).containsExactly("child", "child");
        assertThat(phaseInfo.children().get(0).attributes()).containsEntry("value", "1");
        assertThat(phaseInfo.children().get(1).attributes()).containsEntry("value", "1");
    }

    @Test
    void cyclic_reference_is_rejected() {
        Tag first = tag("first", "");
        Tag second = tag("second", "", first);
        first.addChild(second);

        assertThatThrownBy(() -> CompilationEntryExtractor.toEntry(compilation(null, task(first), null, null)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Cyclic compilation tag tree");
    }

    @Test
    void task_traps_keep_recursive_subtree_and_dedicated_model() {
        Tag trap = tag("uncommon_trap", "bci='10' reason='class_check'", tag("jvms", "bci='10'"));
        Task task = task(trap, tag("eliminate_allocation", "type='scalar_replaced'"));

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation(null, task, null, null));

        assertThat(entry.getTask().getUncommonTraps()).hasSize(1);
        assertThat(entry.getTask().getUncommonTraps().get(0).attributes()).containsEntry("reason", "class_check");
        assertThat(names(entry.getTask().getAdditionalTags())).containsExactly("uncommon_trap", "eliminate_allocation");
        CompilationTagInfo trapInfo = entry.getTask().getAdditionalTags().get(0);
        assertThat(names(trapInfo.children())).containsExactly("jvms");
        assertThat(trapInfo.attributes()).containsEntry("bci", "10").containsEntry("reason", "class_check");
    }

    @Test
    void traps_in_nested_task_done_stay_in_generic_tree_but_not_task_traps() {
        Tag trap = tag("uncommon_trap", "bci='10' reason='class_check'", tag("jvms", "bci='10'"));
        Tag taskDone = tag("task_done", "success='1'", trap);
        Task task = task(taskDone);

        Compilation compilation = new Compilation(null, 0);
        compilation.setTagTask(task);
        compilation.setTagTaskDone(taskDone);

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation);

        assertThat(entry.getTask().getUncommonTraps()).isEmpty();
        assertThat(names(entry.getTask().getAdditionalTags())).containsExactly("task_done");
        CompilationTagInfo taskDoneInfo = entry.getTask().getAdditionalTags().get(0);
        assertThat(names(taskDoneInfo.children())).containsExactly("uncommon_trap");
        assertThat(names(taskDoneInfo.children().get(0).children())).containsExactly("jvms");

        assertThat(names(entry.getTaskDone().getAdditionalTags())).containsExactly("uncommon_trap");
        CompilationTagInfo trapInfo = entry.getTaskDone().getAdditionalTags().get(0);
        assertThat(names(trapInfo.children())).containsExactly("jvms");
        assertThat(trapInfo.attributes())
            .containsEntry("bci", "10")
            .containsEntry("reason", "class_check");
    }

    @Test
    void task_traps_preserve_nested_hierarchy_and_exclude_shared_task_done() {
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
        assertThat(names(entry.getTask().getAdditionalTags())).containsExactly("uncommon_trap", "phase", "task_done");
        CompilationTagInfo phaseInfo = entry.getTask().getAdditionalTags().get(1);
        assertThat(names(phaseInfo.children())).containsExactly("uncommon_trap");
        CompilationTagInfo nestedTrapInfo = phaseInfo.children().get(0);
        assertThat(names(nestedTrapInfo.children())).containsExactly("jvms");
        assertThat(nestedTrapInfo.attributes()).containsEntry("bci", "20").containsEntry("reason", "nested");
        assertThat(names(entry.getTask().getAdditionalTags().get(2).children()))
            .containsExactly("uncommon_trap", "done_detail");
        assertThat(names(entry.getTaskDone().getAdditionalTags())).containsExactly("uncommon_trap", "done_detail");
        assertThat(names(entry.getTaskDone().getAdditionalTags().get(0).children())).containsExactly("jvms");
        assertThat(names(entry.getTaskDone().getAdditionalTags().get(1).children())).containsExactly("uncommon_trap");
        assertThat(names(entry.getTaskDone().getAdditionalTags().get(1).children().get(0).children())).containsExactly("jvms");
    }

    @Test
    void deeply_nested_uncommon_trap_remains_in_tree_and_task_traps() {
        Tag trap = tag("uncommon_trap", "bci='77' reason='branch'", tag("jvms", "bci='77'"));
        Tag levelThree = tag("level_three", "depth='3'", trap);
        Tag levelTwo = tag("level_two", "depth='2'", levelThree);
        Tag levelOne = tag("level_one", "depth='1'", levelTwo);
        Task task = task(levelOne);

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation(null, task, null, null));

        assertThat(entry.getTask().getUncommonTraps()).extracting(UncommonTrapInfo::bci).containsExactly(77);
        assertThat(names(entry.getTask().getAdditionalTags())).containsExactly("level_one");
        CompilationTagInfo one = entry.getTask().getAdditionalTags().get(0);
        assertThat(names(one.children())).containsExactly("level_two");
        CompilationTagInfo two = one.children().get(0);
        assertThat(names(two.children())).containsExactly("level_three");
        CompilationTagInfo three = two.children().get(0);
        assertThat(names(three.children())).containsExactly("uncommon_trap");
        CompilationTagInfo trapInfo = three.children().get(0);
        assertThat(trapInfo.attributes()).containsEntry("bci", "77").containsEntry("reason", "branch");
        assertThat(names(trapInfo.children())).containsExactly("jvms");
    }

    @Test
    void arbitrary_tag_names_and_branching_are_preserved_recursively() {
        Tag alpha = tag("alpha", "k='a'", tag("alpha_one", ""), tag("alpha_two", "n='2'"));
        Tag beta = tag("beta", "k='b'", tag("beta_one", "", tag("beta_deep", "depth='deep'")));
        Task task = task(alpha, beta);

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation(null, task, null, null));

        assertThat(names(entry.getTask().getAdditionalTags())).containsExactly("alpha", "beta");
        CompilationTagInfo alphaInfo = entry.getTask().getAdditionalTags().get(0);
        assertThat(names(alphaInfo.children())).containsExactly("alpha_one", "alpha_two");
        assertThat(alphaInfo.children().get(1).attributes()).containsEntry("n", "2");
        CompilationTagInfo betaInfo = entry.getTask().getAdditionalTags().get(1);
        assertThat(names(betaInfo.children())).containsExactly("beta_one");
        assertThat(names(betaInfo.children().get(0).children())).containsExactly("beta_deep");
        assertThat(betaInfo.children().get(0).children().get(0).attributes()).containsEntry("depth", "deep");
    }

    @Test
    void nested_tags_with_lifecycle_names_are_preserved() {
        Task task = task(
            tag("task_queued", "compile_id='1'", tag("queued_child", "")),
            tag("task", "compile_id='1'", tag("task_child", "")),
            tag("task_done", "success='1'", tag("done_child", "")),
            tag("nmethod", "compile_id='1'", tag("nmethod_child", "")),
            tag("keep", "value='yes'")
        );

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation(null, task, null, null));

        assertThat(names(entry.getTask().getAdditionalTags()))
            .containsExactly("task_queued", "task", "task_done", "nmethod", "keep");
        assertThat(names(entry.getTask().getAdditionalTags().get(0).children())).containsExactly("queued_child");
        assertThat(names(entry.getTask().getAdditionalTags().get(1).children())).containsExactly("task_child");
        assertThat(names(entry.getTask().getAdditionalTags().get(2).children())).containsExactly("done_child");
        assertThat(names(entry.getTask().getAdditionalTags().get(3).children())).containsExactly("nmethod_child");
    }

    @Test
    void preserves_deep_hierarchy_and_sibling_order() {
        Tag greatGrandchild = tag("great_grandchild", "value='deep'");
        Tag grandchild = tag("grandchild", "", greatGrandchild);
        Tag child = tag("child", "", grandchild);
        Tag sibling = tag("sibling", "", tag("sibling_leaf", ""));
        Task task = task(child, sibling, tag("empty", ""));

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation(null, task, null, null));

        assertThat(names(entry.getTask().getAdditionalTags())).containsExactly("child", "sibling", "empty");
        CompilationTagInfo childInfo = entry.getTask().getAdditionalTags().get(0);
        assertThat(names(childInfo.children())).containsExactly("grandchild");
        assertThat(names(childInfo.children().get(0).children())).containsExactly("great_grandchild");
        assertThat(childInfo.children().get(0).children().get(0).attributes()).containsEntry("value", "deep");
        assertThat(names(entry.getTask().getAdditionalTags().get(1).children())).containsExactly("sibling_leaf");
        assertThat(entry.getTask().getAdditionalTags().get(2).children()).isEmpty();
    }

    @Test
    void nested_dedicated_roots_stay_in_place_and_remain_dedicated() {
        Tag queued = tag("task_queued", "compile_id='1'", tag("queued_leaf", ""));
        Tag taskDone = tag("task_done", "success='1'", tag("done_leaf", ""));
        Tag nmethod = tag("nmethod", "compile_id='1'", tag("nmethod_leaf", ""));
        Task task = task(tag("wrapper", "", queued, taskDone, nmethod), tag("task_leaf", ""));

        CompilationEntry entry = CompilationEntryExtractor.toEntry(
            compilation(queued, task, taskDone, nmethod));

        assertThat(names(entry.getTask().getAdditionalTags())).containsExactly("wrapper", "task_leaf");
        CompilationTagInfo wrapper = entry.getTask().getAdditionalTags().get(0);
        assertThat(names(wrapper.children())).containsExactly("task_queued", "task_done", "nmethod");
        assertThat(names(wrapper.children().get(0).children())).containsExactly("queued_leaf");
        assertThat(names(wrapper.children().get(1).children())).containsExactly("done_leaf");
        assertThat(names(wrapper.children().get(2).children())).containsExactly("nmethod_leaf");
        assertThat(names(entry.getQueued().getAdditionalTags())).containsExactly("queued_leaf");
        assertThat(names(entry.getTaskDone().getAdditionalTags())).containsExactly("done_leaf");
        assertThat(names(entry.getNmethod().getAdditionalTags())).containsExactly("nmethod_leaf");
    }

    @Test
    void shared_descendants_are_represented_in_each_lifecycle_projection() {
        Tag shared = tag("shared", "value='1'");
        Tag queued = tag("task_queued", "compile_id='1'", shared);
        Task task = task(shared);

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation(queued, task, null, null));

        assertThat(names(entry.getQueued().getAdditionalTags())).containsExactly("shared");
        assertThat(names(entry.getTask().getAdditionalTags())).containsExactly("shared");
        assertThat(entry.getQueued().getAdditionalTags().get(0).attributes()).containsEntry("value", "1");
        assertThat(entry.getTask().getAdditionalTags().get(0).attributes()).containsEntry("value", "1");
    }

    @Test
    void same_tag_used_for_two_lifecycle_roots_is_projected_twice() {
        Tag queued = tag("task_queued", "compile_id='1'", tag("queued_leaf", ""));
        Task task = task();

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation(queued, task, queued, null));

        assertThat(names(entry.getQueued().getAdditionalTags())).containsExactly("queued_leaf");
        assertThat(names(entry.getTaskDone().getAdditionalTags())).containsExactly("queued_leaf");
    }

    @Test
    void traps_in_nested_dedicated_roots_are_not_task_traps() {
        Tag taskTrap = tag("uncommon_trap", "bci='10'", tag("jvms", "bci='10'"));
        Tag nestedTrap = tag("uncommon_trap", "bci='20'", tag("jvms", "bci='20'"));
        Tag nmethod = tag("nmethod", "compile_id='1'", nestedTrap);
        Task task = task(nmethod, taskTrap);

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation(null, task, null, nmethod));

        assertThat(entry.getTask().getUncommonTraps()).extracting(UncommonTrapInfo::bci).containsExactly(10);
        assertThat(names(entry.getTask().getAdditionalTags())).containsExactly("nmethod", "uncommon_trap");
        CompilationTagInfo nmethodInfo = entry.getTask().getAdditionalTags().get(0);
        assertThat(names(nmethodInfo.children())).containsExactly("uncommon_trap");
        assertThat(names(nmethodInfo.children().get(0).children())).containsExactly("jvms");
        assertThat(names(entry.getNmethod().getAdditionalTags())).containsExactly("uncommon_trap");
        assertThat(names(entry.getNmethod().getAdditionalTags().get(0).children())).containsExactly("jvms");
    }

    @Test
    void traps_in_distinct_nested_lifecycle_tags_stay_in_generic_tree_but_not_task_traps() {
        Tag directTrap = tag("uncommon_trap", "bci='10' reason='direct'");
        Tag queued = tag("task_queued", "compile_id='nested'",
            tag("uncommon_trap", "bci='20' reason='queued'"));
        Tag nestedTask = tag("task", "compile_id='nested'",
            tag("uncommon_trap", "bci='30' reason='nested_task'"));
        Tag nestedDone = tag("task_done", "success='1'",
            tag("uncommon_trap", "bci='40' reason='nested_done'"));
        Tag nestedNmethod = tag("nmethod", "compile_id='nested'",
            tag("uncommon_trap", "bci='50' reason='nested_nmethod'"));
        Task task = task(queued, nestedTask, nestedDone, nestedNmethod, directTrap);

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation(null, task, null, null));

        assertThat(entry.getTask().getUncommonTraps()).extracting(UncommonTrapInfo::bci).containsExactly(10);
        assertThat(names(entry.getTask().getAdditionalTags()))
            .containsExactly("task_queued", "task", "task_done", "nmethod", "uncommon_trap");
        for (int i = 0; i < 4; i++) {
            CompilationTagInfo lifecycle = entry.getTask().getAdditionalTags().get(i);
            assertThat(names(lifecycle.children())).containsExactly("uncommon_trap");
            assertThat(names(lifecycle.children().get(0).children())).isEmpty();
        }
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

    @Test
    void uncommon_traps_are_skipped_when_task_is_the_same_instance_as_task_done() {
        Task task = task(tag("uncommon_trap", "bci='10' reason='ignored'"));

        CompilationTagsExtractor.Extraction result = CompilationTagsExtractor.extract(
            compilation(null, task, task, null));

        assertThat(result.uncommonTraps()).isEmpty();
        assertThat(names(result.taskTags())).containsExactly("uncommon_trap");
    }

    @Test
    void collect_uncommon_traps_skips_null_children_and_descends_into_unnamed_tags() {
        Tag nestedTrap = tag("uncommon_trap", "bci='25' reason='unnamed_child'");
        Tag unnamed = mock(Tag.class);
        when(unnamed.getName()).thenReturn(null);
        when(unnamed.getAttributes()).thenReturn(Map.of());
        when(unnamed.getChildren()).thenReturn(List.of(nestedTrap));

        Task task = mock(Task.class);
        when(task.getChildren()).thenReturn(Arrays.asList(null, unnamed));

        CompilationTagsExtractor.Extraction result = CompilationTagsExtractor.extract(
            compilation(null, task, null, null));

        assertThat(result.uncommonTraps()).extracting(UncommonTrapInfo::bci).containsExactly(25);
    }

    @Test
    void extraction_normalizes_null_lists_to_empty_and_defensively_copies_non_null_lists() {
        CompilationTagsExtractor.Extraction nulls = new CompilationTagsExtractor.Extraction(
            null, null, null, null, null);
        assertThat(nulls.queuedTags()).isEmpty();
        assertThat(nulls.taskTags()).isEmpty();
        assertThat(nulls.taskDoneTags()).isEmpty();
        assertThat(nulls.nmethodTags()).isEmpty();
        assertThat(nulls.uncommonTraps()).isEmpty();

        List<CompilationTagInfo> tagList = new java.util.ArrayList<>(
            List.of(new CompilationTagInfo("phase", Map.of(), List.of())));
        List<UncommonTrapInfo> trapList = new java.util.ArrayList<>(
            List.of(new UncommonTrapInfo(12, Map.of())));
        CompilationTagsExtractor.Extraction copied = new CompilationTagsExtractor.Extraction(
            tagList, tagList, tagList, tagList, trapList);

        tagList.clear();
        trapList.clear();

        assertThat(copied.queuedTags()).hasSize(1);
        assertThat(copied.taskTags()).hasSize(1);
        assertThat(copied.taskDoneTags()).hasSize(1);
        assertThat(copied.nmethodTags()).hasSize(1);
        assertThat(copied.uncommonTraps()).hasSize(1);
        assertThatThrownBy(() -> copied.queuedTags().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> copied.uncommonTraps().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
}
