package org.springframework.samples.petclinic.config;

import org.hibernate.boot.model.naming.Identifier;
import org.hibernate.boot.model.naming.ImplicitForeignKeyNameSource;
import org.hibernate.boot.model.naming.ImplicitUniqueKeyNameSource;
import org.springframework.boot.hibernate.SpringImplicitNamingStrategy;

public class VitaPetNamingStrategy extends SpringImplicitNamingStrategy {
	@Override
	public Identifier determineForeignKeyName(ImplicitForeignKeyNameSource source) {
		if (source.getUserProvidedIdentifier() == null && source.getColumnNames().size() == 1) {
			String column = source.getColumnNames().getFirst().getText();
			if (column.endsWith("_id")) {
				return Identifier.toIdentifier("fk_" + source.getTableName().getText() + "_" + column.substring(0, column.length() - 3));
			}
		}
		return super.determineForeignKeyName(source);
	}

	@Override
	public Identifier determineUniqueKeyName(ImplicitUniqueKeyNameSource source) {
		if (source.getUserProvidedIdentifier() == null && source.getColumnNames().size() == 1) {
			return source.getColumnNames().getFirst();
		}
		return super.determineUniqueKeyName(source);
	}
}
