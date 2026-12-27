package com.observe.domain.analysis.report.methods;

import com.chrisnewland.jitwatch.model.IMetaMember;
import com.chrisnewland.jitwatch.model.MemberSignatureParts;
import com.chrisnewland.jitwatch.model.bytecode.MemberBytecode;
import com.observe.infrastructure.jitlog.extract.methods.ClassBytecodeResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ClassBytecodeResolverTest {

    @TempDir
    Path tempDir;

    @Test
    void resolves_bytecode_for_hidden_class_fqn() throws IOException {
        Path source = tempDir.resolve("src/com/example/Foo$$Lambda$1.java");
        Files.createDirectories(source.getParent());
        Files.writeString(source, """
            package com.example;
            
            public final class Foo$$Lambda$1 {
                public int run(int x) {
                    return x + 1;
                }
            }
            """);

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertThat(compiler).isNotNull();

        Path classesDir = Files.createDirectories(tempDir.resolve("classes"));
        int exitCode = compiler.run(null, null, null, "-d", classesDir.toString(), source.toString());
        assertThat(exitCode).isZero();

        IMetaMember member = mock(IMetaMember.class);
        when(member.getMemberName()).thenReturn("run");
        when(member.matchesSignature(any(MemberSignatureParts.class), anyBoolean()))
            .thenAnswer(invocation -> "run".equals(invocation.<MemberSignatureParts>getArgument(0).getMemberName()));

        ClassBytecodeResolver resolver = new ClassBytecodeResolver(List.of(classesDir.toString()));
        MemberBytecode bytecode = resolver.resolve(member, "com.example.Foo$$Lambda$1/0x1234");

        assertThat(bytecode).isNotNull();
        assertThat(bytecode.getInstructions()).isNotEmpty();
    }

    @Test
    void returns_null_when_class_is_not_in_class_locations() {
        IMetaMember member = mock(IMetaMember.class);
        ClassBytecodeResolver resolver = new ClassBytecodeResolver(List.of(tempDir.toString()));

        assertThat(resolver.resolve(member, "com.example.Missing$$Lambda$1/0x1234")).isNull();
    }
}
