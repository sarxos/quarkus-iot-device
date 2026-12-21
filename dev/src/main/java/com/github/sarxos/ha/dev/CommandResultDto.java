package com.github.sarxos.ha.dev;


/**
 * Result of a command sent with {@link HaJsonRpcService#command(String, String, String)}.
 * <p>
 * The JSON names are the names of the record components, because the JSON-RPC serializer of Quarkus
 * does not read {@code @JsonProperty}. It leaves out a component with {@code null}.
 *
 * @author Bartosz Firyn (sarxos)
 * @param accepted whether the command was not rejected - it took effect, or it waits
 * @param queued whether the command waits until the device is ready, for example until its values
 *        are restored after a restart. It takes effect later, or it is rejected later with a warning
 *        in the log.
 * @param reason why the command was rejected, {@code null} when accepted
 */
public record CommandResultDto(
	boolean accepted,
	boolean queued,
	String reason) {}
