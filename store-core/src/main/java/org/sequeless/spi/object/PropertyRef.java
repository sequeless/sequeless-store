package org.sequeless.spi.object;

/**
 * The IRI of an ontology property, used as the key in a {@link BusinessObject}'s {@code
 * properties} map. Like {@link TypeRef}, this is a plain IRI reference, independent of the full
 * meta-model {@code PropertyDefinition}.
 *
 * <p>This record is kept on purpose beside the query-core record {@code
 * org.sequeless.query.api.PropertyRef}. The host bridges the two at the boundary, in {@code
 * ObjectViewMapper} of the prototype's {@code sequeless-app}. The decision is recorded in
 * sequeless-build issue #78, closed as not planned: keep both records.
 *
 * @param iri the property's IRI; must not be blank
 */
public record PropertyRef(String iri) {

    public PropertyRef {
        if (iri == null || iri.isBlank()) {
            throw new IllegalArgumentException("PropertyRef iri must not be blank");
        }
    }
}
