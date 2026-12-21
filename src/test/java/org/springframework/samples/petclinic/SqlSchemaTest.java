package org.springframework.samples.petclinic;

import org.springframework.test.context.TestPropertySource;

// Run the same checks against the reference SQL without letting Hibernate repair it.
@TestPropertySource(properties = {
		"spring.datasource.url=" + SqlSchemaTest.REFERENCE_URL,
		"spring.jpa.hibernate.ddl-auto=validate"
})
class SqlSchemaTest extends SchemaTest {
	static final String REFERENCE_URL = "jdbc:tc:mysql:8.4:///vitapet_sql?TC_INITSCRIPT=db/mysql/vitapet.sql";
}
