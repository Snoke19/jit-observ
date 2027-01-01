package com.observe.infrastructure.jitlog.parser;

import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.compiled_methods.model.Compiler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class AnalysisReportAssemblerCompiledMethodsTest {

    @TempDir
    Path tempDir;

    @Test
    void extracts_compiled_methods_from_a_real_log() throws Exception {
        String body = """
            <task_queued compile_id='1' method='java.lang.String hashCode ()I' bytes='60' count='1' iicount='1' level='3' stamp='0.100'/>
            <task compile_id='1' method='java.lang.String hashCode ()I' bytes='60' count='1' iicount='1' level='3' stamp='0.105'>
            <task_done success='1' nmsize='72' count='1' stamp='0.112'/>
            </task>
            <nmethod compile_id='1' compiler='c1' level='3' size='264' entry='0x1' address='0x1' method='java.lang.String hashCode ()I' bytes='60' count='1' iicount='1' stamp='0.110'/>
            """;

        CompiledMethodsInfo info = ParserTestLog.assemble(tempDir, ParserTestLog.wrap(body))
            .compiledMethods();

        assertThat(info.getMethods()).hasSize(1);
        CompiledMethodInfo method = info.getMethods().get(0);
        assertThat(method.getClassSignature()).isEqualTo("java.lang.String");
        assertThat(method.getMemberName()).isEqualTo("hashCode");
        assertThat(method.getReturnTypeName()).isEqualTo("int");
        assertThat(method.getParamTypeNames()).isEmpty();
        assertThat(method.getCompilations()).hasSize(1);
        assertThat(method.getCompilations().get(0).getCompileId()).isEqualTo("1");
        assertThat(method.getCompilations().get(0).getNmethod()).isNotNull();
        assertThat(method.getCompilations().get(0).getNmethod().getCompiler()).isEqualTo(Compiler.C1);
        assertThat(method.getCompilations().get(0).getTask()).isNotNull();
        assertThat(method.getCompilations().get(0).getTaskDone()).isNotNull();
        assertThat(method.getCompilations().get(0).getTaskDone().getSuccess()).isTrue();
    }

    @Test
    void returns_no_methods_for_a_log_without_compilations() throws Exception {
        String body = """
            <vm_arguments>
            <command>
            com.observe.demo.Test
            </command>
            </vm_arguments>
            """;

        assertThat(ParserTestLog.assemble(tempDir, ParserTestLog.wrap(body))
            .compiledMethods().getMethods()).isEmpty();
    }
}
