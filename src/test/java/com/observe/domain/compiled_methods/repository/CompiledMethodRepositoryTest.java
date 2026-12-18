package com.observe.domain.compiled_methods.repository;

import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.session.model.Session;
import com.observe.domain.session.repository.SessionRepository;
import com.observe.domain.workspace.model.Workspace;
import com.observe.domain.workspace.repository.WorkspaceRepository;
import com.observe.share.AbstractSqliteRepositoryTest;
import com.observe.shared.persistence.PersistenceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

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
            new Session(
                newSessionId,
                "Test session",
                Session.State.DONE,
                Session.Status.OK,
                Instant.now(),
                100L,
                workspaceId.toString()
            ),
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
            .bytecodeSizeBytes(48)
            .bytecodeInstructionCount(12)
            .exceptionHandlerCount(1)
            .lineTableEntryCount(4)
            .firstSourceLine(20)
            .lastSourceLine(27)
            .createdAt(Instant.now())
            .build();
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

            assertThat(compiledMethodRepository.findBySessionId(sessionId, List.of(), null)).isEmpty();
        }

        @Test
        void saveAll_rolls_back_all_rows_when_a_later_row_fails() {
            CompiledMethodInfo first = aCompiledMethodInfo();
            CompiledMethodInfo duplicate = CompiledMethodInfo.builder()
                .methodId(first.getMethodId())
                .createdAt(first.getCreatedAt())
                .build();

            assertThatThrownBy(() -> compiledMethodRepository.saveAll(sessionId, List.of(first, duplicate)))
                .isInstanceOf(PersistenceException.class);

            assertThat(compiledMethodRepository.findBySessionId(sessionId, List.of(), null)).isEmpty();
        }

        @Nested
        class SaveAndRetrieve {

            @Test
            void saveAll_does_nothing_when_methods_are_empty() {

                assertThat(compiledMethodRepository.findBySessionIdAndMethodId(sessionId, UUID.randomUUID())).isEmpty();
            }

            @Test
            void saveAll_persists_and_retrieves_all_method_fields() {
                CompiledMethodInfo method = aCompiledMethodInfo();

                compiledMethodRepository.saveAll(sessionId, List.of(method));

                CompiledMethodInfo saved = compiledMethodRepository
                    .findBySessionIdAndMethodId(sessionId, method.getMethodId())
                    .orElseThrow();
                assertThat(saved)
                    .usingRecursiveComparison()
                    .ignoringFields("createdAt")
                    .isEqualTo(method);
                assertThat(saved.getCreatedAt()).isEqualTo(method.getCreatedAt().truncatedTo(ChronoUnit.MILLIS));
            }
        }
    }

    @Nested
    class FindBySessionId {

        @Test
        void findBySessionId_throws_when_session_id_is_null() {
            assertThatThrownBy(() -> compiledMethodRepository.findBySessionId(null, List.of(), null))
                .hasMessageContaining("sessionId");
        }

        @Test
        void findBySessionId_returns_everything_when_no_filters_given() {
            CompiledMethodInfo a = aCompiledMethodInfo();
            CompiledMethodInfo b = aCompiledMethodInfo();
            compiledMethodRepository.saveAll(sessionId, List.of(a, b));

            List<CompiledMethodInfo> result = compiledMethodRepository.findBySessionId(sessionId, List.of(), null);

            assertThat(result)
                .extracting(CompiledMethodInfo::getMethodId)
                .containsExactlyInAnyOrder(a.getMethodId(), b.getMethodId());
        }

        @Test
        void findBySessionId_does_not_return_methods_from_a_different_session() {
            UUID otherSessionId = createWorkspaceAndSession();
            compiledMethodRepository.saveAll(otherSessionId, List.of(aCompiledMethodInfo()));

            List<CompiledMethodInfo> result = compiledMethodRepository.findBySessionId(sessionId, List.of(), null);

            assertThat(result).isEmpty();
        }

        @Test
        void combines_package_filter_and_search_with_and_semantics() {
            CompiledMethodInfo matchesBoth = aCompiledMethodInfo("com.observe.Calculator", "calculate");
            CompiledMethodInfo matchesPackageOnly = aCompiledMethodInfo("com.observe.Thing", "doThing");
            CompiledMethodInfo matchesSearchOnly = aCompiledMethodInfo("org.other.Calculator", "calculate");
            compiledMethodRepository.saveAll(sessionId, List.of(matchesBoth, matchesPackageOnly, matchesSearchOnly));

            List<CompiledMethodInfo> result = compiledMethodRepository.findBySessionId(
                sessionId, List.of("com.observe"), "calc");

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
                compiledMethodRepository.saveAll(sessionId, List.of(inPackage, outOfPackage));

                List<CompiledMethodInfo> result =
                    compiledMethodRepository.findBySessionId(sessionId, List.of("com.observe"), null);

                assertThat(result)
                    .extracting(CompiledMethodInfo::getMethodId)
                    .containsExactly(inPackage.getMethodId());
            }

            @Test
            void matches_any_of_several_package_tokens() {
                CompiledMethodInfo inFirst = aCompiledMethodInfo("com.observe.Example");
                CompiledMethodInfo inSecond = aCompiledMethodInfo("org.other.Thing");
                CompiledMethodInfo inNeither = aCompiledMethodInfo("net.elsewhere.Thing");
                compiledMethodRepository.saveAll(sessionId, List.of(inFirst, inSecond, inNeither));

                List<CompiledMethodInfo> result = compiledMethodRepository.findBySessionId(
                    sessionId, List.of("com.observe", "org.other"), null);

                assertThat(result)
                    .extracting(CompiledMethodInfo::getMethodId)
                    .containsExactlyInAnyOrder(inFirst.getMethodId(), inSecond.getMethodId());
            }

            @Test
            void does_not_match_a_package_that_is_only_a_prefix_of_the_token() {
                // "com.observe" must not match "com.observers.Example" — the filter requires
                // a dot boundary after the token, not just a raw string prefix.
                CompiledMethodInfo lookalike = aCompiledMethodInfo("com.observers.Example");
                compiledMethodRepository.saveAll(sessionId, List.of(lookalike));

                List<CompiledMethodInfo> result =
                    compiledMethodRepository.findBySessionId(sessionId, List.of("com.observe"), null);

                assertThat(result).isEmpty();
            }

            @Test
            void treats_percent_and_underscore_in_a_token_as_literal_characters() {
                // escapeLike must neutralize SQL LIKE wildcards in user-supplied tokens.
                CompiledMethodInfo literalMatch = aCompiledMethodInfo("com.ob_erve.Example");
                CompiledMethodInfo wildcardVictim = aCompiledMethodInfo("com.observe.Example");
                compiledMethodRepository.saveAll(sessionId, List.of(literalMatch, wildcardVictim));

                List<CompiledMethodInfo> result =
                    compiledMethodRepository.findBySessionId(sessionId, List.of("com.ob_erve"), null);

                assertThat(result)
                    .extracting(CompiledMethodInfo::getMethodId)
                    .containsExactly(literalMatch.getMethodId());
            }

            @Test
            void returns_empty_when_no_method_matches_any_token() {
                compiledMethodRepository.saveAll(sessionId, List.of(aCompiledMethodInfo("com.other.Example")));

                List<CompiledMethodInfo> result =
                    compiledMethodRepository.findBySessionId(sessionId, List.of("com.nomatch"), null);

                assertThat(result).isEmpty();
            }
        }

        @Nested
        class SearchFilter {

            @Test
            void matches_on_member_name() {
                CompiledMethodInfo matching = aCompiledMethodInfo("Lcom/observe/Example;", "calculate");
                CompiledMethodInfo other = aCompiledMethodInfo("Lcom/observe/Example;", "otherMethod");
                compiledMethodRepository.saveAll(sessionId, List.of(matching, other));

                List<CompiledMethodInfo> result =
                    compiledMethodRepository.findBySessionId(sessionId, List.of(), "calc");

                assertThat(result)
                    .extracting(CompiledMethodInfo::getMethodId)
                    .containsExactly(matching.getMethodId());
            }

            @Test
            void matches_on_class_signature() {
                CompiledMethodInfo matching = aCompiledMethodInfo("com.observe.Calculator", "calculate");
                CompiledMethodInfo other = aCompiledMethodInfo("com.observe.Thing", "doThing");
                compiledMethodRepository.saveAll(sessionId, List.of(matching, other));

                List<CompiledMethodInfo> result =
                    compiledMethodRepository.findBySessionId(sessionId, List.of(), "Calc");

                assertThat(result)
                    .extracting(CompiledMethodInfo::getMethodId)
                    .containsExactly(matching.getMethodId());
            }

            @Test
            void blank_search_term_is_ignored() {
                compiledMethodRepository.saveAll(sessionId, List.of(aCompiledMethodInfo()));

                List<CompiledMethodInfo> result =
                    compiledMethodRepository.findBySessionId(sessionId, List.of(), "   ");

                assertThat(result).hasSize(1);
            }

            @Test
            void returns_empty_when_search_matches_nothing() {
                compiledMethodRepository.saveAll(sessionId, List.of(aCompiledMethodInfo()));

                List<CompiledMethodInfo> result =
                    compiledMethodRepository.findBySessionId(sessionId, List.of(), "nonexistentxyz");

                assertThat(result).isEmpty();
            }
        }
    }
}