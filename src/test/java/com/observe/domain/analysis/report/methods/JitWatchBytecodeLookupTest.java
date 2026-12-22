package com.observe.domain.analysis.report.methods;

import com.chrisnewland.jitwatch.core.JITWatchConfig;
import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.chrisnewland.jitwatch.util.ClassUtil;
import com.chrisnewland.jitwatch.util.ParseUtil;
import com.observe.demo.Order;
import com.observe.demo.PriceCalculator;
import com.observe.domain.analysis.report.methods.JitWatchBytecodeLookup.Status;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.jitlog.extract.CompiledMethodsExtractor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JitWatchBytecodeLookupTest {

    private static final List<String> CLASS_LOCATIONS =
        List.of(Path.of("target/classes").toAbsolutePath().toString());

    @BeforeAll
    static void configureJitWatchClassLoader() throws Exception {
        ClassUtil.initialise(List.of(Path.of("target/classes").toAbsolutePath().toUri().toURL()));
    }

    private static CompiledMethodInfo extractCalculate(List<String> locations) {
        JITDataModel model = new JITDataModel();
        MetaClass metaClass = ParseUtil.lateLoadMetaClass(model, PriceCalculator.class.getName());
        IMetaMember member = metaClass.getMetaMembers().stream()
            .filter(candidate -> "calculate".equals(candidate.getMemberName()))
            .filter(candidate -> candidate.getParamTypeNames().length == 1
                && Order.class.getName().equals(candidate.getParamTypeNames()[0]))
            .findFirst()
            .orElseThrow();

        Compilation compilation = new Compilation(member, 0);
        compilation.setTagNMethod(new Tag(
            "nmethod",
            "compile_id='1' compiler='c2' level='4'",
            true
        ));
        member.storeCompilation(compilation);
        member.setCompiled(true);

        ILogParser parser = mock(ILogParser.class);
        JITWatchConfig config = mock(JITWatchConfig.class);
        when(parser.getModel()).thenReturn(model);
        when(parser.getConfig()).thenReturn(config);
        when(config.getAllClassLocations()).thenReturn(locations);

        CompiledMethodsInfo report = new CompiledMethodsExtractor(parser).buildCompiledMethods();

        assertThat(report.getMethods()).hasSize(1);
        return report.getMethods().get(0);
    }

    private static Path jarWith(Path tempDir, String className) throws IOException {
        String entry = className.replace('.', '/') + ".class";
        Path jar = tempDir.resolve("app.jar");

        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new JarEntry(entry));
            Files.copy(Path.of("target/classes").resolve(entry), out);
            out.closeEntry();
        }

        return jar;
    }

    @Test
    void registers_class_from_locations_and_finds_public_overload() {
        JITDataModel model = new JITDataModel();

        JitWatchBytecodeLookup.Result result = JitWatchBytecodeLookup.lookup(
            model,
            PriceCalculator.class.getName(),
            "calculate",
            new String[]{Order.class.getName()},
            "double",
            CLASS_LOCATIONS
        );

        assertThat(result.status()).isEqualTo(Status.BYTECODE_AVAILABLE);
        assertThat(model.getPackageManager().getMetaClass(PriceCalculator.class.getName())).isNotNull();
        assertThat(result.member().getParamTypeNames()).containsExactly(Order.class.getName());
        assertThat(result.bytecode().size()).isPositive();
        assertThat(result.bytecode().getInstructions()).isNotEmpty();
    }

    @Test
    void finds_private_overload_with_primitive_parameter() {
        JITDataModel model = new JITDataModel();

        JitWatchBytecodeLookup.Result result = JitWatchBytecodeLookup.lookup(
            model,
            PriceCalculator.class.getName(),
            "calculateTax",
            new String[]{"double"},
            "double",
            CLASS_LOCATIONS
        );

        assertThat(result.status()).isEqualTo(Status.BYTECODE_AVAILABLE);
        assertThat(result.member().getModifierString()).contains("private");
        assertThat(result.bytecode().size()).isPositive();
        assertThat(result.bytecode().getInstructions()).isNotEmpty();
    }

    @Test
    void reports_member_not_found_for_wrong_parameter_types() {
        JitWatchBytecodeLookup.Result result = JitWatchBytecodeLookup.lookup(
            new JITDataModel(),
            PriceCalculator.class.getName(),
            "calculate",
            new String[]{"int"},
            "double",
            CLASS_LOCATIONS
        );

        assertThat(result.status()).isEqualTo(Status.MEMBER_NOT_FOUND);
        assertThat(result.bytecode()).isNull();
    }

    @Test
    void reports_member_not_found_for_wrong_return_type() {
        JitWatchBytecodeLookup.Result result = JitWatchBytecodeLookup.lookup(
            new JITDataModel(),
            PriceCalculator.class.getName(),
            "calculate",
            new String[]{Order.class.getName()},
            "int",
            CLASS_LOCATIONS
        );

        assertThat(result.status()).isEqualTo(Status.MEMBER_NOT_FOUND);
        assertThat(result.bytecode()).isNull();
    }

    @Test
    void reports_class_not_found_when_locations_do_not_contain_the_class() {
        JitWatchBytecodeLookup.Result result = JitWatchBytecodeLookup.lookup(
            new JITDataModel(),
            "com.observe.demo.DoesNotExist",
            "run",
            new String[0],
            null,
            CLASS_LOCATIONS
        );

        assertThat(result.status()).isEqualTo(Status.CLASS_NOT_FOUND);
        assertThat(result.member()).isNull();
        assertThat(result.bytecode()).isNull();
    }

    @Test
    void reports_class_not_in_model_when_registration_cannot_model_the_class() {
        IReadOnlyJITDataModel model = mock(IReadOnlyJITDataModel.class);
        PackageManager packageManager = mock(PackageManager.class);
        when(model.getPackageManager()).thenReturn(packageManager);
        when(packageManager.getMetaClass(PriceCalculator.class.getName())).thenReturn(null);
        when(model.buildAndGetMetaClass(PriceCalculator.class)).thenReturn(null);

        JitWatchBytecodeLookup.Result result = JitWatchBytecodeLookup.lookup(
            model,
            PriceCalculator.class.getName(),
            "calculate",
            new String[]{Order.class.getName()},
            "double",
            CLASS_LOCATIONS
        );

        assertThat(result.status()).isEqualTo(Status.CLASS_NOT_IN_MODEL);
        assertThat(result.bytecode()).isNull();
    }

    @Test
    void reports_class_bytecode_unavailable_when_jitwatch_returns_null() {
        IReadOnlyJITDataModel model = mock(IReadOnlyJITDataModel.class);
        MetaClass metaClass = mock(MetaClass.class);
        IMetaMember member = mock(IMetaMember.class);
        when(member.getMetaClass()).thenReturn(metaClass);
        when(metaClass.getClassBytecode(model, CLASS_LOCATIONS)).thenReturn(null);

        JitWatchBytecodeLookup.Result result =
            JitWatchBytecodeLookup.lookup(model, member, CLASS_LOCATIONS);

        assertThat(result.status()).isEqualTo(Status.CLASS_BYTECODE_UNAVAILABLE);
        assertThat(result.member()).isSameAs(member);
        assertThat(result.bytecode()).isNull();
    }

    @Test
    void extractor_populates_bytecode_fields_for_an_application_class() {
        CompiledMethodInfo method = extractCalculate(CLASS_LOCATIONS);

        assertThat(method.getModifiers()).isEqualTo("public");
        assertThat(method.isConstructor()).isFalse();
        assertThat(method.getBytecodeSizeBytes()).isPositive();
        assertThat(method.getBytecodeInstructionCount()).isPositive();
        assertThat(method.getExceptionHandlerCount()).isNotNull();
        assertThat(method.getLineTableEntryCount()).isPositive();
        assertThat(method.getFirstSourceLine()).isPositive();
        assertThat(method.getLastSourceLine()).isPositive();
    }

    @Test
    void extractor_reads_bytecode_from_a_jar_location(@TempDir Path tempDir) throws IOException {
        Path jar = jarWith(tempDir, PriceCalculator.class.getName());

        CompiledMethodInfo method = extractCalculate(List.of(jar.toString()));

        assertThat(method.getBytecodeSizeBytes()).isPositive();
        assertThat(method.getBytecodeInstructionCount()).isPositive();
        assertThat(method.getFirstSourceLine()).isPositive();
    }
}
