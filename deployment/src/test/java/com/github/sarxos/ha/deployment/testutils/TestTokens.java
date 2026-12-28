package com.github.sarxos.ha.deployment.testutils;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;


/**
 * Signs bearer tokens for tests of {@code quarkus-smallrye-jwt}. The key pair is new in every run,
 * so the repository holds no private key.
 */
public final class TestTokens {

	/**
	 * Issuer of the tokens, the value for {@code mp.jwt.verify.issuer}.
	 */
	public static final String ISSUER = "https://issuer.example.com";

	/**
	 * Time for which a token is valid, longer than any test.
	 */
	private static final Duration VALIDITY = Duration.ofHours(1);

	/**
	 * Encoder of the parts of a token.
	 */
	private static final Base64.Encoder BASE64_URL = Base64
		.getUrlEncoder()
		.withoutPadding();

	/**
	 * Key pair that signs the tokens and checks them.
	 */
	private static final KeyPair KEYS = generateKeys();

	/**
	 * Not used, the class has only static methods.
	 */
	private TestTokens() {
		// noop
	}

	/**
	 * Returns the public key, the value for {@code mp.jwt.verify.publickey}.
	 *
	 * @return Public key in Base64
	 */
	public static String publicKey() {

		final var key = KEYS
			.getPublic()
			.getEncoded();

		return Base64
			.getEncoder()
			.encodeToString(key);
	}

	/**
	 * Signs a token of a user.
	 *
	 * @param user the name of the user
	 * @return Token, without the word {@code Bearer}
	 * @throws GeneralSecurityException when the JDK cannot sign with the key
	 */
	public static String tokenOf(final String user) throws GeneralSecurityException {

		final var now = Instant.now();
		final var issuedAt = now.getEpochSecond();
		final var expiresAt = now
			.plus(VALIDITY)
			.getEpochSecond();

		final var header = encode("""
			{
				"alg": "RS256",
				"typ": "JWT"
			}
			""");

		final var claims = encode("""
			{
				"iss": "%s",
				"upn": "%s",
				"iat": %s,
				"exp": %s
			}
			""".formatted(ISSUER, user, issuedAt, expiresAt));

		final var content = header + "." + claims;
		final var signature = Signature.getInstance("SHA256withRSA");

		signature.initSign(KEYS.getPrivate());
		signature.update(content.getBytes(UTF_8));

		return content + "." + BASE64_URL.encodeToString(signature.sign());
	}

	/**
	 * Encodes a part of a token.
	 *
	 * @param json the content of the part
	 * @return Content in Base64 for URLs
	 */
	private static String encode(final String json) {
		return BASE64_URL.encodeToString(json.getBytes(UTF_8));
	}

	/**
	 * Generates the key pair.
	 *
	 * @return RSA key pair
	 */
	private static KeyPair generateKeys() {
		try {

			final var generator = KeyPairGenerator.getInstance("RSA");

			generator.initialize(2048);

			return generator.generateKeyPair();

		} catch (final GeneralSecurityException e) {
			throw new IllegalStateException("The JDK cannot generate an RSA key pair", e);
		}
	}
}
