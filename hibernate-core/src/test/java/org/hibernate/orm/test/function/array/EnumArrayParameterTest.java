package org.hibernate.orm.test.function.array;

import org.hibernate.testing.jdbc.SharedDriverManagerTypeCacheClearingIntegrator;
import org.hibernate.testing.orm.junit.BootstrapServiceRegistry;
import org.hibernate.testing.orm.junit.DialectFeatureChecks;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.RequiresDialectFeature;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DomainModel(annotatedClasses = EnumArrayParameterTest.EnumEntity.class)
@SessionFactory
@RequiresDialectFeature(feature = DialectFeatureChecks.SupportsStructuralArrays.class)
@RequiresDialectFeature(feature = DialectFeatureChecks.SupportsArrayContains.class)
@BootstrapServiceRegistry(integrators = SharedDriverManagerTypeCacheClearingIntegrator.class)
class EnumArrayParameterTest {
	@BeforeEach
	void prepareData(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final EnumEntity entity = new EnumEntity();
			entity.id = 1L;
			entity.stringValue = Status.A;
			entity.ordinalValue = Status.A;
			session.persist( entity );
		} );
	}

	@AfterEach
	void cleanUp(SessionFactoryScope scope) {
		scope.getSessionFactory().getSchemaManager().truncate();
	}

	@Test
	void stringEnumArrayParameter(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var query = session.createSelectionQuery(
					"select array_contains(:p, e.stringValue) from EnumEntity e", Boolean.class );
			assertEquals( true, query.setParameter( "p", new Status[] { Status.A, Status.B } ).getSingleResult() );
			assertEquals( false, query.setParameter( "p", new Status[] { Status.B, Status.C } ).getSingleResult() );
		} );
	}

	@Test
	void ordinalEnumArrayParameter(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var query = session.createSelectionQuery(
					"select array_contains(:p, e.ordinalValue) from EnumEntity e", Boolean.class );
			assertEquals( true, query.setParameter( "p", new Status[] { Status.A, Status.B } ).getSingleResult() );
			assertEquals( false, query.setParameter( "p", new Status[] { Status.B, Status.C } ).getSingleResult() );
		} );
	}

	@Entity(name = "EnumEntity")
	static class EnumEntity {
		@Id
		Long id;

		@Enumerated(EnumType.STRING)
		Status stringValue;

		@Enumerated(EnumType.ORDINAL)
		Status ordinalValue;
	}

	enum Status {
		A, B, C
	}
}
