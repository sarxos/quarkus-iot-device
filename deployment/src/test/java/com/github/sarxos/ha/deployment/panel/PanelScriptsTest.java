package com.github.sarxos.ha.deployment.panel;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.apache.commons.io.FileUtils.copyDirectory;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;


/**
 * Runs the tests of the panel scripts, which are in {@code src/test/js}. They need Node.js, because
 * they use its test runner. On a computer without Node.js this test is skipped.
 * <p>
 * The scripts import Vue by name, and a browser finds it with the import map of the page. Node.js
 * looks for a package instead. So the test makes a folder with the panel files, exactly as the
 * build makes them, and with Vue as a package.
 */
class PanelScriptsTest {

	/**
	 * Seconds that all script tests together can take.
	 */
	private static final int TIMEOUT = 60;

	/**
	 * Location of the panel. The scripts do not read it.
	 */
	private static final PanelLocation LOCATION = new PanelLocation("/q/ha", "/ha-panel", "/ws/device");

	/**
	 * Folder with the panel, its tests and Vue.
	 */
	@TempDir
	Path folder;

	@BeforeEach
	void makeFolder() throws IOException {

		for (final var resource : PanelFiles.resources(LOCATION, "")) {

			final var name = resource
				.getEndpoint()
				.substring(1);

			write(name, resource.getContent());
		}

		final var vue = folder.resolve("ha-panel/vendor/vue.esm-browser.prod.js");
		final var tests = Path.of("src/test/js");

		write("package.json", "{\"type\":\"module\"}".getBytes());
		write("node_modules/vue/package.json", "{\"type\":\"module\",\"main\":\"vue.js\"}".getBytes());
		write("node_modules/vue/vue.js", Files.readAllBytes(vue));

		copyDirectory(tests.toFile(), folder.resolve("test").toFile());
	}

	@Test
	void test_panelScripts() throws Exception {

		assumeThat(hasNode())
			.as("Node.js is installed")
			.isTrue();

		final var output = folder.resolve("output.txt");
		final var process = new ProcessBuilder("node", "--test", "--test-reporter=spec")
			.directory(folder.toFile())
			.redirectErrorStream(true)
			.redirectOutput(output.toFile())
			.start();

		final var isFinished = process.waitFor(TIMEOUT, SECONDS);

		process.destroyForcibly();

		final var report = Files.readString(output);

		assertThat(isFinished)
			.as(report)
			.isTrue();

		assertThat(process.exitValue())
			.as(report)
			.isZero();

		// Without any test file the runner also ends well, so the report must name a test.

		assertThat(report).contains("a second quick click asks for the opposite value");
	}

	/**
	 * Writes a file in the folder.
	 */
	private void write(final String name, final byte[] content) throws IOException {

		final var file = folder.resolve(name);

		Files.createDirectories(file.getParent());
		Files.write(file, content);
	}

	/**
	 * Checks whether Node.js is installed.
	 */
	private static boolean hasNode() throws InterruptedException {
		try {

			final var process = new ProcessBuilder("node", "--version").start();

			return process.waitFor() == 0;

		} catch (final IOException _) {
			return false;
		}
	}
}
