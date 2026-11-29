package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.HA_DEVICE;
import static org.jboss.jandex.AnnotationTarget.Kind.CLASS;

import java.util.List;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.runtime.Names;


/**
 * Finds device classes in the index.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class DeviceClassScanner {

	private static final String ID = "id";

	private DeviceClassScanner() {
		// Utils, utils, more utils!
	}

	/**
	 * Finds all classes annotated with {@link HaDevice}.
	 *
	 * @param index the index of the application
	 * @return One build item per device class
	 */
	static List<DeviceClassBuildItem> scan(final IndexView index) {
		return index
			.getAnnotations(HA_DEVICE)
			.stream()
			.filter(DeviceClassScanner::isOnClass)
			.map(annotation -> device(index, annotation))
			.toList();
	}

	private static boolean isOnClass(final AnnotationInstance annotation) {
		return annotation
			.target()
			.kind() == CLASS;
	}

	private static DeviceClassBuildItem device(final IndexView index, final AnnotationInstance annotation) {

		final var type = annotation
			.target()
			.asClass();
		
		final var declared = annotation
			.valueWithDefault(index, ID)
			.asString();
		
		final var id = Names.deviceId(declared, type.simpleName());

		return new DeviceClassBuildItem(type, id, annotation);
	}
}
