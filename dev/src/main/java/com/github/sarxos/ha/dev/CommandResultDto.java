package com.github.sarxos.ha.dev;


/**
 * Result of a command sent with {@link HaJsonRpcService#command(String, String, String)}.
 * <p>
 * The JSON names are the names of the record components, because the JSON-RPC serializer of Quarkus
 * does not read {@code @JsonProperty}. It leaves out a component with {@code null}.
 *
 * @param accepted whether the command took effect
 * @param reason why the command was rejected, {@code null} when accepted
 */
public record CommandResultDto(
	boolean accepted,
	String reason) {}
