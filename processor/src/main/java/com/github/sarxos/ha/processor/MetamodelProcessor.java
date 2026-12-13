package com.github.sarxos.ha.processor;

import static com.github.sarxos.ha.processor.ElementNames.typeReference;
import static javax.lang.model.element.ElementKind.CLASS;
import static javax.tools.Diagnostic.Kind.ERROR;
import static org.apache.commons.lang3.StringUtils.isEmpty;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Set;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.lang.model.util.Elements;


/**
 * Annotation processor that generates the metamodel for every device - a class with constants of
 * entity identifiers. For the device {@code Beczkochron} it generates {@code BeczkochronMeta} in
 * the same package:
 *
 * <pre>
 * &#64;Observes &#64;Entity(BeczkochronMeta.Entities.PUMP) Changed&lt;Boolean&gt; change
 * </pre>
 *
 * The processor runs inside javac, so the constants are ready before the code that uses them is
 * compiled. A build step of the extension runs after javac and cannot do it. The processor does
 * not validate the device, the extension does it at build time.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SupportedAnnotationTypes(ApiNames.HA_DEVICE)
public final class MetamodelProcessor extends AbstractProcessor {

	/**
	 * The suffix of the metamodel class name.
	 */
	static final String SUFFIX = "Meta";

	/**
	 * Supports the newest Java version of the compiler. The processor reads only classes, fields,
	 * methods and annotations, which new versions of Java do not change.
	 *
	 * @return The latest source version that the compiler supports
	 */
	@Override
	public SourceVersion getSupportedSourceVersion() {
		return SourceVersion.latestSupported();
	}

	/**
	 * Generates the metamodel for every device class found in this round.
	 *
	 * @param annotations the annotations of this round, only {@code @HaDevice} or none
	 * @param round the round environment
	 * @return False, so other processors can also process {@code @HaDevice}
	 */
	@Override
	public boolean process(
		final Set<? extends TypeElement> annotations,
		final RoundEnvironment round) {

		annotations
			.stream()
			.map(round::getElementsAnnotatedWith)
			.flatMap(Set::stream)
			.filter(MetamodelProcessor::isClass)
			.map(TypeElement.class::cast)
			.forEach(this::generate);

		return false;
	}

	/**
	 * Tells whether an element is a class. The annotation can also be on an interface or an enum
	 * by mistake, and such types are not devices.
	 *
	 * @param element the annotated element
	 * @return True when the element is a class
	 */
	private static boolean isClass(final Element element) {
		return element.getKind() == CLASS;
	}

	/**
	 * Generates the metamodel for one device. When the file cannot be written, the error goes to
	 * the compiler output and points at the device class.
	 *
	 * @param device the device class
	 */
	private void generate(final TypeElement device) {

		final var packageName = packageName(device);
		final var className = className(device);
		final var qualifiedName = qualifiedName(packageName, className);
		final var deviceReference = typeReference(device, packageName);
		final var deviceSource = ElementNames.qualifiedName(device);

		final var members = EntityScanner.scan(device);
		final var entities = EntityConstants.of(device, members);
		final var source = MetamodelSource.of(
			packageName,
			className,
			deviceReference,
			deviceSource,
			entities);

		try {
			write(device, qualifiedName, source);
		} catch (final IOException e) {
			error(device, qualifiedName, e);
		}
	}

	/**
	 * Returns the element utilities of javac.
	 *
	 * @return The element utilities
	 */
	private Elements elements() {
		return processingEnv.getElementUtils();
	}

	/**
	 * Writes a source file, so javac compiles it in the next round.
	 *
	 * @param device the device class, the origin of the file
	 * @param qualifiedName the qualified name of the class in the file
	 * @param source the source code
	 * @throws IOException when the file cannot be created or written
	 */
	private void write(
		final TypeElement device,
		final String qualifiedName,
		final String source) throws IOException {

		final var file = processingEnv
			.getFiler()
			.createSourceFile(qualifiedName, device);

		try (final var writer = file.openWriter()) {
			writer.write(source);
		}
	}

	/**
	 * Reports that the metamodel cannot be written.
	 *
	 * @param device the device class
	 * @param qualifiedName the qualified name of the metamodel class
	 * @param e the cause
	 */
	private void error(final TypeElement device, final String qualifiedName, final IOException e) {

		final var cause = e.getMessage();
		final var message = "Cannot write the metamodel %s - %s".formatted(qualifiedName, cause);

		processingEnv
			.getMessager()
			.printMessage(ERROR, message, device);
	}

	/**
	 * Returns the package of a device.
	 *
	 * @param device the device class
	 * @return The package name, empty for the unnamed package
	 */
	private String packageName(final TypeElement device) {
		return elements()
			.getPackageOf(device)
			.getQualifiedName()
			.toString();
	}

	/**
	 * Returns the simple name of the metamodel class. A nested device class gets the names of all
	 * its enclosing classes, so {@code Tank} in {@code Garden} gives {@code GardenTankMeta}. The
	 * metamodel class is always a top-level class in the package of the device.
	 *
	 * @param device the device class
	 * @return The class name, for example {@code BeczkochronMeta}
	 */
	private static String className(final TypeElement device) {

		final var names = new ArrayDeque<String>();

		Element current = device;

		while (current instanceof TypeElement) {

			final var name = current
				.getSimpleName()
				.toString();

			names.push(name);
			current = current.getEnclosingElement();
		}

		return String.join("", names) + SUFFIX;
	}

	/**
	 * Returns the qualified name of the metamodel class.
	 *
	 * @param packageName the package name, empty for the unnamed package
	 * @param className the simple name of the class
	 * @return The qualified name, for example {@code pl.beczkochron.BeczkochronMeta}
	 */
	private static String qualifiedName(final String packageName, final String className) {

		if (isEmpty(packageName)) {
			return className;
		}

		return packageName + "." + className;
	}
}
