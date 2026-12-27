package com.observe.domain.analysis.report.methods;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.MetaPackage;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.model.Task;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.compiled_methods.model.CompilationEntry;
import com.observe.domain.compiled_methods.model.CompilationTagInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodJson;
import com.observe.domain.compiled_methods.model.UncommonTrapInfo;
import com.observe.domain.jitlog.parser.JitLogFormat;
import com.observe.infrastructure.jitlog.extract.methods.CompilationEntryExtractor;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventCollector;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchParserFactory;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.List;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

class CompilationTagHierarchyIntegrationTest {

    private static List<String> names(List<CompilationTagInfo> tags) {
        return tags.stream().map(CompilationTagInfo::tagName).toList();
    }

    private static Compilation findCompilation(ILogParser parser, String compileId) {
        for (MetaPackage root : parser.getModel().getPackageManager().getRootPackages()) {
            Compilation result = findCompilation(root, compileId);
            if (result != null) {
                return result;
            }
        }
        return null;
    }

    private static Compilation findCompilation(MetaPackage metaPackage, String compileId) {
        if (metaPackage.getPackageClasses() != null) {
            for (var metaClass : metaPackage.getPackageClasses()) {
                if (metaClass.getMetaMembers() == null) {
                    continue;
                }
                for (var member : metaClass.getMetaMembers()) {
                    if (member.getCompilations() == null) {
                        continue;
                    }
                    for (Compilation compilation : member.getCompilations()) {
                        if (compileId.equals(compilation.getCompileID())) {
                            return compilation;
                        }
                    }
                }
            }
        }
        if (metaPackage.getChildPackages() != null) {
            for (MetaPackage child : metaPackage.getChildPackages()) {
                Compilation result = findCompilation(child, compileId);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }

    @Test
    void real_parser_preserves_recursive_hierarchy_and_identity_based_lifecycle_ownership() throws Exception {
        JitWatchEventCollector collected = new JitWatchEventCollector();
        ILogParser parser = JitWatchParserFactory.create(JitLogFormat.HOTSPOT, collected);
        File log = new File(Objects.requireNonNull(
            getClass().getResource("/hotspot-nested-compilation-tags.log")).toURI());

        parser.processLogFile(log, collected);

        assertThat(collected.snapshot().parseErrors()).isEmpty();
        Compilation compilation = findCompilation(parser, "1");
        assertThat(compilation).isNotNull();

        Task task = compilation.getTagTask();
        assertThat(task.getChildren()).extracting(Tag::getName)
            .containsExactly("wrapper", "task_done");
        Tag wrapper = task.getFirstNamedChild("wrapper");
        assertThat(wrapper.getChildren()).extracting(Tag::getName)
            .containsExactly("leaf", "task", "nmethod", "uncommon_trap");
        assertThat(wrapper.getFirstNamedChild("leaf").getChildren()).extracting(Tag::getName)
            .containsExactly("deep", "deep2");

        CompilationEntry entry = CompilationEntryExtractor.toEntry(compilation);

        assertThat(names(entry.getTask().getAdditionalTags())).containsExactly("wrapper", "task_done");
        CompilationTagInfo wrapperInfo = entry.getTask().getAdditionalTags().get(0);
        assertThat(names(wrapperInfo.children())).containsExactly("leaf", "task", "nmethod", "uncommon_trap");
        assertThat(names(wrapperInfo.children().get(0).children())).containsExactly("deep", "deep2");
        assertThat(names(wrapperInfo.children().get(1).children())).containsExactly("nested_leaf");
        assertThat(names(wrapperInfo.children().get(2).children())).containsExactly("nested_nmethod_leaf");
        assertThat(names(wrapperInfo.children().get(3).children())).containsExactly("jvms");
        assertThat(names(entry.getTask().getAdditionalTags().get(1).children()))
            .containsExactly("done_detail", "uncommon_trap");
        assertThat(entry.getTask().getUncommonTraps()).hasSize(1);
        assertThat(entry.getTask().getUncommonTraps().get(0).bci()).isEqualTo(10);

        assertThat(names(entry.getTaskDone().getAdditionalTags())).containsExactly("done_detail", "uncommon_trap");
        assertThat(names(entry.getTaskDone().getAdditionalTags().get(0).children())).containsExactly("done_leaf");
        assertThat(names(entry.getTaskDone().getAdditionalTags().get(1).children())).containsExactly("jvms");

        List<CompilationEntry> roundTripped = CompiledMethodJson.readCompilations(
            CompiledMethodJson.writeCompilations(List.of(entry)));

        assertThat(roundTripped).hasSize(1);
        assertThat(roundTripped.get(0).getTask().getAdditionalTags())
            .isEqualTo(entry.getTask().getAdditionalTags());
        assertThat(roundTripped.get(0).getTaskDone().getAdditionalTags())
            .isEqualTo(entry.getTaskDone().getAdditionalTags());
    }

    @Test
    void real_parser_preserves_lifecycle_positions_arbitrary_tags_and_isolates_entries() throws Exception {
        JitWatchEventCollector collected = new JitWatchEventCollector();
        ILogParser parser = JitWatchParserFactory.create(JitLogFormat.HOTSPOT, collected);
        File log = new File(Objects.requireNonNull(
            getClass().getResource("/hotspot-nested-compilation-tags.log")).toURI());

        parser.processLogFile(log, collected);

        assertThat(collected.snapshot().parseErrors()).isEmpty();
        Compilation first = findCompilation(parser, "1");
        Compilation second = findCompilation(parser, "2");
        assertThat(first).isNotNull();
        assertThat(second).isNotNull();

        // JITWatch exposes the same task_done node both as a task child and as Compilation.tagTaskDone.
        Tag firstTaskDone = first.getTagTask().getFirstNamedChild("task_done");
        assertThat(firstTaskDone).isNotNull();
        assertThat(first.getTagTaskDone()).isSameAs(firstTaskDone);
        assertThat(firstTaskDone.getParent()).isSameAs(first.getTagTask());

        Tag secondTaskDone = second.getTagTask().getFirstNamedChild("task_done");
        assertThat(secondTaskDone).isNotNull();
        assertThat(second.getTagTaskDone()).isSameAs(secondTaskDone);
        assertThat(secondTaskDone.getParent()).isSameAs(second.getTagTask());

        CompilationEntry firstEntry = CompilationEntryExtractor.toEntry(first);
        CompilationEntry secondEntry = CompilationEntryExtractor.toEntry(second);

        assertThat(firstEntry.getTask().getUncommonTraps()).extracting(UncommonTrapInfo::bci).containsExactly(10);
        assertThat(firstEntry.getTask().getAdditionalTags()).extracting(CompilationTagInfo::tagName)
            .containsExactly("wrapper", "task_done");

        assertThat(secondEntry.getCompileId()).isEqualTo("2");
        assertThat(secondEntry.getQueued().getAttributes()).containsEntry("compile_id", "2");
        assertThat(secondEntry.getTask().getAttributes()).containsEntry("compile_id", "2");
        assertThat(secondEntry.getTaskDone().getSuccess()).isTrue();
        assertThat(secondEntry.getTaskDone().getNativeSize()).isEqualTo(80L);
        assertThat(secondEntry.getNmethod().getAttributes()).containsEntry("compile_id", "2");

        List<CompilationTagInfo> taskTags = secondEntry.getTask().getAdditionalTags();
        assertThat(taskTags).extracting(CompilationTagInfo::tagName)
            .containsExactly(
                "phase",
                "parse",
                "code_cache",
                "future_tag",
                "empty_tag",
                "uncommon_trap",
                "task",
                "nmethod",
                "task_done"
            );

        CompilationTagInfo phase = taskTags.get(0);
        assertThat(phase.attributes()).containsEntry("name", "setup");
        assertThat(names(phase.children())).containsExactly("phase_done");
        assertThat(phase.children().get(0).attributes()).containsEntry("stamp", "0.206");

        CompilationTagInfo parse = taskTags.get(1);
        assertThat(names(parse.children())).containsExactly("parse_done");
        assertThat(parse.children().get(0).attributes()).containsEntry("stamp", "0.207");

        assertThat(taskTags.get(2).tagName()).isEqualTo("code_cache");
        assertThat(taskTags.get(2).attributes()).containsEntry("nmethods", "2");

        CompilationTagInfo future = taskTags.get(3);
        assertThat(future.attributes()).containsEntry("kind", "unknown").containsEntry("custom", "keep");
        assertThat(names(future.children())).containsExactly("future_child");
        assertThat(future.children().get(0).attributes()).containsEntry("value", "nested");

        CompilationTagInfo empty = taskTags.get(4);
        assertThat(empty.attributes()).isEmpty();
        assertThat(empty.children()).isEmpty();

        CompilationTagInfo trap = taskTags.get(5);
        assertThat(trap.attributes())
            .containsEntry("bci", "33")
            .containsEntry("reason", "range_check")
            .containsEntry("action", "recompile")
            .containsEntry("extra", "yes");
        assertThat(names(trap.children())).containsExactly("jvms");

        CompilationTagInfo nestedTask = taskTags.get(6);
        assertThat(names(nestedTask.children())).containsExactly("nested_task_leaf", "uncommon_trap");
        CompilationTagInfo nestedNmethod = taskTags.get(7);
        assertThat(names(nestedNmethod.children())).containsExactly("nested_nmethod_leaf", "uncommon_trap");

        CompilationTagInfo taskDone = taskTags.get(8);
        assertThat(taskDone.attributes()).containsEntry("success", "1").containsEntry("nmsize", "80");
        assertThat(names(taskDone.children())).containsExactly("done_detail", "uncommon_trap");
        assertThat(names(taskDone.children().get(0).children())).containsExactly("done_leaf");
        assertThat(taskDone.children().get(1).attributes()).containsEntry("bci", "44").containsEntry("reason", "in_done");

        assertThat(secondEntry.getTask().getUncommonTraps()).hasSize(1);
        assertThat(secondEntry.getTask().getUncommonTraps().get(0).bci()).isEqualTo(33);
        assertThat(secondEntry.getTask().getUncommonTraps().get(0).attributes())
            .containsEntry("bci", "33")
            .containsEntry("reason", "range_check")
            .containsEntry("action", "recompile")
            .containsEntry("extra", "yes");

        assertThat(secondEntry.getTaskDone().getAdditionalTags())
            .extracting(CompilationTagInfo::tagName)
            .containsExactly("done_detail", "uncommon_trap");
        assertThat(secondEntry.getNmethod().getAdditionalTags()).isEmpty();
        assertThat(secondEntry.getQueued().getAdditionalTags()).isEmpty();
    }
}
