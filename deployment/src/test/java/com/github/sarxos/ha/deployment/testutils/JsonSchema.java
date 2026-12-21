package com.github.sarxos.ha.deployment.testutils;

import static com.networknt.schema.SpecificationVersion.DRAFT_7;

import java.io.IOException;
import java.util.List;
import java.util.Properties;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;


/**
 * Checks JSON documents against a JSON Schema. Documents and schemas come as text, because the
 * validator and the application in a test can have different class loaders for JSON types.
 */
public final class JsonSchema {

	/**
	 * Official schema of AsyncAPI 3.0.0, with the schemas of all bindings inside. The parameter is
	 * the version of the package, which is a part of the path.
	 */
	private static final String ASYNCAPI = "META-INF/resources/_static/at/asyncapi/specs/%s/schemas/3.0.0.json";

	/**
	 * Resource with the version of the package that has the official schema.
	 */
	private static final String ASYNCAPI_POM = "META-INF/maven/org.mvnpm.at.asyncapi/specs/pom.properties";

	/**
	 * Schemas of draft 7, the draft that AsyncAPI uses.
	 */
	private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(DRAFT_7);

	/**
	 * Not used, the class has only static methods.
	 */
	private JsonSchema() {
	}

	/**
	 * Checks an AsyncAPI document against the official schema.
	 *
	 * @param document the document, JSON
	 * @return Errors, empty for a valid document
	 * @throws IOException when the schema cannot be read
	 */
	public static List<String> errorsOfAsyncApi(final String document) throws IOException {

		final var loader = JsonSchema.class.getClassLoader();
		final var properties = new Properties();

		try (final var pom = loader.getResourceAsStream(ASYNCAPI_POM)) {
			properties.load(pom);
		}

		final var version = properties.getProperty("version");
		final var path = ASYNCAPI.formatted(version);

		try (final var stream = loader.getResourceAsStream(path)) {

			final var schema = REGISTRY.getSchema(stream);

			return errors(schema, document);
		}
	}

	/**
	 * Checks a value against a schema.
	 *
	 * @param schema the schema, JSON
	 * @param value the value, JSON
	 * @return Errors, empty for a valid value
	 */
	public static List<String> errors(final String schema, final String value) {
		return errors(REGISTRY.getSchema(schema), value);
	}

	private static List<String> errors(final Schema schema, final String value) {
		return schema
			.validate(value, InputFormat.JSON)
			.stream()
			.map(Error::toString)
			.toList();
	}
}
