/*
 * Copyright 2005-present the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.springframework.ws.transport.http;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.util.function.Predicate;

import org.junit.jupiter.api.Test;

import org.springframework.ws.transport.WebServiceConnection;
import org.springframework.ws.transport.WebServiceMessageSender.DestinationPolicy;
import org.springframework.ws.transport.WebServiceMessageSender.UriSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link AbstractHttpWebServiceMessageSender}.
 *
 */
class AbstractHttpWebServiceMessageSenderTest {

	private static final String[] HTTP_URIS = { "https://example.com/path", "http://127.0.0.1:8080/x" };

	// Destinations a remote peer could use to reach internal services (cloud metadata, loopback, private ranges)
	private static final String[] SSRF_URIS = { "http://169.254.169.254/latest/api/token",
			"http://2852039166/latest/api/token", "http://0xA9FEA9FE/latest/api/token", "http://127.0.0.1:8080/x",
			"http://localhost/x", "http://[::1]/x", "http://10.0.0.1/x", "http://192.168.0.1/x",
			"http://internal.example.com/x" };

	private final AbstractHttpWebServiceMessageSender sender = new TestAbstractHttpWebServiceMessageSender();

	@Test
	void applicationAllowsAnyHttpUri() {
		for (String candidate : HTTP_URIS) {
			assertThat(this.sender.supports(URI.create(candidate), UriSource.APPLICATION)).as(candidate).isTrue();
		}
	}

	@Test
	void remoteRejectsAnyHttpUriWithoutPolicy() {
		for (String candidate : HTTP_URIS) {
			assertThat(this.sender.supports(URI.create(candidate), UriSource.REMOTE)).as(candidate).isFalse();
		}
	}

	@Test
	void remoteRejectsInternalDestinationsWithoutPolicy() {
		for (String candidate : SSRF_URIS) {
			assertThat(this.sender.supports(URI.create(candidate), UriSource.REMOTE)).as(candidate).isFalse();
		}
	}

	@Test
	void remoteRejectsInternalDestinationsNotAllowedByHostPolicy() {
		this.sender.setDestinationPolicy(HttpDestinationPolicies.allowedHosts("replies.example.org"));
		for (String candidate : SSRF_URIS) {
			assertThat(this.sender.supports(URI.create(candidate), UriSource.REMOTE)).as(candidate).isFalse();
		}
		assertThat(this.sender.supports(URI.create("https://replies.example.org/x"), UriSource.REMOTE)).isTrue();
	}

	@Test
	void legacySupportsAcceptsAnyHttpUri() {
		for (String candidate : HTTP_URIS) {
			assertThat(this.sender.supports(URI.create(candidate))).as(candidate).isTrue();
		}
	}

	@Test
	void supportsRemoteDestinationsIsFalseByDefault() {
		assertThat(this.sender.supportsRemoteDestinations()).isFalse();
	}

	@Test
	void supportsRemoteDestinationsIsTrueWhenDestinationPolicyIsConfigured() {
		this.sender.setDestinationPolicy((descriptor) -> false);
		assertThat(this.sender.supportsRemoteDestinations()).isTrue();
	}

	@Test
	void getDestinationPolicyReturnsNullByDefault() {
		assertThat(this.sender.getDestinationPolicy()).isNull();
	}

	@Test
	void getDestinationPolicyReturnsDestinationPolicyWhenConfigured() {
		DestinationPolicy<HttpDestinationDescriptor> destinationPolicy = (descriptor) -> false;
		this.sender.setDestinationPolicy(destinationPolicy);
		assertThat(this.sender.getDestinationPolicy()).isSameAs(destinationPolicy);
	}

	@Test
	void rejectsNonHttpScheme() {
		assertThat(this.sender.supports(URI.create("file:///etc/passwd"), UriSource.REMOTE)).isFalse();
		assertThat(this.sender.supports(URI.create("file:///etc/passwd"), UriSource.APPLICATION)).isFalse();
	}

	@Test
	void supportedUriFilterIsAppliedBeforePolicy() {
		TestAbstractHttpWebServiceMessageSender customSender = new TestAbstractHttpWebServiceMessageSender(
				(candidate) -> "https".equalsIgnoreCase(candidate.getScheme()));
		customSender.setDestinationPolicy((descriptor) -> true);
		assertThat(customSender.supports(URI.create("http://example.org/x"), UriSource.APPLICATION)).isFalse();
		assertThat(customSender.supports(URI.create("https://example.org/x"), UriSource.APPLICATION)).isTrue();
	}

	@Test
	void remoteUsesConfiguredPolicy() {
		this.sender.setDestinationPolicy(
				(descriptor) -> "example.org".equals(descriptor.uri().getHost()) && descriptor.uri().getPort() == 8443);
		assertThat(this.sender.supports(URI.create("https://example.org:8443/x"), UriSource.REMOTE)).isTrue();
		assertThat(this.sender.supports(URI.create("https://example.org/x"), UriSource.REMOTE)).isFalse();
		assertThat(this.sender.supports(URI.create("https://example.com:8443/x"), UriSource.REMOTE)).isFalse();
	}

	@Test
	void policyIsConsultedForApplicationUriAsWell() {
		this.sender.setDestinationPolicy((descriptor) -> descriptor.uriSource() == UriSource.REMOTE);
		assertThat(this.sender.supports(URI.create("https://example.org/x"), UriSource.APPLICATION)).isFalse();
		assertThat(this.sender.supports(URI.create("https://example.org/x"), UriSource.REMOTE)).isTrue();
	}

	@Test
	void policySeesUriWithoutHost() {
		this.sender.setDestinationPolicy((descriptor) -> descriptor.uri().getHost() == null);
		assertThat(this.sender.supports(URI.create("http:opaque"), UriSource.REMOTE)).isTrue();
	}

	static class TestAbstractHttpWebServiceMessageSender extends AbstractHttpWebServiceMessageSender {

		TestAbstractHttpWebServiceMessageSender(Predicate<URI> supportedUriFilter) {
			super(supportedUriFilter);
		}

		TestAbstractHttpWebServiceMessageSender() {
		}

		@Override
		public WebServiceConnection createConnection(URI uri) throws IOException {
			throw new UnsupportedEncodingException();
		}

	}

}
