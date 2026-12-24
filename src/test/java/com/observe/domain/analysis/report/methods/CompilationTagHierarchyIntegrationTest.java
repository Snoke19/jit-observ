package com.observe.domain.analysis.report.methods;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.MetaPackage;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.model.Task;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.compiled_methods.model.CompilationEntry;
import com.observe.domain.compiled_methods.model.CompilationTagInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodJson;
import com.observe.domain.jitlog.extract.CompilationEntryExtractor;
import com.observe.domain.jitlog.parser.JitLogFormat;
import com.observe.domain.jitlog.parser.JitLogParserFactory;
import com.observe.domain.jitlog.parser.ParseCollector;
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
        ParseCollector collected = new ParseCollector();
        ILogParser parser = JitLogParserFactory.create(JitLogFormat.HOTSPOT, collected);
        File log = new File(Objects.requireNonNull(
            getClass().getResource("/hotspot-nested-compilation-tags.log")).toURI());

        parser.processLogFile(log, collected);

        assertThat(collected.parseErrors()).isEmpty();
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
}
