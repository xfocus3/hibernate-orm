package org.hibernate.orm.test.schemaupdate;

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
import org.hibernate.tool.schema.extract.spi.DatabaseInformation;
import org.hibernate.tool.schema.internal.Helper;
import org.hibernate.tool.schema.internal.HibernateSchemaManagementTool;
import org.hibernate.tool.schema.spi.SchemaManagementTool;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@BaseUnitTest
@JiraKey("HHH-14088")
class QualifiedSequenceMetadataTest {
	@Test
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
			}
		}
	}

	private static void assertIncrement(DatabaseInformation database, Identifier catalog, Identifier schema, long increment) {
		final var info = database.getSequenceInformation( new QualifiedSequenceName(
				catalog, schema, Identifier.toIdentifier( "SHARED_SEQ" )
		) );
		assertThat( info ).isNotNull();
		assertThat( info.getIncrementValue().longValue() ).isEqualTo( increment );
	}
}
