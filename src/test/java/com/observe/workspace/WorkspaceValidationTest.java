package com.observe.workspace;

import com.observe.domain.workspace.validation.WorkspaceValidation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("WorkspaceValidation rules")
class WorkspaceValidationTest {

    @Test
    void test_name_is_trimmed() {
        assertThat(WorkspaceValidation.requireName("  my-workspace  ")).isEqualTo("my-workspace");
    }

    @Test
    void test_name_at_max_length_is_accepted() {
        String name = "n".repeat(WorkspaceValidation.MAX_NAME_LENGTH);
        assertThat(WorkspaceValidation.requireName(name)).isEqualTo(name);
    }

    @Test
    void test_blank_names_are_rejected() {
        assertThatThrownBy(() -> WorkspaceValidation.requireName(null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("'name' is required");
        assertThatThrownBy(() -> WorkspaceValidation.requireName(""))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> WorkspaceValidation.requireName("   "))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void test_overlong_name_is_rejected() {
        assertThatThrownBy(() -> WorkspaceValidation.requireName("n".repeat(WorkspaceValidation.MAX_NAME_LENGTH + 1)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("at most 128 characters");
    }

    @Test
    void test_description_may_be_absent_or_blank() {
        WorkspaceValidation.checkDescription(null);
        WorkspaceValidation.checkDescription("");
        WorkspaceValidation.checkDescription("   ");
    }

    @Test
    void test_description_is_stored_verbatim_within_limit() {
        WorkspaceValidation.checkDescription("  padded but kept  ");
        WorkspaceValidation.checkDescription("d".repeat(WorkspaceValidation.MAX_DESCRIPTION_LENGTH));
    }

    @Test
    void test_overlong_description_is_rejected() {
        assertThatThrownBy(() -> WorkspaceValidation.checkDescription(
            "d".repeat(WorkspaceValidation.MAX_DESCRIPTION_LENGTH + 1)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("at most 1024 characters");
    }
}
