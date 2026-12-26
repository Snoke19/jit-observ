package com.observe.domain.jitlog.parser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CapturingHotSpotLogParserTest {

    @TempDir
    Path tempDir;

    @Test
    void skips_hidden_class_that_fails_with_illegal_access_error() throws IOException {
        Path source = tempDir.resolve("src/com/observe/domain/jitlog/parser/PackagePrivateLambda$$Lambda$1.java");
        Files.createDirectories(source.getParent());
        Files.writeString(source, """
            package com.observe.domain.jitlog.parser;
            
            public final class PackagePrivateLambda$$Lambda$1
                    implements CapturingHotSpotLogParserTest.PackagePrivateTarget {
                @Override
                public void run() {
                }
            }
            """);

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertThat(compiler).isNotNull();

        Path classesDir = Files.createDirectories(tempDir.resolve("classes"));
        String classpath = System.getProperty("java.class.path");
        int exitCode = compiler.run(
            null, null, null,
            "-cp", classpath,
            "-d", classesDir.toString(),
            source.toString()
        );
        assertThat(exitCode).isZero();

        CapturingHotSpotLogParser parser = new CapturingHotSpotLogParser(new ParseCollector());
        parser.getConfig().setClassLocations(List.of(classesDir.toString()));

        assertThat(parser.tryHandleHiddenClass(
            "com.observe.domain.jitlog.parser.PackagePrivateLambda$$Lambda$1/0x1234"
        )).isTrue();
    }

    @Test
    void propagates_class_format_error_for_corrupt_hidden_class() throws IOException {
        Path dumpClass = tempDir.resolve("com/example/Foo$$Lambda$1.class");
        Files.createDirectories(dumpClass.getParent());
        Files.writeString(dumpClass, "not a class file");

        CapturingHotSpotLogParser parser = new CapturingHotSpotLogParser(new ParseCollector());
        parser.getConfig().setClassLocations(List.of(tempDir.toString()));

        assertThatThrownBy(() -> parser.tryHandleHiddenClass("com.example.Foo$$Lambda$1/0x1234"))
            .isInstanceOf(ClassFormatError.class);
    }
}
