package com.github.sarxos.ha.runtime;

import java.util.Map;


/**
 * Last check of a command, after Bean Validation and before the commit. The registry has already
 * assigned the new values to the entities, without events, so the guard sees the device as it
 * would be after the command. The guard can refuse the command, and then the registry reverts the
 * values, and nobody sees a change. When the guard lets the command pass, it can give an action
 * that the registry runs before the commit, so the changes of the command come after the changes
 * of the action.
 * <p>
 * The registry does not know who guards the commands. The reducers do it (a trial of the
 * command), see {@link ReducerEvaluator}.
 *
 * @author Bartosz Firyn (sarxos)
 */
interface CommandGuard {

	/**
	 * The guard that lets every command pass and does nothing after the commit.
	 */
	CommandGuard NONE = (_, _) -> Trial.passed();

	/**
	 * The result of the check.
	 */
	sealed interface Trial {

		/**
		 * Returns the result of a command that passes without an action.
		 *
		 * @return The result
		 */
		static Trial passed() {
			return new Passed(() -> {});
		}

		/**
		 * The command can be committed.
		 *
		 * @param beforeCommit the action that the registry runs before the commit, in the same
		 *            transaction
		 */
		record Passed(Runnable beforeCommit) implements Trial {}

		/**
		 * The command must not be committed.
		 *
		 * @param reason full sentences for the user, saying why
		 */
		record Refused(String reason) implements Trial {}
	}

	/**
	 * Checks a command. Runs under the registry lock.
	 *
	 * @param values the entities of the command and their new values, already assigned
	 * @param source the source of the command, for the changes the action makes
	 * @return Whether the command can be committed
	 */
	Trial check(Map<EntityState<?>, Object> values, String source);
}
