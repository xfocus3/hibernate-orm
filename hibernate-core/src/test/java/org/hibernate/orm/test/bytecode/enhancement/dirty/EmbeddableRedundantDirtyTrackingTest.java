package org.hibernate.orm.test.bytecode.enhancement.dirty;

import java.util.Objects;

import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import org.hibernate.engine.spi.SelfDirtinessTracker;
import org.hibernate.testing.bytecode.enhancement.extension.BytecodeEnhanced;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@BytecodeEnhanced
@DomainModel(annotatedClasses = { EmbeddableRedundantDirtyTrackingTest.Owner.class, EmbeddableRedundantDirtyTrackingTest.Detail.class })
@SessionFactory(generateStatistics = true)
@JiraKey("HHH-19600")
public class EmbeddableRedundantDirtyTrackingTest {
	@BeforeEach
	void prepare(SessionFactoryScope scope) {
		scope.inTransaction( session -> session.persist( new Owner( 1, new Detail( "initial" ) ) ) );
	}

	@AfterEach
	void cleanUp(SessionFactoryScope scope) {
		scope.dropData();
	}

	@Test
	void sameInstance(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var owner = session.find( Owner.class, 1 );
			assertFalse( session.isDirty() );
			final var tracker = (SelfDirtinessTracker) owner;
			assertFalse( tracker.$$_hibernate_hasDirtyAttributes() );
			final var statistics = scope.getSessionFactory().getStatistics();
			statistics.clear();
			owner.setDetail( owner.detail );
			final boolean dirtyAttributes = tracker.$$_hibernate_hasDirtyAttributes();
			assertFalse( session.isDirty() );
			session.flush();
			assertEquals( 0, statistics.getEntityUpdateCount(), "No update for equivalent state" );
			assertFalse( dirtyAttributes, "No redundant enhanced dirty attribute" );
		} );
	}

	@Test
	void equivalentInstance(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var owner = session.find( Owner.class, 1 );
			owner.setDetail( new Detail( "initial" ) );
			assertFalse( session.isDirty() );
		} );
	}

	@Test
	void sameNestedValue(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var owner = session.find( Owner.class, 1 );
			owner.detail.setValue( "initial" );
			assertFalse( session.isDirty() );
		} );
	}

	@Test
	void mutableValueWithSameReference(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var owner = session.find( Owner.class, 1 );
			owner.detail.payload[0] = 2;
			owner.setDetail( owner.detail );
		} );
		scope.inTransaction( session -> assertEquals( 2, session.find( Owner.class, 1 ).detail.payload[0] ) );
	}

	@Test
	void distinctReferenceWithEqualValue(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var owner = session.find( Owner.class, 1 );
			final var replacement = new Detail( "initial" );
			replacement.payload[0] = 3;
			assertEquals( owner.detail, replacement );
			owner.setDetail( replacement );
		} );
		scope.inTransaction( session -> assertEquals( 3, session.find( Owner.class, 1 ).detail.payload[0] ) );
	}

	@Test
	void earlierChangeSurvivesSameReferenceAssignment(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var owner = session.find( Owner.class, 1 );
			owner.detail.setValue( "changed" );
			owner.setDetail( owner.detail );
			assertTrue( session.isDirty() );
			session.flush();
			owner.detail.setValue( "changed again" );
		} );
		scope.inTransaction( session -> assertEquals( "changed again", session.find( Owner.class, 1 ).detail.value ) );
	}

	@Test
	void nullTransitions(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var owner = session.find( Owner.class, 1 );
			owner.setDetail( null );
		} );
		scope.inTransaction( session -> {
			final var owner = session.find( Owner.class, 1 );
			assertNull( owner.detail );
			owner.setDetail( new Detail( "restored" ) );
		} );
		scope.inTransaction( session -> assertEquals( "restored", session.find( Owner.class, 1 ).detail.value ) );
	}

	@Test
	void actualChangeAfterReplacement(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var owner = session.find( Owner.class, 1 );
			final var previous = owner.detail;
			owner.setDetail( new Detail( "initial" ) );
			session.flush();
			previous.setValue( "detached" );
			assertFalse( session.isDirty() );
			owner.detail.setValue( "changed" );
			assertTrue( session.isDirty() );
		} );
		scope.inTransaction( session -> assertEquals( "changed", session.find( Owner.class, 1 ).detail.value ) );
	}

	@Entity(name = "DirtyOwner")
	static class Owner {
		@Id
		Integer id;
		@Embedded
		Detail detail;

		Owner() {
		}

		Owner(int id, Detail detail) {
			this.id = id;
			this.detail = detail;
		}

		void setDetail(Detail detail) {
			this.detail = detail;
		}
	}

	@Embeddable
	static class Detail {
		@jakarta.persistence.Column(name = "detail_value")
		String value;
		byte[] payload = { 1 };

		Detail() {
		}

		Detail(String value) {
			this.value = value;
		}

		void setValue(String value) {
			this.value = value;
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof Detail detail && Objects.equals( value, detail.value );
		}

		@Override
		public int hashCode() {
			return Objects.hashCode( value );
		}
	}
}
