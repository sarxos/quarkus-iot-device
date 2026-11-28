package com.github.sarxos.ha.api;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.ElementType.PARAMETER;
import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import jakarta.enterprise.util.AnnotationLiteral;
import jakarta.inject.Qualifier;


/**
 * Event qualifier that selects {@link Changed} events of one entity, as in this example.
 *
 * <pre>
 * void onLevel(&#64;Observes &#64;Entity("liquid_level") Changed&lt;Double&gt; level) { ... }
 * </pre>
 *
 * An observer without this qualifier receives changes of all entities.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Qualifier
@Documented
@Retention(RUNTIME)
@Target({ FIELD, METHOD, PARAMETER, TYPE })
public @interface Entity {

	/**
	 * Entity identifier, for example {@code liquid_level}.
	 *
	 * @return Entity identifier
	 */
	String value();

	/**
	 * Instance of {@link Entity} for programmatic event selection.
	 */
	@SuppressWarnings("serial")
	final class Literal extends AnnotationLiteral<Entity> implements Entity {

		private final String value;

		private Literal(final String value) {
			this.value = value;
		}

		/**
		 * Creates a qualifier for the given entity.
		 *
		 * @param value entity identifier
		 * @return Qualifier instance
		 */
		public static Entity of(final String value) {
			return new Literal(value);
		}

		@Override
		public String value() {
			return value;
		}
	}
}
