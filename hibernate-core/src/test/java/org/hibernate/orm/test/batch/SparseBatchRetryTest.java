package org.hibernate.orm.test.batch;

import java.sql.BatchUpdateException;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.function.BiConsumer;

import org.hibernate.engine.jdbc.JdbcLogging;
import org.hibernate.engine.jdbc.batch.internal.BatchImpl;
import org.hibernate.engine.jdbc.batch.spi.BatchKey;
import org.hibernate.engine.jdbc.mutation.JdbcValueBindings;
import org.hibernate.engine.jdbc.mutation.group.PreparedStatementDetails;
import org.hibernate.engine.jdbc.mutation.group.PreparedStatementGroup;
import org.hibernate.engine.jdbc.spi.JdbcCoordinator;
import org.hibernate.jdbc.Expectation;
import org.hibernate.sql.spi.mutation.TableMapping;

import org.hibernate.testing.logger.LogInspectionHelper;
import org.hibernate.testing.logger.TriggerOnPrefixLogListener;
import org.hibernate.testing.orm.junit.JiraKey;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@JiraKey( "HHH-19051" )
class SparseBatchRetryTest {
	private PreparedStatement rootStatement;
	private PreparedStatement leafStatement;
	private PreparedStatementDetails root;
	private PreparedStatementDetails leaf;
	private BatchImpl batch;
	private TriggerOnPrefixLogListener warning;

	@BeforeEach
	void setUp() {
		rootStatement = mock( PreparedStatement.class );
		leafStatement = mock( PreparedStatement.class );
		root = statementDetails( "root", rootStatement );
		leaf = statementDetails( "leaf", leafStatement );
		final var group = mock( PreparedStatementGroup.class );
		when( group.canRetry() ).thenReturn( true );
		when( group.getNumberOfStatements() ).thenReturn( 2 );
		doAnswer( invocation -> {
			final BiConsumer<String, PreparedStatementDetails> action = invocation.getArgument( 0 );
			action.accept( "root", root );
			action.accept( "leaf", leaf );
			return null;
		} ).when( group ).forEachStatement( any() );
		final var key = mock( BatchKey.class );
		when( key.toLoggableString() ).thenReturn( "sparse" );
		batch = new BatchImpl( key, group, 3, mock( JdbcCoordinator.class, RETURNS_DEEP_STUBS ) );
		warning = new TriggerOnPrefixLogListener( "HHH100001" );
		LogInspectionHelper.registerListener( warning, JdbcLogging.JDBC_LOGGER );
	}

	@AfterEach
	void tearDown() {
		LogInspectionHelper.clearAllListeners( JdbcLogging.JDBC_LOGGER );
	}

	@Test
	void retryUsesOnlyBindingsEnrolledInTheFailingStatement() throws SQLException {
		final var rootBinding = mock( JdbcValueBindings.class );
		final var leafBinding = mock( JdbcValueBindings.class );
		when( rootStatement.executeBatch() ).thenReturn( new int[] {1} );
		when( leafStatement.executeBatch() )
				.thenThrow( new BatchUpdateException( new int[] {Statement.EXECUTE_FAILED} ) )
				.thenReturn( new int[] {1} );

		batch.addToBatch( rootBinding, table -> table == root.getMutatingTableDetails() );
		batch.addToBatch( leafBinding, table -> table == leaf.getMutatingTableDetails() );
		batch.execute();

		verify( rootBinding ).beforeStatement( root );
		verify( rootBinding, never() ).beforeStatement( leaf );
		verify( leafBinding, times( 2 ) ).beforeStatement( leaf );
		verify( leafBinding, never() ).beforeStatement( root );
		verify( leafStatement, times( 2 ) ).executeBatch();
		verify( leaf.getExpectation() ).verifyOutcome( 1, leafStatement, 0, "leaf" );
		assertThat( warning.wasTriggered() ).isFalse();
	}

	@Test
	void genuineDriverCountMismatchStillWarns() throws SQLException {
		when( rootStatement.executeBatch() ).thenReturn( new int[] {1} );
		when( leafStatement.executeBatch() ).thenReturn( new int[0] );
		batch.addToBatch( mock( JdbcValueBindings.class ), table -> table == root.getMutatingTableDetails() );
		batch.addToBatch( mock( JdbcValueBindings.class ), table -> table == leaf.getMutatingTableDetails() );
		batch.execute();
		assertThat( warning.wasTriggered() ).isTrue();
	}

	private static PreparedStatementDetails statementDetails(String name, PreparedStatement statement) {
		final var table = mock( TableMapping.class );
		when( table.getTableName() ).thenReturn( name );
		when( table.shouldCheckRowCount() ).thenReturn( true );
		final var details = mock( PreparedStatementDetails.class );
		when( details.getMutatingTableDetails() ).thenReturn( table );
		when( details.getSqlString() ).thenReturn( name );
		when( details.getStatement() ).thenReturn( statement );
		when( details.resolveStatement() ).thenReturn( statement );
		final var expectation = mock( Expectation.class );
		when( details.getExpectation() ).thenReturn( expectation );
		return details;
	}
}
