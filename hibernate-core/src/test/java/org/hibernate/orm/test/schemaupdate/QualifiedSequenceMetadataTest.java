package org.hibernate.orm.test.schemaupdate;

import java.util.List;

import org.hibernate.boot.model.naming.Identifier;
import org.hibernate.boot.model.relational.QualifiedSequenceName;
import org.hibernate.boot.model.relational.internal.SqlStringGenerationContextImpl;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.dialect.H2Dialect;
import org.hibernate.engine.config.spi.ConfigurationService;
import org.hibernate.engine.jdbc.env.spi.JdbcEnvironment;
import org.hibernate.testing.orm.junit.BaseUnitTest;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.RequiresDialect;
import org.hibernate.tool.schema.extract.spi.DatabaseInformation;
import org.hibernate.tool.schema.extract.spi.SequenceInformation;
import org.hibernate.tool.schema.extract.spi.SequenceInformationExtractor;
import org.hibernate.tool.schema.extract.spi.SequenceInformationExtractors;
import org.hibernate.tool.schema.internal.Helper;
import org.hibernate.tool.schema.internal.HibernateSchemaManagementTool;
import org.hibernate.tool.schema.spi.SchemaManagementTool;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@BaseUnitTest
@JiraKey("HHH-14088")
class QualifiedSequenceMetadataTest {
	@Test
	@RequiresDialect(H2Dialect.class)
	void sameSequenceNameInDifferentSchemas() throws Exception {
		try ( var registry = new StandardServiceRegistryBuilder()
				.applySetting( AvailableSettings.DIALECT, H2Dialect.class )
				.applySetting( AvailableSettings.JAKARTA_JDBC_DRIVER, "org.h2.Driver" )
				.applySetting( AvailableSettings.JAKARTA_JDBC_URL, "jdbc:h2:mem:hhh14088" )
				.applySetting( AvailableSettings.JAKARTA_JDBC_USER, "sa" )
				.applySetting( AvailableSettings.JAKARTA_JDBC_PASSWORD, "" )
				.build() ) {
			final var environment = registry.requireService( JdbcEnvironment.class );
			final var tool = (HibernateSchemaManagementTool) registry.requireService( SchemaManagementTool.class );
			final var settings = registry.requireService( ConfigurationService.class ).getSettings();
			try ( var isolator = tool.getDdlTransactionIsolator( tool.resolveJdbcContext( settings ) ) ) {
				final var connection = isolator.getIsolatedConnection();
				try ( var statement = connection.createStatement() ) {
					statement.execute( "create schema HHH14088_A" );
					statement.execute( "create schema HHH14088_B" );
					statement.execute( "create sequence HHH14088_A.SHARED_SEQ increment by 2" );
					statement.execute( "create sequence HHH14088_B.SHARED_SEQ increment by 7" );
					statement.execute( "create sequence PUBLIC.CURRENT_SEQ increment by 11" );
				}
				final var context = SqlStringGenerationContextImpl.forTests( environment, connection.getCatalog(), "HHH14088_A" );
				final var database = Helper.buildDatabaseInformation( isolator, context, tool );
				try {
					final var catalog = Identifier.toIdentifier( connection.getCatalog() );
					assertIncrement( database, catalog, Identifier.toIdentifier( "HHH14088_A" ), 2 );
					assertIncrement( database, catalog, Identifier.toIdentifier( "HHH14088_B" ), 7 );
					assertIncrement( database, null, Identifier.toIdentifier( "HHH14088_B" ), 7 );
					assertIncrement( database, null, null, 2 );
					assertThat( database.getSequenceInformation( new QualifiedSequenceName(
							catalog, Identifier.toIdentifier( "HHH14088_MISSING" ), Identifier.toIdentifier( "SHARED_SEQ" )
					) ) ).isNull();
				}
				finally {
					database.cleanup();
				}
				final var defaultContext = SqlStringGenerationContextImpl.forTests( environment, null, null );
				final var currentDatabase = Helper.buildDatabaseInformation( isolator, defaultContext, tool );
				try {
					assertIncrement( currentDatabase, null, null, "CURRENT_SEQ", 11 );
				}
				finally {
					currentDatabase.cleanup();
				}
			}
		}
	}

	@Test
	void incompleteMetadataQualifiers() throws Exception {
		try ( var registry = new StandardServiceRegistryBuilder()
				.applySetting( AvailableSettings.DIALECT, MixedQualifierDialect.class )
				.applySetting( AvailableSettings.JAKARTA_JDBC_DRIVER, "org.h2.Driver" )
				.applySetting( AvailableSettings.JAKARTA_JDBC_URL, "jdbc:h2:mem:hhh14088_partial" )
				.applySetting( AvailableSettings.JAKARTA_JDBC_USER, "sa" )
				.applySetting( AvailableSettings.JAKARTA_JDBC_PASSWORD, "" )
				.build() ) {
			final var environment = registry.requireService( JdbcEnvironment.class );
			final var tool = (HibernateSchemaManagementTool) registry.requireService( SchemaManagementTool.class );
			final var settings = registry.requireService( ConfigurationService.class ).getSettings();
			try ( var isolator = tool.getDdlTransactionIsolator( tool.resolveJdbcContext( settings ) ) ) {
				final var context = SqlStringGenerationContextImpl.forTests( environment, "TEST_CATALOG", "A" );
				final var database = Helper.buildDatabaseInformation( isolator, context, tool );
				try {
					final var catalog = Identifier.toIdentifier( "TEST_CATALOG" );
					final var schemaA = Identifier.toIdentifier( "A" );
					final var schemaB = Identifier.toIdentifier( "B" );
					assertIncrement( database, catalog, schemaA, 2 );
					assertIncrement( database, catalog, schemaB, 7 );
					assertIncrement( database, catalog, schemaA, "CATALOG_ONLY", 4 );
					assertIncrement( database, catalog, schemaA, "LEGACY", 5 );
					assertThat( database.getSequenceInformation( new QualifiedSequenceName(
							catalog, schemaA, Identifier.toIdentifier( "AMBIGUOUS" )
					) ) ).isNull();
					assertThat( database.getSequenceInformation( new QualifiedSequenceName(
							catalog, Identifier.toIdentifier( "C" ), Identifier.toIdentifier( "SHARED_SEQ" )
					) ) ).isNull();
				}
				finally {
					database.cleanup();
				}
			}
		}
	}

	public static class MixedQualifierDialect extends H2Dialect {
		@Override
		public SequenceInformationExtractor getSequenceInformationExtractor() {
			return context -> List.of(
					sequence( "TEST_CATALOG", "A", "SHARED_SEQ", 2 ),
					sequence( null, "A", "SHARED_SEQ", 3 ),
					sequence( null, "B", "SHARED_SEQ", 7 ),
					sequence( "TEST_CATALOG", null, "CATALOG_ONLY", 4 ),
					sequence( null, "A", "AMBIGUOUS", 8 ),
					sequence( "TEST_CATALOG", null, "AMBIGUOUS", 9 ),
					sequence( null, null, "AMBIGUOUS", 10 ),
					sequence( null, null, "LEGACY", 5 )
			);
		}
	}

	private static SequenceInformation sequence(String catalog, String schema, String name, long increment) {
		return SequenceInformationExtractors.information(
				new QualifiedSequenceName(
						Identifier.toIdentifier( catalog ), Identifier.toIdentifier( schema ), Identifier.toIdentifier( name )
				),
				1L, 1L, 1000L, increment
		);
	}

	private static void assertIncrement(DatabaseInformation database, Identifier catalog, Identifier schema, long increment) {
		assertIncrement( database, catalog, schema, "SHARED_SEQ", increment );
	}

	private static void assertIncrement(
			DatabaseInformation database, Identifier catalog, Identifier schema, String sequence, long increment) {
		final var info = database.getSequenceInformation( new QualifiedSequenceName(
				catalog, schema, Identifier.toIdentifier( sequence )
		) );
		assertThat( info ).isNotNull();
		assertThat( info.getIncrementValue().longValue() ).isEqualTo( increment );
	}
}
