package com.github.sarxos.ha.deployment.utils;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;


/**
 * Files come from the JAR of the package without its version in the code. A missing package or file
 * stops the build with a message that names it.
 */
class MvnpmPackageTest {

	private static final MvnpmPackage VUE = new MvnpmPackage("org.mvnpm", "vue", "vue");

	@Test
	void test_readsFileOfPackage() {

		final var file = VUE.read("package.json");

		assertThat(new String(file, UTF_8)).contains("\"name\": \"vue\"");
	}

	@Test
	void test_rejectsMissingFile() {
		assertThatThrownBy(() -> VUE.read("missing.js"))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("missing.js")
			.hasMessageContaining("org.mvnpm:vue");
	}

	@Test
	void test_rejectsMissingPackage() {

		final var missing = new MvnpmPackage("org.mvnpm", "missing", "missing");

		assertThatThrownBy(() -> missing.read("package.json"))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("org.mvnpm:missing");
	}
}
