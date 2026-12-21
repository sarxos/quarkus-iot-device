package com.github.sarxos.ha.deployment.testutils;

import java.util.Map;
import java.util.Set;

import io.quarkus.security.AuthenticationFailedException;
import io.quarkus.security.identity.AuthenticationRequestContext;
import io.quarkus.security.identity.IdentityProvider;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.identity.request.UsernamePasswordAuthenticationRequest;
import io.quarkus.security.runtime.QuarkusPrincipal;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;


/**
 * Login of test applications - two users with a password, checked by Basic login. A login
 * extension, for example {@code quarkus-elytron-security-properties-file}, adds such a bean in a
 * real application.
 */
@ApplicationScoped
public class TestUsers implements IdentityProvider<UsernamePasswordAuthenticationRequest> {

	/**
	 * User with the role {@code operator}.
	 */
	public static final String OPERATOR = "bobek";

	/**
	 * User without roles.
	 */
	public static final String GUEST = "mumin";

	/**
	 * Password of both users.
	 */
	public static final String PASSWORD = "secret";

	/**
	 * Roles of each user.
	 */
	private static final Map<String, Set<String>> ROLES = Map.of(
		OPERATOR, Set.of("operator"),
		GUEST, Set.of());

	/**
	 * Tells Quarkus Security which requests this provider checks.
	 *
	 * @return Request with a user name and a password
	 */
	@Override
	public Class<UsernamePasswordAuthenticationRequest> getRequestType() {
		return UsernamePasswordAuthenticationRequest.class;
	}

	/**
	 * Checks the user name and the password.
	 *
	 * @param request the user name and the password
	 * @param context the context of the login
	 * @return User with its roles, failure for an unknown user or a wrong password
	 */
	@Override
	public Uni<SecurityIdentity> authenticate(
		final UsernamePasswordAuthenticationRequest request,
		final AuthenticationRequestContext context) {

		final var user = request.getUsername();
		final var password = new String(request
			.getPassword()
			.getPassword());

		final var roles = ROLES.get(user);

		if (roles == null || !PASSWORD.equals(password)) {
			return Uni
				.createFrom()
				.failure(new AuthenticationFailedException());
		}

		final var principal = new QuarkusPrincipal(user);
		final SecurityIdentity identity = QuarkusSecurityIdentity
			.builder()
			.setPrincipal(principal)
			.addRoles(roles)
			.build();

		return Uni
			.createFrom()
			.item(identity);
	}
}
