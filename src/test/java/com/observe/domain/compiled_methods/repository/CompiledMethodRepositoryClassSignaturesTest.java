package com.observe.domain.compiled_methods.repository;

import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.jdbc.RowMapper;
import com.observe.shared.persistence.jdbc.StatementBinder;
import com.observe.shared.transaction.TransactionManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CompiledMethodRepositoryClassSignaturesTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private TransactionManager transactionManager;

    @Test
    @SuppressWarnings("unchecked")
    void queries_non_null_class_signatures_for_session() throws Exception {
        UUID sessionId = UUID.randomUUID();
        CompiledMethodRepository repository = new CompiledMethodRepository(jdbcTemplate, transactionManager);

        ArgumentCaptor<StatementBinder> binder = ArgumentCaptor.forClass(StatementBinder.class);
        ArgumentCaptor<RowMapper<String>> mapper = ArgumentCaptor.forClass(RowMapper.class);
        when(jdbcTemplate.queryForList(
            eq(CompiledMethodSQL.GET_CLASS_SIGNATURES_BY_SESSION),
            binder.capture(),
            mapper.capture()))
            .thenReturn(List.of("com.observe.A", "com.observe.B"));

        List<String> signatures = repository.findClassSignatures(sessionId);

        assertThat(signatures).containsExactly("com.observe.A", "com.observe.B");

        PreparedStatement statement = mock(PreparedStatement.class);
        binder.getValue().bind(statement);
        verify(statement).setString(1, sessionId.toString());

        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("class_signature")).thenReturn("com.observe.A");
        assertThat(mapper.getValue().map(resultSet)).isEqualTo("com.observe.A");
    }

    @Test
    void rejects_null_session_id() {
        CompiledMethodRepository repository = new CompiledMethodRepository(jdbcTemplate, transactionManager);

        assertThatThrownBy(() -> repository.findClassSignatures(null))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("sessionId");
    }
}
