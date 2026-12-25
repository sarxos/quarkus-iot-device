package com.github.sarxos.ha.processor;

import static com.github.sarxos.ha.processor.ApiNames.BINARY_SENSOR;
import static com.github.sarxos.ha.processor.ApiNames.NUMERIC;
import static com.github.sarxos.ha.processor.ApiNames.REDUCER;
import static com.github.sarxos.ha.processor.ApiNames.SENSOR;
import static com.github.sarxos.ha.processor.ApiNames.SWITCH;
import static com.github.sarxos.ha.processor.ElementNames.packageOf;
import static com.github.sarxos.ha.processor.ElementNames.typeReference;

import java.util.HashSet;
import java.util.List;
import java.util.Map;

import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;


/**
 * Makes the constants of a device metamodel from the entity members of the device.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class EntityConstants {

	/**
	 * Entity annotations and the kinds of entities they declare, for the javadoc of constants.
	 */
	private static final Map<String, String> KINDS = Map.of(
		SENSOR, "Sensor",
		BINARY_SENSOR, "Binary sensor",
		SWITCH, "Switch",
		NUMERIC, "Numeric",
		REDUCER, "Reducer state");

	/**
	 * Not used, the class has static methods only.
	 */
	private EntityConstants() {
		// Static helpers only, nothing to create.
	}

	/**
	 * Makes one constant per entity identifier. When two members give the same identifier, only
	 * the first one makes a constant. Such a duplicate is an error that the extension
	 * reports, and one constant keeps the generated code valid until the developer fixes it.
	 *
	 * @param device the device class
	 * @param members the entity members of the device
	 * @return The constants, in the order of the members
	 */
	static List<EntityConstant> of(final TypeElement device, final List<EntityMember> members) {

		final var devicePackage = packageOf(device);

		// Identifiers already taken, for example "liquid_level".

		final var taken = new HashSet<String>();

		return members
			.stream()
			.filter(member -> taken.add(member.id()))
			.map(member -> constant(member, devicePackage))
			.toList();
	}

	/**
	 * Makes the constant of an entity member.
	 *
	 * @param member the entity member
	 * @param devicePackage the package of the device, also the package of the metamodel
	 * @return The constant
	 */
	private static EntityConstant constant(final EntityMember member, final String devicePackage) {

		final var id = member.id();
		final var name = EntityNames.constant(id);
		final var kind = KINDS.get(member.annotation());
		final var declaredBy = declaredBy(member, devicePackage);

		return new EntityConstant(name, id, kind, declaredBy);
	}

	/**
	 * Makes the javadoc reference to the member that declares an entity, for {@code @link} in the
	 * javadoc of the constant. Methods end with {@code ()}, for example
	 * {@code com.github.sarxos.ha.api.Diagnostics#uptime()}.
	 *
	 * @param member the entity member
	 * @param devicePackage the package of the device, also the package of the metamodel
	 * @return The reference, for example {@code Beczkochron#liquidLevel}
	 */
	private static String declaredBy(final EntityMember member, final String devicePackage) {

		final var element = member.element();
		final var name = element.getSimpleName();
		final var owner = (TypeElement) element.getEnclosingElement();
		final var ownerName = typeReference(owner, devicePackage);
		final var method = element instanceof ExecutableElement;

		if (method) {
			return ownerName + "#" + name + "()";
		}

		return ownerName + "#" + name;
	}
}
