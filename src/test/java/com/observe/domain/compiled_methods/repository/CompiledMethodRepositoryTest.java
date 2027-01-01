package com.observe.domain.compiled_methods.repository;

import com.observe.domain.compiled_methods.model.CompilationEntry;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.compiled_methods.model.Level;
import com.observe.domain.session.model.Session;
import com.observe.domain.session.repository.SessionRepository;
import com.observe.domain.workspace.model.Workspace;
import com.observe.domain.workspace.repository.WorkspaceRepository;
import com.observe.share.AbstractSqliteRepositoryTest;
import com.observe.shared.pagination.PageRequest;
import com.observe.shared.pagination.SortDirection;
import com.observe.shared.persistence.PersistenceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CompiledMethodRepositoryTest extends AbstractSqliteRepositoryTest {

    private CompiledMethodRepository compiledMethodRepository;
    private UUID sessionId;

    @BeforeEach
    void setUp() {
        compiledMethodRepository = new CompiledMethodRepository(jdbcTemplate, transactionManager);
        sessionId = createWorkspaceAndSession();
    }

    private UUID createWorkspaceAndSession() {
        UUID workspaceId = UUID.randomUUID();
        UUID newSessionId = UUID.randomUUID();

        new WorkspaceRepository(jdbcTemplate)
            .save(new Workspace(workspaceId, "Test workspace", null, Instant.now()));

        new SessionRepository(jdbcTemplate).save(
            Session.builder()
                .id(newSessionId)
                .name("Test session")
                .state(Session.State.DONE)
                .status(Session.Status.OK)
                .createdAt(Instant.now())
                .reportFileSize(100L)
                .workspaceId(workspaceId.toString())
                .build(),
            workspaceId.toString()
        );

        return newSessionId;
    }

    private CompiledMethodInfo aCompiledMethodInfo() {
        return aCompiledMethodInfo("Lcom/observe/Example;", "calculate");
    }

    private CompiledMethodInfo aCompiledMethodInfo(String classSignature) {
        return aCompiledMethodInfo(classSignature, "calculate");
    }

    private CompiledMethodInfo aCompiledMethodInfo(String classSignature, String memberName) {
        return CompiledMethodInfo.builder()
            .sessionId(sessionId)
            .classSignature(classSignature)
            .memberName(memberName)
            .returnTypeName("int")
            .paramTypeNames(new String[]{"int", "java.lang.String"})
            .modifiers("public static")
            .constructor(false)
            .createdAt(Instant.now())
            .build();
    }

    private void saveAll(UUID id, List<CompiledMethodInfo> methods) {
        compiledMethodRepository.saveAll(id, methods);
    }

    private void saveAll(List<CompiledMethodInfo> methods) {
        saveAll(sessionId, methods);
    }

    @Nested
    class Save {

        @Test
        void saveAll_throws_when_session_id_is_null() {
            assertThatThrownBy(() -> compiledMethodRepository.saveAll(null, List.of()))
                .hasMessageContaining("sessionId");
        }

        @Test
        void saveAll_throws_when_methods_are_null() {
            assertThatThrownBy(() -> compiledMethodRepository.saveAll(sessionId, null))
                .hasMessageContaining("methods");
        }

        @Test
        void saveAll_throws_when_created_at_is_null() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();

            assertThatThrownBy(() -> compiledMethodRepository.saveAll(sessionId, List.of(method)))
                .hasMessageContaining("createdAt");
        }

        @Test
        void saveAll_validates_every_method_before_writing() {
            CompiledMethodInfo valid = aCompiledMethodInfo();

            assertThatThrownBy(() -> compiledMethodRepository.saveAll(sessionId, Arrays.asList(valid, null)))
                .hasMessageContaining("method");

            assertThat(compiledMethodRepository.countBySessionId(sessionId)).isZero();
        }

        @Test
        void saveAll_rolls_back_all_rows_when_a_later_row_fails() {
            CompiledMethodInfo first = aCompiledMethodInfo();
            CompiledMethodInfo duplicate = CompiledMethodInfo.builder()
                .methodId(first.getMethodId())
                .createdAt(first.getCreatedAt())
                .build();

            assertThatThrownBy(() -> saveAll(List.of(first, duplicate)))
                .isInstanceOf(PersistenceException.class);

            assertThat(compiledMethodRepository.countBySessionId(sessionId)).isZero();
        }

        @Nested
        class SaveAndRetrieve {

            @Test
            void saveAll_does_nothing_when_methods_are_empty() {
                compiledMethodRepository.saveAll(sessionId, List.of());

                assertThat(compiledMethodRepository.findById(sessionId, UUID.randomUUID())).isEmpty();
            }

            @Test
            void saveAll_persists_and_retrieves_all_method_fields() {
                CompiledMethodInfo method = aCompiledMethodInfo();
                method.addCompilation(CompilationEntry.builder()
                    .compileId("42")
                    .task(CompilationEntry.TaskInfo.builder()
                        .stampMillis(1.25)
                        .failureReason("stale task")
                        .build())
                    .taskDone(CompilationEntry.TaskDoneInfo.builder()
                        .success(false)
                        .nativeSize(256L)
                        .build())
                    .nmethod(CompilationEntry.NmethodInfo.builder()
                        .compiler(Compiler.C2)
                        .build())
                    .build());

                saveAll(List.of(method));

                CompiledMethodInfo saved = compiledMethodRepository
                    .findById(sessionId, method.getMethodId())
                    .orElseThrow();
                assertThat(saved)
                    .usingRecursiveComparison()
                    .ignoringFields("createdAt")
                    .isEqualTo(method);
                assertThat(saved.getCreatedAt()).isEqualTo(method.getCreatedAt().truncatedTo(ChronoUnit.MILLIS));
                assertThat(saved.getCompilationEntries()).hasSize(1);
            }
        }
    }

    @Nested
    class FindMethods {

        @Test
        void findBySessionId_throws_when_session_id_is_null() {
            assertThatThrownBy(() -> compiledMethodRepository.findMethods(null, List.of(), null, PageRequest.of(10, 0)))
                .hasMessageContaining("sessionId");
        }

        @Test
        void findBySessionId_returns_everything_when_no_filters_given() {
            CompiledMethodInfo a = aCompiledMethodInfo();
            CompiledMethodInfo b = aCompiledMethodInfo();
            saveAll(List.of(a, b));

            List<CompiledMethodInfo> result = compiledMethodRepository.findMethods(sessionId.toString(), List.of(), null, PageRequest.of(10, 0));

            assertThat(result)
                .extracting(CompiledMethodInfo::getMethodId)
                .containsExactlyInAnyOrder(a.getMethodId(), b.getMethodId());
        }

        @Test
        void findBySessionId_does_not_return_methods_from_a_different_session() {
            UUID otherSessionId = createWorkspaceAndSession();
            saveAll(otherSessionId, List.of(aCompiledMethodInfo()));

            List<CompiledMethodInfo> result = compiledMethodRepository.findMethods(sessionId.toString(), List.of(), null, PageRequest.of(10, 0));

            assertThat(result).isEmpty();
        }

        @Test
        void combines_package_filter_and_search_with_and_semantics() {
            CompiledMethodInfo matchesBoth = aCompiledMethodInfo("com.observe.Calculator", "calculate");
            CompiledMethodInfo matchesPackageOnly = aCompiledMethodInfo("com.observe.Thing", "doThing");
            CompiledMethodInfo matchesSearchOnly = aCompiledMethodInfo("org.other.Calculator", "calculate");
            saveAll(List.of(matchesBoth, matchesPackageOnly, matchesSearchOnly));

            List<CompiledMethodInfo> result = compiledMethodRepository.findMethods(
                sessionId.toString(), List.of("com.observe"), "calc", PageRequest.of(10, 0));

            assertThat(result)
                .extracting(CompiledMethodInfo::getMethodId)
                .containsExactly(matchesBoth.getMethodId());
        }

        @Nested
        class PackageFilter {

            @Test
            void matches_classes_under_a_single_package_token() {
                CompiledMethodInfo inPackage = aCompiledMethodInfo("com.observe.Example");
                CompiledMethodInfo outOfPackage = aCompiledMethodInfo("org.other.Thing");
                saveAll(List.of(inPackage, outOfPackage));

                List<CompiledMethodInfo> result =
                    compiledMethodRepository.findMethods(sessionId.toString(), List.of("com.observe"), null, PageRequest.of(10, 0));

                assertThat(result)
                    .extracting(CompiledMethodInfo::getMethodId)
                    .containsExactly(inPackage.getMethodId());
            }

            @Test
            void matches_any_of_several_package_tokens() {
                CompiledMethodInfo inFirst = aCompiledMethodInfo("com.observe.Example");
                CompiledMethodInfo inSecond = aCompiledMethodInfo("org.other.Thing");
                CompiledMethodInfo inNeither = aCompiledMethodInfo("net.elsewhere.Thing");
                saveAll(List.of(inFirst, inSecond, inNeither));

                List<CompiledMethodInfo> result = compiledMethodRepository.findMethods(
                    sessionId.toString(), List.of("com.observe", "org.other"), null, PageRequest.of(10, 0));

                assertThat(result)
                    .extracting(CompiledMethodInfo::getMethodId)
                    .containsExactlyInAnyOrder(inFirst.getMethodId(), inSecond.getMethodId());
            }

            @Test
            void does_not_match_a_package_that_is_only_a_prefix_of_the_token() {
                CompiledMethodInfo lookalike = aCompiledMethodInfo("com.observers.Example");
                saveAll(List.of(lookalike));

                List<CompiledMethodInfo> result =
                    compiledMethodRepository.findMethods(sessionId.toString(), List.of("com.observe"), null, PageRequest.of(10, 0));

                assertThat(result).isEmpty();
            }

            @Test
            void treats_percent_and_underscore_in_a_token_as_literal_characters() {
                CompiledMethodInfo literalMatch = aCompiledMethodInfo("com.ob_erve.Example");
                CompiledMethodInfo wildcardVictim = aCompiledMethodInfo("com.observe.Example");
                saveAll(List.of(literalMatch, wildcardVictim));

                List<CompiledMethodInfo> result =
                    compiledMethodRepository.findMethods(sessionId.toString(), List.of("com.ob_erve"), null, PageRequest.of(10, 0));

                assertThat(result)
                    .extracting(CompiledMethodInfo::getMethodId)
                    .containsExactly(literalMatch.getMethodId());
            }

            @Test
            void returns_empty_when_no_method_matches_any_token() {
                saveAll(List.of(aCompiledMethodInfo("com.other.Example")));

                List<CompiledMethodInfo> result =
                    compiledMethodRepository.findMethods(sessionId.toString(), List.of("com.nomatch"), null, PageRequest.of(10, 0));

                assertThat(result).isEmpty();
            }
        }

        @Nested
        class SearchFilter {

            @Test
            void matches_on_member_name() {
                CompiledMethodInfo matching = aCompiledMethodInfo("Lcom/observe/Example;", "calculate");
                CompiledMethodInfo other = aCompiledMethodInfo("Lcom/observe/Example;", "otherMethod");
                saveAll(List.of(matching, other));

                List<CompiledMethodInfo> result =
                    compiledMethodRepository.findMethods(sessionId.toString(), List.of(), "calc", PageRequest.of(10, 0));

                assertThat(result)
                    .extracting(CompiledMethodInfo::getMethodId)
                    .containsExactly(matching.getMethodId());
            }

            @Test
            void matches_on_class_signature() {
                CompiledMethodInfo matching = aCompiledMethodInfo("com.observe.Calculator", "calculate");
                CompiledMethodInfo other = aCompiledMethodInfo("com.observe.Thing", "doThing");
                saveAll(List.of(matching, other));

                List<CompiledMethodInfo> result =
                    compiledMethodRepository.findMethods(sessionId.toString(), List.of(), "Calc", PageRequest.of(10, 0));

                assertThat(result)
                    .extracting(CompiledMethodInfo::getMethodId)
                    .containsExactly(matching.getMethodId());
            }

            @Test
            void blank_search_term_is_ignored() {
                saveAll(List.of(aCompiledMethodInfo()));

                List<CompiledMethodInfo> result =
                    compiledMethodRepository.findMethods(sessionId.toString(), List.of(), "   ", PageRequest.of(10, 0));

                assertThat(result).hasSize(1);
            }

            @Test
            void returns_empty_when_search_matches_nothing() {
                saveAll(List.of(aCompiledMethodInfo()));

                List<CompiledMethodInfo> result =
                    compiledMethodRepository.findMethods(sessionId.toString(), List.of(), "nonexistentxyz", PageRequest.of(10, 0));

                assertThat(result).isEmpty();
            }
        }
    }

    @Nested
    class Sorting {

        private CompiledMethodInfo alpha() {
            CompiledMethodInfo method = aCompiledMethodInfo("com.example.Alpha", "alpha");
            method.addCompilation(CompilationEntry.builder().compileId("1").build());
            method.addCompilation(CompilationEntry.builder()
                .compileId("10")
                .queued(CompilationEntry.QueuedInfo.builder()
                    .stampMillis(10.0)
                    .level(Level.LEVEL_4)
                    .iicount(100L)
                    .build())
                .task(CompilationEntry.TaskInfo.builder().stampMillis(20.0).build())
                .taskDone(CompilationEntry.TaskDoneInfo.builder().nativeSize(300L).build())
                .nmethod(CompilationEntry.NmethodInfo.builder()
                    .stampMillis(30.0)
                    .compiler(Compiler.C2)
                    .level(Level.LEVEL_4)
                    .build())
                .build());
            return method;
        }

        private CompiledMethodInfo beta() {
            CompiledMethodInfo method = aCompiledMethodInfo("com.example.Beta", "beta");
            method.addCompilation(CompilationEntry.builder()
                .compileId("2")
                .queued(CompilationEntry.QueuedInfo.builder()
                    .stampMillis(20.0)
                    .level(Level.LEVEL_1)
                    .iicount(200L)
                    .build())
                .task(CompilationEntry.TaskInfo.builder().stampMillis(10.0).build())
                .taskDone(CompilationEntry.TaskDoneInfo.builder().nativeSize(100L).build())
                .nmethod(CompilationEntry.NmethodInfo.builder()
                    .stampMillis(40.0)
                    .compiler(Compiler.C1)
                    .level(Level.LEVEL_1)
                    .build())
                .build());
            return method;
        }

        private CompiledMethodInfo gamma() {
            return aCompiledMethodInfo("com.example.Gamma", "gamma");
        }

        private List<String> sortedMembers(String sort, SortDirection direction) {
            return compiledMethodRepository.findMethods(
                    sessionId.toString(),
                    List.of(),
                    null,
                    PageRequest.of(10, 0, sort, direction))
                .stream()
                .map(CompiledMethodInfo::getMemberName)
                .toList();
        }

        private void saveFixtures() {
            saveAll(List.of(alpha(), beta(), gamma()));
        }

        @Test
        void sorts_by_every_column_with_nulls_last_regardless_of_direction() {
            saveFixtures();

            assertThat(sortedMembers("compileId", SortDirection.ASC)).containsExactly("beta", "alpha", "gamma");
            assertThat(sortedMembers("compileId", SortDirection.DESC)).containsExactly("alpha", "beta", "gamma");
            assertThat(sortedMembers("method", SortDirection.ASC)).containsExactly("alpha", "beta", "gamma");
            assertThat(sortedMembers("method", SortDirection.DESC)).containsExactly("gamma", "beta", "alpha");
            assertThat(sortedMembers("compiler", SortDirection.ASC)).containsExactly("beta", "alpha", "gamma");
            assertThat(sortedMembers("compiler", SortDirection.DESC)).containsExactly("alpha", "beta", "gamma");
            assertThat(sortedMembers("level", SortDirection.ASC)).containsExactly("beta", "alpha", "gamma");
            assertThat(sortedMembers("level", SortDirection.DESC)).containsExactly("alpha", "beta", "gamma");
            assertThat(sortedMembers("iicount", SortDirection.ASC)).containsExactly("alpha", "beta", "gamma");
            assertThat(sortedMembers("iicount", SortDirection.DESC)).containsExactly("beta", "alpha", "gamma");
            assertThat(sortedMembers("compiles", SortDirection.ASC)).containsExactly("gamma", "beta", "alpha");
            assertThat(sortedMembers("compiles", SortDirection.DESC)).containsExactly("alpha", "beta", "gamma");
            assertThat(sortedMembers("nativeSize", SortDirection.ASC)).containsExactly("beta", "alpha", "gamma");
            assertThat(sortedMembers("nativeSize", SortDirection.DESC)).containsExactly("alpha", "beta", "gamma");
            assertThat(sortedMembers("queued", SortDirection.ASC)).containsExactly("alpha", "beta", "gamma");
            assertThat(sortedMembers("queued", SortDirection.DESC)).containsExactly("beta", "alpha", "gamma");
            assertThat(sortedMembers("compileStart", SortDirection.ASC)).containsExactly("beta", "alpha", "gamma");
            assertThat(sortedMembers("compileStart", SortDirection.DESC)).containsExactly("alpha", "beta", "gamma");
            assertThat(sortedMembers("nmethodEmit", SortDirection.ASC)).containsExactly("alpha", "beta", "gamma");
            assertThat(sortedMembers("nmethodEmit", SortDirection.DESC)).containsExactly("beta", "alpha", "gamma");
        }

        @Test
        void applies_limit_and_offset_after_sorting() {
            saveFixtures();

            List<String> middle = compiledMethodRepository.findMethods(
                    sessionId.toString(), List.of(), null, PageRequest.of(1, 1, "compiles", SortDirection.DESC))
                .stream()
                .map(CompiledMethodInfo::getMemberName)
                .toList();
            List<String> last = compiledMethodRepository.findMethods(
                    sessionId.toString(), List.of(), null, PageRequest.of(2, 1, "compiles", SortDirection.DESC))
                .stream()
                .map(CompiledMethodInfo::getMemberName)
                .toList();

            assertThat(middle).containsExactly("beta");
            assertThat(last).containsExactly("beta", "gamma");
        }

        @Test
        void breaks_ties_by_declaring_class_member_and_method_id() {
            CompiledMethodInfo zeta = aCompiledMethodInfo("com.example.Zeta", "run");
            CompiledMethodInfo alpha = aCompiledMethodInfo("com.example.Alpha", "run");
            saveAll(List.of(zeta, alpha));

            List<String> classes = compiledMethodRepository.findMethods(
                    sessionId.toString(), List.of(), null, PageRequest.of(10, 0, "iicount", SortDirection.DESC))
                .stream()
                .map(CompiledMethodInfo::getClassSignature)
                .toList();

            assertThat(classes).containsExactly("com.example.Alpha", "com.example.Zeta");
        }

        @Test
        void sorts_level_using_the_same_c2_fallback_as_the_model() {
            CompiledMethodInfo c2 = aCompiledMethodInfo("com.example.C2", "c2");
            c2.addCompilation(CompilationEntry.builder()
                .nmethod(CompilationEntry.NmethodInfo.builder().compiler(Compiler.C2).build())
                .build());
            CompiledMethodInfo level1 = aCompiledMethodInfo("com.example.L1", "l1");
            level1.addCompilation(CompilationEntry.builder()
                .nmethod(CompilationEntry.NmethodInfo.builder()
                    .compiler(Compiler.C1)
                    .level(Level.LEVEL_1)
                    .build())
                .build());
            saveAll(List.of(c2, level1));

            assertThat(sortedMembers("level", SortDirection.ASC)).containsExactly("l1", "c2");
        }

        @Test
        void rejects_an_unknown_sort_field() {
            assertThatThrownBy(() -> sortedMembers("unknown", SortDirection.ASC))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid sort field: unknown");
        }
    }

    @Nested
    class PaginationAndCounts {

        @Test
        void paginates_in_deterministic_order() {
            CompiledMethodInfo a = aCompiledMethodInfo("com.observe.Alpha", "run");
            CompiledMethodInfo b = aCompiledMethodInfo("com.observe.Alpha", "run");
            CompiledMethodInfo c = aCompiledMethodInfo("com.observe.Beta", "run");
            saveAll(List.of(c, a, b));

            List<CompiledMethodInfo> allMethods = compiledMethodRepository.findMethods(
                sessionId.toString(), List.of(), null, PageRequest.of(10, 0));

            List<UUID> firstPage = allMethods.stream()
                .limit(2)
                .map(CompiledMethodInfo::getMethodId)
                .toList();
            List<UUID> secondPage = allMethods.stream()
                .skip(2).limit(2)
                .map(CompiledMethodInfo::getMethodId)
                .toList();

            List<UUID> all = allMethods.stream()
                .map(CompiledMethodInfo::getMethodId)
                .toList();

            assertThat(firstPage).containsExactlyElementsOf(all.subList(0, 2));
            assertThat(secondPage).containsExactlyElementsOf(all.subList(2, 3));
        }

        @Test
        void counts_all_methods_of_the_session() {
            UUID otherSessionId = createWorkspaceAndSession();
            saveAll(List.of(aCompiledMethodInfo(), aCompiledMethodInfo()));
            saveAll(otherSessionId, List.of(aCompiledMethodInfo()));

            assertThat(compiledMethodRepository.countBySessionId(sessionId)).isEqualTo(2);
            assertThat(compiledMethodRepository.countBySessionId(otherSessionId)).isEqualTo(1);
        }

        @Test
        void deletes_only_the_requested_session() {
            UUID otherSessionId = createWorkspaceAndSession();
            saveAll(List.of(aCompiledMethodInfo()));
            saveAll(otherSessionId, List.of(aCompiledMethodInfo()));

            assertThat(compiledMethodRepository.deleteBySessionId(sessionId)).isEqualTo(1);
            assertThat(compiledMethodRepository.countBySessionId(sessionId)).isZero();
            assertThat(compiledMethodRepository.countBySessionId(otherSessionId)).isEqualTo(1);
        }
    }

    @Nested
    class FindMethodOptions {

        @Test
        void returns_only_the_identity_fields_of_the_requested_page() {
            CompiledMethodInfo a = aCompiledMethodInfo("com.observe.Alpha", "run");
            CompiledMethodInfo b = aCompiledMethodInfo("com.observe.Beta", "walk");
            saveAll(List.of(a, b));

            List<CompiledMethodInfo> page =
                compiledMethodRepository.findMethodOptions(sessionId.toString(), null, PageRequest.of(1, 0));

            assertThat(page).hasSize(1);
            CompiledMethodInfo option = page.get(0);
            assertThat(option.getMethodId()).isEqualTo(a.getMethodId());
            assertThat(option.getMemberName()).isEqualTo("run");
            assertThat(option.getClassSignature()).isEqualTo("com.observe.Alpha");
            assertThat(option.getReturnTypeName()).isEqualTo("int");
            assertThat(option.getParamTypeNames()).containsExactly("int", "java.lang.String");
        }

        @Test
        void applies_limit_and_offset_in_deterministic_order() {
            CompiledMethodInfo a = aCompiledMethodInfo("com.observe.Alpha", "walk");
            CompiledMethodInfo b = aCompiledMethodInfo("com.observe.Alpha", "run");
            CompiledMethodInfo c = aCompiledMethodInfo("com.observe.Beta", "run");
            saveAll(List.of(c, a, b));

            List<CompiledMethodInfo> page =
                compiledMethodRepository.findMethodOptions(sessionId.toString(), null, PageRequest.of(1, 1));

            assertThat(page)
                .extracting(CompiledMethodInfo::getMethodId)
                .containsExactly(a.getMethodId());
        }

        @Test
        void returns_an_empty_page_beyond_the_total() {
            saveAll(List.of(aCompiledMethodInfo()));

            assertThat(compiledMethodRepository.findMethodOptions(
                sessionId.toString(), null, PageRequest.of(10, 10))).isEmpty();
            assertThat(compiledMethodRepository.countMethodOptions(sessionId.toString(), null)).isEqualTo(1);
        }

        @Test
        void orders_identical_class_and_member_names_by_method_id() {
            CompiledMethodInfo a = aCompiledMethodInfo("com.observe.Alpha", "run");
            CompiledMethodInfo b = aCompiledMethodInfo("com.observe.Alpha", "run");
            CompiledMethodInfo c = aCompiledMethodInfo("com.observe.Beta", "run");
            saveAll(List.of(c, b, a));

            List<String> expected = Stream.of(a, b)
                .sorted(Comparator.comparing(method -> method.getMethodId().toString()))
                .map(method -> method.getMethodId().toString())
                .toList();

            assertThat(compiledMethodRepository.findMethodOptions(
                sessionId.toString(), null, PageRequest.of(10, 0)))
                .extracting(CompiledMethodInfo::getMethodId)
                .containsExactly(UUID.fromString(expected.get(0)), UUID.fromString(expected.get(1)), c.getMethodId());
        }

        @Test
        void counts_the_filtered_options() {
            saveAll(List.of(
                aCompiledMethodInfo("com.observe.Calculator", "calculate"),
                aCompiledMethodInfo("com.observe.Thing", "doThing"),
                aCompiledMethodInfo("org.other.Calculator", "calculate")
            ));

            assertThat(compiledMethodRepository.countMethodOptions(sessionId.toString(), "calc")).isEqualTo(2);
            assertThat(compiledMethodRepository.findMethodOptions(
                sessionId.toString(), "calc", PageRequest.of(10, 0))).hasSize(2);
        }

        @Test
        void search_matches_member_name_and_class_signature_case_insensitively() {
            CompiledMethodInfo matching = aCompiledMethodInfo("com.observe.Calculator", "calculate");
            CompiledMethodInfo other = aCompiledMethodInfo("com.observe.Thing", "doThing");
            saveAll(List.of(matching, other));

            assertThat(compiledMethodRepository.findMethodOptions(
                sessionId.toString(), "CALC", PageRequest.of(10, 0)))
                .extracting(CompiledMethodInfo::getMethodId)
                .containsExactly(matching.getMethodId());
            assertThat(compiledMethodRepository.findMethodOptions(
                sessionId.toString(), "DOthing", PageRequest.of(10, 0)))
                .extracting(CompiledMethodInfo::getMethodId)
                .containsExactly(other.getMethodId());
        }

        @Test
        void blank_search_is_ignored() {
            saveAll(List.of(aCompiledMethodInfo()));

            assertThat(compiledMethodRepository.findMethodOptions(
                sessionId.toString(), "   ", PageRequest.of(10, 0))).hasSize(1);
        }

        @Test
        void treats_percent_and_underscore_in_search_as_literal_characters() {
            CompiledMethodInfo literalMatch = aCompiledMethodInfo("com.ob_erve.Example", "run");
            CompiledMethodInfo wildcardVictim = aCompiledMethodInfo("com.observe.Example", "run");
            saveAll(List.of(literalMatch, wildcardVictim));

            assertThat(compiledMethodRepository.findMethodOptions(
                sessionId.toString(), "ob_erve", PageRequest.of(10, 0)))
                .extracting(CompiledMethodInfo::getMethodId)
                .containsExactly(literalMatch.getMethodId());
            assertThat(compiledMethodRepository.findMethodOptions(
                sessionId.toString(), "%", PageRequest.of(10, 0))).isEmpty();
        }
    }

    @Nested
    class FindCompilationEntries {

        @Test
        void forEachCompilationEntry_feeds_entries_of_all_session_methods() {
            CompiledMethodInfo first = aCompiledMethodInfo("Lcom/observe/One;", "first");
            first.addCompilation(entry("1", true));
            first.addCompilation(entry("2", false));
            CompiledMethodInfo second = aCompiledMethodInfo("Lcom/observe/Two;", "second");
            second.addCompilation(entry("3", true));
            saveAll(List.of(first, second));

            UUID otherSessionId = createWorkspaceAndSession();
            CompiledMethodInfo foreign = aCompiledMethodInfo("Lcom/observe/Foreign;", "foreign");
            foreign.addCompilation(entry("9", true));
            saveAll(otherSessionId, List.of(foreign));

            assertThat(collectEntries(sessionId))
                .extracting(CompilationEntry::getCompileId)
                .containsExactlyInAnyOrder("1", "2", "3");
        }

        @Test
        void forEachCompilationEntry_feeds_nothing_for_a_session_without_methods() {
            assertThat(collectEntries(UUID.randomUUID())).isEmpty();
        }

        @Test
        void forEachCompilationEntry_throws_when_session_id_or_consumer_is_null() {
            assertThatThrownBy(() -> compiledMethodRepository.forEachCompilationEntry(null, entry -> {
            })).hasMessageContaining("sessionId");
            assertThatThrownBy(() -> compiledMethodRepository.forEachCompilationEntry(sessionId, null))
                .hasMessageContaining("consumer");
        }

        @Test
        void forEachLastEmittedCompilation_feeds_last_emitted_entry_per_method() {
            CompiledMethodInfo emittedThenFailed = aCompiledMethodInfo("Lcom/observe/One;", "one");
            emittedThenFailed.addCompilation(entry("1", true));
            emittedThenFailed.addCompilation(entry("2", false));

            CompiledMethodInfo failedOnly = aCompiledMethodInfo("Lcom/observe/Two;", "two");
            failedOnly.addCompilation(entry("3", false));

            CompiledMethodInfo emittedTwice = aCompiledMethodInfo("Lcom/observe/Three;", "three");
            emittedTwice.addCompilation(entry("4", true));
            emittedTwice.addCompilation(entry("5", true));

            saveAll(List.of(emittedThenFailed, failedOnly, emittedTwice));

            UUID otherSessionId = createWorkspaceAndSession();
            CompiledMethodInfo foreign = aCompiledMethodInfo("Lcom/observe/Foreign;", "foreign");
            foreign.addCompilation(entry("9", true));
            saveAll(otherSessionId, List.of(foreign));

            assertThat(collectLastEmitted(sessionId))
                .extracting(CompilationEntry::getCompileId)
                .containsExactlyInAnyOrder("1", "5");
        }

        @Test
        void forEachLastEmittedCompilation_throws_when_session_id_or_consumer_is_null() {
            assertThatThrownBy(() -> compiledMethodRepository.forEachLastEmittedCompilation(null, entry -> {
            })).hasMessageContaining("sessionId");
            assertThatThrownBy(() -> compiledMethodRepository.forEachLastEmittedCompilation(sessionId, null))
                .hasMessageContaining("consumer");
        }

        private List<CompilationEntry> collectEntries(UUID sessionId) {
            List<CompilationEntry> entries = new ArrayList<>();
            compiledMethodRepository.forEachCompilationEntry(sessionId, entries::add);
            return entries;
        }

        private List<CompilationEntry> collectLastEmitted(UUID sessionId) {
            List<CompilationEntry> entries = new ArrayList<>();
            compiledMethodRepository.forEachLastEmittedCompilation(sessionId, entries::add);
            return entries;
        }

        private CompilationEntry entry(String compileId, boolean emitted) {
            CompilationEntry.CompilationEntryBuilder builder = CompilationEntry.builder()
                .compileId(compileId)
                .task(CompilationEntry.TaskInfo.builder().stampMillis(1.0).build());

            if (emitted) {
                builder.nmethod(CompilationEntry.NmethodInfo.builder()
                    .stampMillis(1.1)
                    .attributes(Map.of("bytes", "60"))
                    .build());
            }
            return builder.build();
        }
    }
}
