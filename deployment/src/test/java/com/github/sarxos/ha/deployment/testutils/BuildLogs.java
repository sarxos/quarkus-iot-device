package com.github.sarxos.ha.deployment.testutils;

import java.util.function.Predicate;
import java.util.logging.LogRecord;


/**
 * Selects log records of the build in tests.
 */
public final class BuildLogs {

	/**
	 * Logger of the build steps of the endpoint. A name, not a class literal, because the class with
	 * the build steps is package-private.
	 */
	private static final String WEB_SOCKET_PROCESSOR = "com.github.sarxos.ha.deployment.websocket.WebSocketProcessor";

	/**
	 * Not used, the class has only static methods.
	 */
	private BuildLogs() {
		// noop
	}

	/**
	 * Matches log records of the build steps of the endpoint.
	 *
	 * @return Predicate true for a record of these build steps
	 */
	public static Predicate<LogRecord> fromWebSocketProcessor() {
		return record -> WEB_SOCKET_PROCESSOR.equals(record.getLoggerName());
	}
}
