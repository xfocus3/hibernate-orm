package org.hibernate.orm.test.records;

import java.time.LocalDate;
import java.util.Objects;

import org.hibernate.dialect.H2Dialect;

import org.hibernate.testing.bytecode.enhancement.EnhancementOptions;
import org.hibernate.testing.bytecode.enhancement.extension.BytecodeEnhanced;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.RequiresDialect;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

import static org.junit.jupiter.api.Assertions.assertEquals;

@JiraKey("HHH-20390")
@DomainModel(annotatedClasses = {
		RecordEmbeddableConstructorTest.Shipment.class,
		RecordEmbeddableConstructorTest.Stop.class
})
@SessionFactory
@RequiresDialect(H2Dialect.class)
@BytecodeEnhanced(runNotEnhancedAsWell = true, testEnhancedClasses = RecordEmbeddableConstructorTest.Shipment.class)
@EnhancementOptions(lazyLoading = true, extendedEnhancement = true, inlineDirtyChecking = true)
public class RecordEmbeddableConstructorTest {
	@Test
	void loadsRecordWithCompleteConstructorValues(SessionFactoryScope scope) {
		final var deadline = LocalDate.of( 2027, 1, 15 );
		scope.inTransaction( session -> {
			final var origin = new Stop( 1L, new StopCode( "ORIGIN" ) );
			final var destination = new Stop( 2L, new StopCode( "DESTINATION" ) );
			session.persist( origin );
			session.persist( destination );
			session.persist( new Shipment( 3L, new Route( origin, destination, deadline ) ) );
		} );
		scope.inTransaction( session -> {
			final var shipment = session.createQuery( "from RecordShipment", Shipment.class ).getSingleResult();
			assertRoute( shipment.route, deadline );
			assertEquals( shipment.initialOrigin, shipment.route.origin() );
		} );
		scope.inTransaction( session -> {
			final var shipment = session.find( Shipment.class, 3L );
			assertRoute( shipment.route, deadline );
			assertEquals( shipment.initialOrigin, shipment.route.origin() );
		} );
	}

	private static void assertRoute(Route route, LocalDate deadline) {
		assertEquals( 1L, route.origin().getId() );
		assertEquals( 2L, route.destination().getId() );
		assertEquals( deadline, route.deadline() );
		assertEquals( new StopCode( "ORIGIN" ), route.origin().code );
		assertEquals( new StopCode( "DESTINATION" ), route.destination().code );
	}

	@Entity(name = "RecordShipment")
	public static class Shipment {
		@Id
		Long id;
		@Embedded
		Route route;
		@ManyToOne
		@JoinColumn(name = "initial_origin_id", updatable = false)
		Stop initialOrigin;

		protected Shipment() {
		}

		Shipment(Long id, Route route) {
			this.id = id;
			this.route = route;
			this.initialOrigin = route.origin();
		}
	}

	@Entity(name = "RecordStop")
	public static class Stop {
		@Id
		Long id;
		@Embedded
		StopCode code;

		protected Stop() {
		}

		Stop(Long id, StopCode code) {
			this.id = id;
			this.code = code;
		}

		public Long getId() {
			return id;
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof Stop stop && Objects.equals( code, stop.code );
		}

		@Override
		public int hashCode() {
			return Objects.hashCode( code );
		}
	}

	@Embeddable
	public record StopCode(@Column(name = "stop_code") String value) {
		public StopCode {
			Objects.requireNonNull( value );
		}
	}

	@Embeddable
	public record Route(
			@ManyToOne @JoinColumn(name = "origin_id") Stop origin,
			@ManyToOne @JoinColumn(name = "destination_id") Stop destination,
			LocalDate deadline) {
		public Route {
			Objects.requireNonNull( origin, "Origin is required" );
			Objects.requireNonNull( destination, "Destination is required" );
			Objects.requireNonNull( deadline, "Deadline is required" );
			if ( origin.equals( destination ) ) {
				throw new IllegalArgumentException( "Origin and destination must differ" );
			}
		}
	}
}
