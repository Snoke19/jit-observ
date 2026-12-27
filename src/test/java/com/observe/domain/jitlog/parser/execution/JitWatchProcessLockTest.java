package com.observe.domain.jitlog.parser.execution;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.core.JITWatchConfig;
import com.chrisnewland.jitwatch.loader.BytecodeLoader;
import com.chrisnewland.jitwatch.model.IMetaMember;
import com.chrisnewland.jitwatch.model.JITDataModel;
import com.chrisnewland.jitwatch.model.bytecode.MemberBytecode;
import com.chrisnewland.jitwatch.parser.ILogParseErrorListener;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.jitlog.extract.methods.ClassBytecodeResolver;
import com.observe.domain.jitlog.extract.methods.CompiledMethodsExtractor;
import com.observe.domain.jitlog.parser.JitLogFormat;
import com.observe.domain.jitlog.parser.ParsedSession;
import com.observe.domain.jitlog.parser.classpath.ClassLocationConfigurer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class JitWatchProcessLockTest {

    private static final long WAIT_SECONDS = 5;

    @TempDir
    Path tempDir;

    private static void await(CountDownLatch latch) throws InterruptedException {
        assertThat(latch.await(WAIT_SECONDS, TimeUnit.SECONDS)).as("latch reached").isTrue();
    }

    private static void awaitUnchecked(CountDownLatch latch) {
        try {
            await(latch);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    private static void shutdown(ExecutorService executor) throws InterruptedException {
        executor.shutdownNow();
        assertThat(executor.awaitTermination(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void parsing_holds_the_shared_lock_while_process_log_file_runs() throws Exception {
        Path log = minimalLog();
        CountDownLatch parseEntered = new CountDownLatch(1);
        CountDownLatch releaseParse = new CountDownLatch(1);
        CountDownLatch otherEntered = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<ParsedSession> parsing = executor.submit(
                () -> runMockedParse(log, parseEntered, releaseParse)
            );

            await(parseEntered);

            Future<?> otherOperation = executor.submit(
                () -> JitWatchProcessLock.run(otherEntered::countDown)
            );

            assertThat(otherEntered.await(200, TimeUnit.MILLISECONDS))
                .as("another JITWatch operation must wait while processLogFile is running")
                .isFalse();

            releaseParse.countDown();

            assertThat(otherEntered.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue();
            assertThat(parsing.get(WAIT_SECONDS, TimeUnit.SECONDS)).isNotNull();
            otherOperation.get(WAIT_SECONDS, TimeUnit.SECONDS);
        } finally {
            releaseParse.countDown();
            shutdown(executor);
        }
    }

    @Test
    void two_parses_are_serialized() throws Exception {
        Path log = minimalLog();
        CountDownLatch firstEntered = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        CountDownLatch secondEntered = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<ParsedSession> first = executor.submit(
                () -> runMockedParse(log, firstEntered, releaseFirst)
            );
            await(firstEntered);

            Future<ParsedSession> second = executor.submit(
                () -> runMockedParse(log, secondEntered, null)
            );

            assertThat(secondEntered.await(200, TimeUnit.MILLISECONDS))
                .as("the second parse must wait for the first processLogFile to finish")
                .isFalse();

            releaseFirst.countDown();

            assertThat(secondEntered.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue();
            first.get(WAIT_SECONDS, TimeUnit.SECONDS);
            second.get(WAIT_SECONDS, TimeUnit.SECONDS);
        } finally {
            releaseFirst.countDown();
            shutdown(executor);
        }
    }

    @Test
    void bytecode_fetch_holds_the_shared_lock() throws Exception {
        Path classes = classFile("com.example.Foo");
        ClassBytecodeResolver resolver = new ClassBytecodeResolver(List.of(classes.toString()));
        IMetaMember member = mock(IMetaMember.class);
        CountDownLatch fetchEntered = new CountDownLatch(1);
        CountDownLatch releaseFetch = new CountDownLatch(1);
        CountDownLatch otherEntered = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<MemberBytecode> resolving = executor.submit(
                () -> resolveWithMockedLoader(resolver, member, "com.example.Foo", fetchEntered, releaseFetch)
            );

            await(fetchEntered);

            Future<?> otherOperation = executor.submit(
                () -> JitWatchProcessLock.run(otherEntered::countDown)
            );

            assertThat(otherEntered.await(200, TimeUnit.MILLISECONDS))
                .as("another JITWatch operation must wait while bytecode is being fetched")
                .isFalse();

            releaseFetch.countDown();

            assertThat(otherEntered.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue();
            assertThat(resolving.get(WAIT_SECONDS, TimeUnit.SECONDS)).isNull();
            otherOperation.get(WAIT_SECONDS, TimeUnit.SECONDS);
        } finally {
            releaseFetch.countDown();
            shutdown(executor);
        }
    }

    @Test
    void two_bytecode_fetches_are_serialized() throws Exception {
        Path classes = classFile("com.example.Foo");
        Files.createDirectories(classes.resolve("com/example"));
        Files.writeString(classes.resolve("com/example/Bar.class"), "");
        ClassBytecodeResolver firstResolver = new ClassBytecodeResolver(List.of(classes.toString()));
        ClassBytecodeResolver secondResolver = new ClassBytecodeResolver(List.of(classes.toString()));
        IMetaMember member = mock(IMetaMember.class);
        CountDownLatch firstEntered = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        CountDownLatch secondEntered = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<MemberBytecode> first = executor.submit(
                () -> resolveWithMockedLoader(firstResolver, member, "com.example.Foo", firstEntered, releaseFirst)
            );
            await(firstEntered);

            Future<MemberBytecode> second = executor.submit(
                () -> resolveWithMockedLoader(secondResolver, member, "com.example.Bar", secondEntered, null)
            );

            assertThat(secondEntered.await(200, TimeUnit.MILLISECONDS))
                .as("the second bytecode fetch must wait for the first to finish")
                .isFalse();

            releaseFirst.countDown();

            assertThat(secondEntered.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue();
            assertThat(first.get(WAIT_SECONDS, TimeUnit.SECONDS)).isNull();
            assertThat(second.get(WAIT_SECONDS, TimeUnit.SECONDS)).isNull();
        } finally {
            releaseFirst.countDown();
            shutdown(executor);
        }
    }

    @Test
    void unrelated_extraction_and_scanning_do_not_wait_for_the_jitwatch_lock() throws Exception {
        CountDownLatch lockHeld = new CountDownLatch(1);
        CountDownLatch releaseLock = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<?> holder = executor.submit(() -> JitWatchProcessLock.run(() -> {
                lockHeld.countDown();
                awaitUnchecked(releaseLock);
            }));
            await(lockHeld);

            ILogParser parser = mock(ILogParser.class);
            when(parser.getModel()).thenReturn(new JITDataModel());
            when(parser.getConfig()).thenReturn(null);
            ParsedSession session = new ParsedSession("test", "test", JitLogFormat.HOTSPOT, parser,
                new JitWatchEventCollector(),
                new ClassLocationConfigurer.ResolvedLocations(Set.of(), List.of()));

            Future<CompiledMethodsInfo> extraction = executor.submit(
                () -> new CompiledMethodsExtractor(session).extract()
            );
            assertThat(extraction.get(WAIT_SECONDS, TimeUnit.SECONDS).getMethods()).isEmpty();

            Future<MemberBytecode> missingClass = executor.submit(() ->
                new ClassBytecodeResolver(List.of(tempDir.toString()))
                    .resolve(mock(IMetaMember.class), "com.example.Missing"));
            assertThat(missingClass.get(WAIT_SECONDS, TimeUnit.SECONDS)).isNull();

            releaseLock.countDown();
            holder.get(WAIT_SECONDS, TimeUnit.SECONDS);
        } finally {
            releaseLock.countDown();
            shutdown(executor);
        }
    }

    private ParsedSession runMockedParse(Path log, CountDownLatch entered, CountDownLatch release) throws Exception {
        try (MockedStatic<JitWatchParserFactory> factory = mockStatic(JitWatchParserFactory.class)) {
            ILogParser parser = mock(ILogParser.class);
            JITWatchConfig config = mock(JITWatchConfig.class);
            when(parser.getConfig()).thenReturn(config);
            doAnswer(invocation -> {
                entered.countDown();
                if (release != null) {
                    awaitUnchecked(release);
                }
                return null;
            }).when(parser).processLogFile(any(File.class), any(ILogParseErrorListener.class));

            factory.when(() -> JitWatchParserFactory.create(any(JitLogFormat.class), any(IJITListener.class)))
                .thenReturn(parser);

            return SerializedParseExecutor.run("test", JitLogFormat.HOTSPOT, log, "hotspot.log");
        }
    }

    private MemberBytecode resolveWithMockedLoader(ClassBytecodeResolver resolver,
                                                   IMetaMember member,
                                                   String className,
                                                   CountDownLatch entered,
                                                   CountDownLatch release) {
        try (MockedStatic<BytecodeLoader> loader = mockStatic(BytecodeLoader.class)) {
            loader.when(() -> BytecodeLoader.fetchBytecodeForClass(anyList(), anyString(), anyBoolean()))
                .thenAnswer(invocation -> {
                    entered.countDown();
                    if (release != null) {
                        awaitUnchecked(release);
                    }
                    return null;
                });

            return resolver.resolve(member, className);
        }
    }

    private Path minimalLog() throws IOException {
        Path log = tempDir.resolve("hotspot.log");
        Files.writeString(log, """
            <?xml version="1.0"?>
            <hotspot_log><vm_arguments><properties>
            </properties></vm_arguments></hotspot_log>
            """);
        return log;
    }

    private Path classFile(String className) throws IOException {
        Path classes = Files.createDirectory(tempDir.resolve("classes"));
        Path classFile = classes.resolve(className.replace('.', '/') + ".class");
        Files.createDirectories(classFile.getParent());
        Files.writeString(classFile, "");
        return classes;
    }
}
