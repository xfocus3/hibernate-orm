package org.hibernate.orm.test.mapping;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

import org.hibernate.Hibernate;
import org.hibernate.HibernateException;
import org.hibernate.collection.spi.PersistentCollection;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DomainModel(annotatedClasses = { ConflictingListPositionTest.Owner.class, ConflictingListPositionTest.Child.class })
@SessionFactory
@JiraKey("HHH-14114")
class ConflictingListPositionTest {
	@BeforeEach
	void prepare(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var valid = new Owner( 1 );
			valid.tags.addAll( List.of( "tag-a", "tag-b" ) );
			session.persist( valid );
			final var invalid = new Owner( 2 );
			invalid.tags.addAll( List.of( "tag-a", "tag-b" ) );
			session.persist( invalid );
			session.flush();
			session.createNativeMutationQuery( "insert into order_test_child (id, owner_id, list_pos) values (11, 1, 0)" ).executeUpdate();
			session.createNativeMutationQuery( "insert into order_test_child (id, owner_id, list_pos) values (12, 1, 1)" ).executeUpdate();
			session.createNativeMutationQuery( "insert into order_test_child (id, owner_id, list_pos) values (21, 2, 0)" ).executeUpdate();
			session.createNativeMutationQuery( "insert into order_test_child (id, owner_id, list_pos) values (22, 2, 0)" ).executeUpdate();
		} );
	}

	@AfterEach
	void cleanup(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			session.createNativeMutationQuery( "delete from order_test_child where owner_id in (1, 2)" ).executeUpdate();
			session.createNativeMutationQuery( "delete from order_test_tags where owner_id in (1, 2)" ).executeUpdate();
			session.createNativeMutationQuery( "delete from order_test_owner where id in (1, 2)" ).executeUpdate();
		} );
	}

	@Test
	void validOrder(SessionFactoryScope scope) {
		scope.inTransaction( session -> assertThat( session.find( Owner.class, 1 ).children )
				.extracting( child -> child.id ).containsExactly( 11, 12 ) );
	}

	@Test
	void repeatedJoinRowsAreNotConflictingPositions(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var owner = session.createSelectionQuery(
					"select o from OrderTestOwner o left join fetch o.children left join fetch o.tags where o.id = 1",
					Owner.class
			).getSingleResult();
			assertThat( owner.tags ).containsExactlyInAnyOrder( "tag-a", "tag-b" );
			assertThat( owner.children ).extracting( child -> child.id ).containsExactly( 11, 12 );
		} );
	}

	@Test
	void conflictingIdentifiersAreNotHiddenByDomainEquality(SessionFactoryScope scope) {
		assertThatThrownBy( () -> scope.inTransaction( session -> {
			final var first = session.find( Child.class, 21 );
			final var second = session.find( Child.class, 22 );
			assertThat( first ).isEqualTo( second );
			assertThat( first.id ).isNotEqualTo( second.id );
			final var owner = Hibernate.unproxy( session.find( Owner.class, 2 ), Owner.class );
			assertThat( owner.children ).isInstanceOf( PersistentCollection.class );
			assertThat( Hibernate.isInitialized( owner.children ) ).isFalse();
			owner.children.size();
		} ) ).isInstanceOf( HibernateException.class ).hasMessageContaining( "list index" );
	}

	@Test
	void conflictingPositionOnLazyLoad(SessionFactoryScope scope) {
		assertThatThrownBy( () -> scope.inTransaction( session -> {
			final var owner = session.find( Owner.class, 2 );
			assertThat( owner.children ).isNotNull();
			owner.children.size();
		} ) ).isInstanceOf( HibernateException.class ).hasMessageContaining( "list index" );
	}

	@Test
	void conflictingPositionOnJoinFetch(SessionFactoryScope scope) {
		assertThatThrownBy( () -> scope.inTransaction( session -> {
			session.createSelectionQuery(
					"select o from OrderTestOwner o left join fetch o.children left join fetch o.tags where o.id = 2",
					Owner.class
			).getSingleResult();
		} ) ).isInstanceOf( HibernateException.class ).hasMessageContaining( "list index" );
	}

	@Entity(name = "OrderTestOwner")
	@Table(name = "order_test_owner")
	static class Owner {
		@Id
		Integer id;
		@OneToMany(mappedBy = "owner")
		@OrderColumn(name = "list_pos")
		List<Child> children = new ArrayList<>();
		@ElementCollection
		@CollectionTable(name = "order_test_tags", joinColumns = @JoinColumn(name = "owner_id"))
		@Column(name = "tag_value")
		Set<String> tags = new HashSet<>();

		Owner() {
		}

		Owner(Integer id) {
			this.id = id;
		}
	}

	@Entity(name = "OrderTestChild")
	@Table(name = "order_test_child")
	static class Child {
		@Id
		Integer id;
		@ManyToOne(fetch = FetchType.LAZY)
		@JoinColumn(name = "owner_id")
		Owner owner;

		// Different database rows may compare equal according to application semantics.
		@Override
		public boolean equals(Object other) {
			return other instanceof Child;
		}

		@Override
		public int hashCode() {
			return 1;
		}
	}
}
