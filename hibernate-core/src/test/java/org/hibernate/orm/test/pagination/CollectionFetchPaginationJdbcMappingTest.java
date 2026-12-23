package org.hibernate.orm.test.pagination;

import java.util.Set;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import org.hibernate.Hibernate;
import org.hibernate.annotations.JoinColumnOrFormula;
import org.hibernate.annotations.JoinColumnsOrFormulas;
import org.hibernate.annotations.JoinFormula;
import org.hibernate.annotations.NaturalId;
import org.hibernate.cfg.QuerySettings;
import org.hibernate.dialect.H2Dialect;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.RequiresDialect;
import org.hibernate.testing.orm.junit.ServiceRegistry;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.hibernate.testing.orm.junit.Setting;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@JiraKey("HHH-21472")
@RequiresDialect(H2Dialect.class)
@DomainModel(annotatedClasses = {
		CollectionFetchPaginationJdbcMappingTest.LookupCode.class,
		CollectionFetchPaginationJdbcMappingTest.ConfigRow.class,
		CollectionFetchPaginationJdbcMappingTest.EventRow.class,
		CollectionFetchPaginationJdbcMappingTest.EventDetail.class
})
@ServiceRegistry(settings = @Setting(name = QuerySettings.FAIL_ON_PAGINATION_OVER_COLLECTION_FETCH, value = "true"))
@SessionFactory(useCollectingStatementObserver = true)
class CollectionFetchPaginationJdbcMappingTest {
	private static final String QUERY = "select distinct e from JdbcMappingEvent e"
			+ " left join fetch e.details left join fetch e.config order by e.id";

	@BeforeAll
	void setUp(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			for ( int i = 1; i <= 3; i++ ) {
				final LookupCode lookup = new LookupCode();
				lookup.id = i;
				lookup.codeType = (short) 100;
				lookup.codeValue = 200 + i;
				lookup.name = "lookup " + i;
				session.persist( lookup );
				final ConfigRow config = new ConfigRow();
				config.id = i;
				config.activityType = (short) 10;
				config.groupCode = (short) (200 + i);
				session.persist( config );
				final EventRow event = new EventRow();
				event.id = i;
				event.activityType = config.activityType;
				event.groupCode = config.groupCode;
				session.persist( event );
				for ( int j = 1; j <= 2; j++ ) {
					final EventDetail detail = new EventDetail();
					detail.id = i * 10 + j;
					detail.eventId = i;
					session.persist( detail );
				}
			}
		} );
	}

	@AfterAll
	void tearDown(SessionFactoryScope scope) {
		scope.dropData();
	}

	@Test
	void paginatedCollectionFetch(SessionFactoryScope scope) {
		final var sql = scope.getCollectingStatementObserver();
		scope.inTransaction( session -> {
			sql.clear();
			final var events = session.createSelectionQuery( QUERY, EventRow.class )
					.setFirstResult( 1 )
					.setMaxResults( 1 )
					.getResultList();
			assertThat( sql.getSqlQueries().get( 0 ).toLowerCase() ).contains( "from (select" );
			assertThat( events ).extracting( event -> event.id ).containsExactly( 2 );
			assertEvent( events.get( 0 ), 2 );
		} );
	}

	@Test
	void unpaginatedCollectionFetch(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var events = session.createSelectionQuery( QUERY, EventRow.class ).getResultList();
			assertThat( events ).extracting( event -> event.id ).containsExactly( 1, 2, 3 );
			for ( int i = 0; i < events.size(); i++ ) {
				assertEvent( events.get( i ), i + 1 );
			}
		} );
	}

	private static void assertEvent(EventRow event, int id) {
		assertThat( Hibernate.isInitialized( event.details ) ).isTrue();
		assertThat( event.details ).extracting( detail -> detail.id ).containsExactlyInAnyOrder( id * 10 + 1, id * 10 + 2 );
		assertThat( Hibernate.isInitialized( event.config ) ).isTrue();
		assertThat( event.config.groupCode ).isEqualTo( (short) (200 + id) );
		assertThat( event.config.groupLookup.getName() ).isEqualTo( "lookup " + id );
	}

	@Entity(name = "JdbcMappingLookup")
	@Table(name = "lookup_code")
	static class LookupCode {
		@Id
		Integer id;
		@NaturalId
		@Column(name = "code_type")
		Short codeType;
		@NaturalId
		@Column(name = "code_value")
		Integer codeValue;
		String name;

		String getName() {
			return name;
		}
	}

	@Entity(name = "JdbcMappingConfig")
	@Table(name = "config_row")
	static class ConfigRow {
		@Id
		Integer id;
		@NaturalId
		@Column(name = "activity_type")
		Short activityType;
		@NaturalId
		@Column(name = "group_code")
		Short groupCode;

		@ManyToOne(fetch = FetchType.LAZY)
		@JoinColumnsOrFormulas({
				@JoinColumnOrFormula(column = @JoinColumn(name = "group_code", referencedColumnName = "code_value", insertable = false, updatable = false)),
				@JoinColumnOrFormula(formula = @JoinFormula(referencedColumnName = "code_type", value = "100"))
		})
		LookupCode groupLookup;
	}

	@Entity(name = "JdbcMappingEvent")
	@Table(name = "event_row")
	static class EventRow {
		@Id
		Integer id;
		@Column(name = "activity_type")
		Short activityType;
		@Column(name = "group_code")
		Short groupCode;

		@OneToMany(fetch = FetchType.LAZY)
		@JoinColumn(name = "event_id", referencedColumnName = "id", insertable = false, updatable = false)
		Set<EventDetail> details;

		@OneToOne(fetch = FetchType.LAZY)
		@JoinColumnsOrFormulas({
				@JoinColumnOrFormula(column = @JoinColumn(name = "activity_type", referencedColumnName = "activity_type", insertable = false, updatable = false)),
				@JoinColumnOrFormula(column = @JoinColumn(name = "group_code", referencedColumnName = "group_code", insertable = false, updatable = false))
		})
		ConfigRow config;
	}

	@Entity(name = "JdbcMappingDetail")
	@Table(name = "event_detail")
	static class EventDetail {
		@Id
		Integer id;
		@Column(name = "event_id")
		Integer eventId;
	}
}
