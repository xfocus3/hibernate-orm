package org.hibernate.orm.test.query;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DomainModel(annotatedClasses = ScalarQueryResultCoercionTest.Author.class)
@SessionFactory
class ScalarQueryResultCoercionTest {
	@Test
	void countAsInteger(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final Integer count = session.createSelectionQuery(
					"select count(a) from CoercionAuthor a", Integer.class
			).getSingleResult();
			assertEquals( 0, count );
		} );
	}

	@Test
	void countAsLong(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final Long count = session.createSelectionQuery(
					"select count(a) from CoercionAuthor a", Long.class
			).getSingleResult();
			assertEquals( 0L, count );
		} );
	}

	@Entity(name = "CoercionAuthor")
	public static class Author {
		@Id
		Long id;
	}
}
