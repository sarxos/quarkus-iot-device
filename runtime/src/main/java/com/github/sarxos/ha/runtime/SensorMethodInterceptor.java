package com.github.sarxos.ha.runtime;

import com.github.sarxos.ha.api.EntityAddress;

import jakarta.annotation.Priority;
import jakarta.inject.Inject;
import jakarta.interceptor.AroundInvoke;
import jakarta.interceptor.Interceptor;
import jakarta.interceptor.InvocationContext;


/**
 * Splits each call of a sensor method in two. The sampler or the evaluator of the sensor runs the
 * body of the method. Every other caller gets the value of the entity: other sensor methods, other
 * methods of the device, other beans. A computed sensor can then call a sampling sensor method,
 * and the other way round, without IO and with a tracked read.
 * <p>
 * The interceptor runs before all other interceptors. A read of the entity therefore skips the
 * interceptors of the author, and the body of the method runs inside them.
 *
 * @author Bartosz Firyn (sarxos)
 * @see SensorMethodCalls
 * @see SensorMethodBinding
 */
@SensorMethodBinding
@Interceptor
@Priority(Interceptor.Priority.PLATFORM_BEFORE)
public class SensorMethodInterceptor {

	@Inject
	SensorMethodCalls calls;

	/**
	 * Runs the body of a sensor method or returns the value of its entity. Other methods of the
	 * device run as usual.
	 *
	 * @param context the context of the call
	 * @return Return value of the method, or value of the entity
	 * @throws Exception when the body of the method throws
	 */
	@AroundInvoke
	Object intercept(final InvocationContext context) throws Exception {

		final var address = address(context);

		// The binding is on the device class, so the interceptor sees all methods of the device,
		// not only the sensor methods.

		if (address == null) {
			return context.proceed();
		}

		return calls.call(address, context::proceed);
	}

	/**
	 * Finds the entity of the called method. The binding of the device class lists the sensor
	 * methods by name, and a sensor method has no parameters, so the name finds the method.
	 *
	 * @param context the context of the call
	 * @return Address of the entity, or null when the method is not a sensor
	 */
	private static EntityAddress address(final InvocationContext context) {

		final var method = context.getMethod();
		final var hasParameters = method.getParameterCount() > 0;

		if (hasParameters) {
			return null;
		}

		final var binding = context.getInterceptorBinding(SensorMethodBinding.class);
		final var name = method.getName();
		final var methods = binding.methods();
		final var entities = binding.entities();
		final var device = binding.device();

		for (var i = 0; i < methods.length; i++) {

			final var isSensor = methods[i].equals(name);

			if (isSensor) {
				return new EntityAddress(device, entities[i]);
			}
		}

		return null;
	}
}
