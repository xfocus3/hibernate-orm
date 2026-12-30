package org.hibernate.orm.test.persister.entity;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.SecondaryTable;
import jakarta.persistence.Table;

import org.hibernate.annotations.Formula;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DomainModel(annotatedClasses = {
		SecondaryTableColumnResolutionTest.Document.class,
		SecondaryTableColumnResolutionTest.DocumentKind.class,
		SecondaryTableColumnResolutionTest.SpecialDocumentKind.class
})
@SessionFactory
@Jira("https://hibernate.atlassian.net/browse/HHH-18715")
class SecondaryTableColumnResolutionTest {
	@Test
	void secondaryColumn(SessionFactoryScope scope) {
		var persister = scope.getSessionFactory().getMappingMetamodel().getEntityDescriptor( Document.class );
		assertEquals( "document_details", persister.getTableNameForColumn( "document_description" ) );
	}

	@Test
	void unquotedColumnCase(SessionFactoryScope scope) {
		var persister = scope.getSessionFactory().getMappingMetamodel().getEntityDescriptor( Document.class );
		assertEquals( "document_details", persister.getTableNameForColumn( "DOCUMENT_DESCRIPTION" ) );
	}

	@Test
	void quotedColumn(SessionFactoryScope scope) {
		var persister = scope.getSessionFactory().getMappingMetamodel().getEntityDescriptor( Document.class );
		var identifiers = scope.getSessionFactory().getJdbcServices().getDialect().getIdentifierSupport();
		var columnName = identifiers.openQuote() + "DetailsCode" + identifiers.closeQuote();
		assertEquals( "document_details", persister.getTableNameForColumn( columnName ) );
	}

	@Test
	void quotedColumnCaseMismatch(SessionFactoryScope scope) {
		var persister = scope.getSessionFactory().getMappingMetamodel().getEntityDescriptor( Document.class );
		var identifiers = scope.getSessionFactory().getJdbcServices().getDialect().getIdentifierSupport();
		var columnName = identifiers.openQuote() + "detailscode" + identifiers.closeQuote();
		assertEquals( "document_root", persister.getTableNameForColumn( columnName ) );
	}

	@Test
	void primaryColumn(SessionFactoryScope scope) {
		var persister = scope.getSessionFactory().getMappingMetamodel().getEntityDescriptor( Document.class );
		assertEquals( "document_root", persister.getTableNameForColumn( "document_title" ) );
	}

	@Test
	void identifierColumn(SessionFactoryScope scope) {
		var persister = scope.getSessionFactory().getMappingMetamodel().getEntityDescriptor( Document.class );
		assertEquals( "document_root", persister.getTableNameForColumn( "document_id" ) );
	}

	@Test
	void ambiguousColumn(SessionFactoryScope scope) {
		var persister = scope.getSessionFactory().getMappingMetamodel().getEntityDescriptor( Document.class );
		assertEquals( "document_root", persister.getTableNameForColumn( "shared_code" ) );
	}

	@Test
	void unmappedColumn(SessionFactoryScope scope) {
		var persister = scope.getSessionFactory().getMappingMetamodel().getEntityDescriptor( Document.class );
		assertEquals( "document_root", persister.getTableNameForColumn( "unmapped" ) );
	}

	@Test
	void discriminatorColumn(SessionFactoryScope scope) {
		var persister = scope.getSessionFactory().getMappingMetamodel().getEntityDescriptor( DocumentKind.class );
		assertEquals( "kind_root", persister.getTableNameForColumn( "shared_kind" ) );
	}

	@Test
	void inheritedDiscriminatorColumn(SessionFactoryScope scope) {
		var persister = scope.getSessionFactory().getMappingMetamodel().getEntityDescriptor( SpecialDocumentKind.class );
		assertEquals( "kind_root", persister.getTableNameForColumn( "shared_kind" ) );
	}

	@Test
	void inheritedSecondaryColumn(SessionFactoryScope scope) {
		var persister = scope.getSessionFactory().getMappingMetamodel().getEntityDescriptor( SpecialDocumentKind.class );
		assertEquals( "kind_details", persister.getTableNameForColumn( "kind_description" ) );
	}

	@Entity(name = "Document")
	@Table(name = "document_root")
	@SecondaryTable(name = "document_details")
	static class Document {
		@Id
		@Column(name = "document_id")
		Long id;

		@Column(name = "document_title")
		String title;

		@Column(name = "document_description", table = "document_details")
		String description;

		@Column(name = "`DetailsCode`", table = "document_details")
		String detailsCode;

		@Column(name = "shared_code")
		String rootCode;

		@Column(name = "shared_code", table = "document_details")
		String secondaryCode;

		@Formula("1")
		int computed;
	}

	@Entity(name = "DocumentKind")
	@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
	@DiscriminatorColumn(name = "shared_kind")
	@Table(name = "kind_root")
	@SecondaryTable(name = "kind_details")
	static class DocumentKind {
		@Id
		Long id;

		@Column(name = "shared_kind", table = "kind_details")
		String secondaryKind;

		@Column(name = "kind_description", table = "kind_details")
		String description;
	}

	@Entity(name = "SpecialDocumentKind")
	static class SpecialDocumentKind extends DocumentKind {
	}
}
