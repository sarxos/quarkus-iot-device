package com.github.sarxos.ha.runtime;

import java.util.List;
import java.util.function.Predicate;

import com.github.sarxos.ha.api.EntityAddress;

import jakarta.enterprise.invoke.Invoker;


/**
 * The device methods the framework calls, with their invokers: the sampling sensor methods, the
 * computed sensor methods and the reducer methods. Each method is an entity, so its address is
 * also the address of its descriptor in {@link DeviceModel}, which tells what kind of method it
 * is. The extension creates this bean at build time, because ArC creates invokers only then.
 *
 * @author Bartosz Firyn (sarxos)
 * @param methods the methods, in the order the extension found them
 */
public record DeviceMethods(List<DeviceMethod> methods) {

	/**
	 * One device method the framework calls.
	 *
	 * @param address the address of the entity of the method
	 * @param invoker calls the method on the device bean
	 */
	public record DeviceMethod(EntityAddress address, Invoker<Object, Object> invoker) {}

	/**
	 * Creates the bean with a copy of the methods.
	 *
	 * @param methods the methods, in the order the extension found them
	 */
	public DeviceMethods {
		methods = List.copyOf(methods);
	}

	/**
	 * Returns the methods of one kind, for example
	 * {@code methods.matching(model, EntityDescriptor::isComputed)}.
	 *
	 * @param model the descriptors of all entities
	 * @param kind tells from the descriptor whether a method is of the kind
	 * @return The methods of the kind, in the order the extension found them
	 */
	public List<DeviceMethod> matching(final DeviceModel model, final Predicate<EntityDescriptor> kind) {
		return methods
			.stream()
			.filter(method -> kind.test(model.entity(method.address())))
			.toList();
	}
}
