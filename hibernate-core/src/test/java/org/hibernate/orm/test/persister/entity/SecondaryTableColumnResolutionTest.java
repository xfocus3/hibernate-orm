/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Red Hat Inc. and Hibernate Authors
 */
package org.hibernate.orm.test.persister.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.SecondaryTable;
import jakarta.persistence.Table;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DomainModel(annotatedClasses = SecondaryTableColumnResolutionTest.Document.class)
@SessionFactory
@Jira("https://hibernate.atlassian.net/browse/HHH-18715")
class SecondaryTableColumnResolutionTest {
	@Test
	void secondaryColumn(SessionFactoryScope scope) {
		var persister = scope.getSessionFactory().getMappingMetamodel().getEntityDescriptor( Document.class );
		assertEquals( "document_details", persister.getTableNameForColumn( "document_description" ) );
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
	}
}
