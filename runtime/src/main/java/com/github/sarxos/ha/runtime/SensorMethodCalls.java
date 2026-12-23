package com.github.sarxos.ha.runtime;

import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.StateUnavailableException;

import jakarta.enterprise.invoke.Invoker;
import jakarta.inject.Singleton;


/**
 * Decides what a call of a sensor method does. This is the split of a sensor method. The sampler
 * and the evaluator run the body of a sensor method in {@link #evaluate(EntityAddress, Invoker)}.
 * Only the first call of that sensor method in that scope runs the body. Each other call returns
 * the value of an entity:
 * <ul>
 * <li>a call of another sensor method reads its entity, so a computed sensor tracks the read,</li>
 * <li>a call of the same sensor method inside its body returns the previous value, and the read
 * is not a dependency,</li>
 * <li>a call outside of any evaluation reads the entity.</li>
 * </ul>
 * A read of an entity without a value throws {@link StateUnavailableException}.
 *
 * @author Bartosz Firyn (sarxos)
 * @see SensorMethodInterceptor
 */
@Singleton
public class SensorMethodCalls {

	/**
	 * One run of the body of a sensor method. It runs on one thread, so the flag needs no
	 * synchronization.
	 */
	private static final class Evaluation {

		/**
		 * Address of the sensor whose body runs.
		 */
		private final EntityAddress address;

		/**
		 * Tells whether the body runs already.
		 */
		private boolean started;

		/**
		 * Creates the run of a body that has not started yet.
		 *
		 * @param address the address of the sensor whose body runs
		 */
		Evaluation(final EntityAddress address) {
			this.address = address;
		}

		/**
		 * Starts the body, only once. The first call of the sensor method comes from the invoker,
		 * so it starts the body. Each later call of the same method comes from the body itself.
		 *
		 * @param called the address of the called sensor method
		 * @return True when the call must run the body, false when it must read the entity
		 */
		boolean start(final EntityAddress called) {

			if (started) {
				return false;
			}

			if (!isOf(called)) {
				return false;
			}

			started = true;

			return true;
		}

		/**
		 * Tells whether the called sensor method is the one whose body runs.
		 *
		 * @param called the address of the called sensor method
		 * @return True for the sensor of this run
		 */
		boolean isOf(final EntityAddress called) {
			return address.equals(called);
		}
	}

	/**
	 * Arguments of a sensor method, which has no parameters.
	 */
	private static final Object[] NO_ARGUMENTS = {};

	/**
	 * The run of a body on this thread, if any. Not bound means that no sampler and no evaluator
	 * runs a sensor method now.
	 */
	private static final ScopedValue<Evaluation> EVALUATION = ScopedValue.newInstance();

	/**
	 * Entities of the sensor methods, by address. The sampler and the evaluator register them at
	 * start, the calls of sensor methods read them on any thread.
	 */
	private final Map<EntityAddress, EntityState<?>> states = new ConcurrentHashMap<>();

	/**
	 * Registers the entity of a sensor method, so the calls of the method can read it.
	 *
	 * @param state the entity of the sensor method
	 */
	void register(final EntityState<?> state) {

		final var address = state.address();

		states.put(address, state);
	}

	/**
	 * Runs the body of a sensor method through its invoker. Inside the body, a call of the same
	 * sensor method or of any other sensor method returns the value of an entity.
	 *
	 * @param address the address of the sensor
	 * @param invoker the invoker of the sensor method
	 * @return Value returned by the body
	 * @throws Exception when the body throws
	 */
	static Object evaluate(
		final EntityAddress address,
		final Invoker<Object, Object> invoker) throws Exception {

		final var evaluation = new Evaluation(address);

		return ScopedValue
			.where(EVALUATION, evaluation)
			.call(() -> invoker.invoke(null, NO_ARGUMENTS));
	}

	/**
	 * Runs the body of a sensor method or returns the value of its entity.
	 *
	 * @param address the address of the sensor
	 * @param body the body of the sensor method
	 * @return Value returned by the body, or the value of the entity
	 * @throws Exception when the body throws
	 * @throws StateUnavailableException when the entity has no value yet
	 */
	Object call(final EntityAddress address, final Callable<Object> body) throws Exception {

		final var evaluation = currentEvaluation();
		final var isBodyCall = evaluation != null && evaluation.start(address);

		if (isBodyCall) {
			return body.call();
		}

		final var state = states.get(address);

		// The entity is registered at start. A call before that, for example from a constructor
		// or a startup observer of the device, finds no entity.

		if (state == null) {
			throw new StateUnavailableException(address);
		}

		final var isOwnRead = evaluation != null && evaluation.isOf(address);
		final var value = isOwnRead ? state.peek() : state.get();

		if (value == null) {
			throw new StateUnavailableException(address);
		}

		return value;
	}

	/**
	 * Returns the run of a body on this thread.
	 *
	 * @return The run of a body, or null when no body runs on this thread
	 */
	private static Evaluation currentEvaluation() {

		final var isBound = EVALUATION.isBound();

		if (!isBound) {
			return null;
		}

		return EVALUATION.get();
	}
}
