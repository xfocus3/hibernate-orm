package org.hibernate.orm.test.inheritance.repeatedtable;

import org.hibernate.annotations.SQLRestriction;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Table;

import static org.assertj.core.api.Assertions.assertThat;

@DomainModel(annotatedClasses = {
		RepeatedTableCountTest.Root.class,
		RepeatedTableCountTest.First.class,
		RepeatedTableCountTest.Second.class,
		RepeatedTableCountTest.Other.class
})
@SessionFactory
class RepeatedTableCountTest {
	@BeforeEach
	void setUp(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			session.createNativeMutationQuery( "delete from shared_count_sub where id in (1, 2, 3, 4, 5)" ).executeUpdate();
			session.createNativeMutationQuery( "delete from shared_count_other where id in (1, 2, 3, 4, 5)" ).executeUpdate();
			session.createNativeMutationQuery( "delete from shared_count_root where id in (1, 2, 3, 4, 5)" ).executeUpdate();
			session.persist( new First( 1, "match-one", 0 ) );
			session.persist( new First( 2, "other", 0 ) );
			session.persist( new Second( 3, "match-two", 0 ) );
			session.persist( new First( 4, "match-hidden", 1 ) );
			session.persist( new Other( 5, "match-three", 0 ) );
		} );
	}

	@Test
	void testCountFirst(SessionFactoryScope scope) {
		scope.inTransaction( session -> assertThat( session.createQuery(
				"select count(f) from CountFirst f where f.baseName like :pattern", Long.class )
				.setParameter( "pattern", "match%" ).getSingleResult() ).isEqualTo( 1L ) );
	}

	@Test
	void testCountSecond(SessionFactoryScope scope) {
		scope.inTransaction( session -> assertThat( session.createQuery(
				"select count(s) from CountSecond s where s.baseName like :pattern", Long.class )
				.setParameter( "pattern", "match%" ).getSingleResult() ).isEqualTo( 1L ) );
	}

	@Test
	void testCountIdentifier(SessionFactoryScope scope) {
		scope.inTransaction( session -> assertThat( session.createQuery(
				"select count(f.id) from CountFirst f where f.baseName like :pattern", Long.class )
				.setParameter( "pattern", "match%" ).getSingleResult() ).isEqualTo( 1L ) );
	}

	@Test
	void testCountDistinctEntity(SessionFactoryScope scope) {
		scope.inTransaction( session -> assertThat( session.createQuery(
				"select count(distinct f) from CountFirst f where f.baseName like :pattern", Long.class )
				.setParameter( "pattern", "match%" ).getSingleResult() ).isEqualTo( 1L ) );
	}

	@Test
	void testCountStarAndSelection(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			assertThat( session.createQuery( "select count(*) from CountFirst f where f.baseName like :pattern", Long.class )
					.setParameter( "pattern", "match%" ).getSingleResult() ).isEqualTo( 1L );
			assertThat( session.createQuery( "from CountFirst f where f.baseName like :pattern", First.class )
					.setParameter( "pattern", "match%" ).getResultList() )
					.extracting( entity -> entity.id ).containsExactly( 1 );
		} );
	}

	@Test
	void testDistinctTableSibling(SessionFactoryScope scope) {
		scope.inTransaction( session -> assertThat( session.createQuery(
				"select count(o) from CountOther o where o.baseName like :pattern", Long.class )
				.setParameter( "pattern", "match%" ).getSingleResult() ).isEqualTo( 1L ) );
	}

	@MappedSuperclass
	static class Base {
		@Id
		Integer id;
		@Column(name = "base_name")
		String baseName;
	}

	@Entity(name = "CountRoot")
	@Table(name = "shared_count_root")
	@Inheritance(strategy = InheritanceType.JOINED)
	@DiscriminatorColumn(name = "subtype_code")
	@SQLRestriction("inactive_flag = 0")
	static class Root extends Base {
		@Column(name = "inactive_flag")
		int inactiveFlag;

		Root() {
		}

		Root(int id, String baseName, int inactiveFlag) {
			this.id = id;
			this.baseName = baseName;
			this.inactiveFlag = inactiveFlag;
		}
	}

	@Entity(name = "CountFirst")
	@Table(name = "shared_count_sub")
	@DiscriminatorValue("FIRST")
	static class First extends Root {
		First() {
		}

		First(int id, String baseName, int inactiveFlag) {
			super( id, baseName, inactiveFlag );
		}
	}

	@Entity(name = "CountSecond")
	@Table(name = "shared_count_sub")
	@DiscriminatorValue("SECOND")
	static class Second extends Root {
		Second() {
		}

		Second(int id, String baseName, int inactiveFlag) {
			super( id, baseName, inactiveFlag );
		}
	}

	@Entity(name = "CountOther")
	@Table(name = "shared_count_other")
	@DiscriminatorValue("OTHER")
	static class Other extends Root {
		Other() {
		}

		Other(int id, String baseName, int inactiveFlag) {
			super( id, baseName, inactiveFlag );
		}
	}
}
