/*
 * Copyright 2005-2022 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.springframework.ws.transport.http;

import java.net.URI;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.util.Assert;
import org.springframework.ws.transport.WebServiceMessageSender;

/**
 * Abstract base class for {@link WebServiceMessageSender} implementations that use HTTP.
 * <p>
 * Any {@code http:} or {@code https:} URI supplied by the application is accepted. A URI supplied by a
 * {@linkplain UriSource#REMOTE remote} peer, such as a WS-Addressing {@code ReplyTo} or {@code FaultTo} address, is
 * only accepted when a {@link DestinationPolicy DestinationPolicy} accepts it; without a policy, every remote
 * destination is rejected. {@link HttpDestinationPolicies#allowedHosts(String...)} can be used to state the hosts that
 * remote destinations may target. For more advanced or constrained scenarios, implement
 * {@link DestinationPolicy DestinationPolicy} directly.
 *
 * @author Arjen Poutsma
 * @since 1.0.0
 */
public abstract class AbstractHttpWebServiceMessageSender implements WebServiceMessageSender {

	/**
	 * Logger available to subclasses.
	 */
	protected final Log logger = LogFactory.getLog(getClass());

	private final Predicate<URI> supportedUriFilter;

	private DestinationPolicy<HttpDestinationDescriptor> destinationPolicy;

	private final DestinationPolicy<HttpDestinationDescriptor> fallbackDestinationPolicy = new FallbackDestinationPolicy();

	private boolean acceptGzipEncoding = true;

	/**
	 * Create an instance that accepts {@code http:} and {@code https:} URIs.
	 */
	public AbstractHttpWebServiceMessageSender() {
		this((uri) -> uri.getScheme().equals(HttpTransportConstants.HTTP_URI_SCHEME)
				|| uri.getScheme().equals(HttpTransportConstants.HTTPS_URI_SCHEME));
	}

	/**
	 * Create an instance with the URI filter to apply to accept a given URI.
	 *
	 * @param supportedUriFilter the predicate to apply to a URI to test if it is supported by the instance
	 */
	protected AbstractHttpWebServiceMessageSender(Predicate<URI> supportedUriFilter) {
		Assert.notNull(supportedUriFilter, "'supportedUriFilter' must not be null");
		this.supportedUriFilter = supportedUriFilter;
	}

	/**
	 * Return whether to accept GZIP encoding, that is, whether to send the HTTP {@code Accept-Encoding} header with
	 * {@code gzip} as value.
	 */
	public boolean isAcceptGzipEncoding() {
		return acceptGzipEncoding;
	}

	/**
	 * Set whether to accept GZIP encoding, that is, whether to send the HTTP {@code Accept-Encoding} header with
	 * {@code gzip} as value.
	 * <p>
	 * Default is {@code true}. Turn this flag off if you do not want GZIP response compression even if enabled on the
	 * HTTP server.
	 */
	public void setAcceptGzipEncoding(boolean acceptGzipEncoding) {
		this.acceptGzipEncoding = acceptGzipEncoding;
	}

	/**
	 * Set the {@link DestinationPolicy} that decides which destinations this sender may open a connection to.
	 * <p>
	 * A policy is required to send to a {@link UriSource#REMOTE} destination, such as a WS-Addressing {@code ReplyTo}
	 * or {@code FaultTo} address: when none is configured, every remote destination is rejected.
	 *
	 * @param destinationPolicy the policy to apply
	 */
	public void setDestinationPolicy(DestinationPolicy<HttpDestinationDescriptor> destinationPolicy) {
		this.destinationPolicy = destinationPolicy;
	}

	/**
	 * Return the configured {@link DestinationPolicy} or {@code null} if none is set.
	 *
	 * @return the custom destination policy or {@code null} if none is set.
	 */
	protected DestinationPolicy<HttpDestinationDescriptor> getDestinationPolicy() {
		return this.destinationPolicy;
	}

	@Override
	public boolean supportsRemoteDestinations() {
		return this.destinationPolicy != null;
	}

	@Override
	public boolean supports(URI uri) {
		return this.supportedUriFilter.test(uri);
	}

	@Override
	public boolean supports(URI uri, UriSource uriSource) {
		if (!supports(uri)) {
			return false;
		}
		DestinationPolicy<HttpDestinationDescriptor> destinationPolicyToUse = (this.destinationPolicy != null)
				? this.destinationPolicy : this.fallbackDestinationPolicy;
		return destinationPolicyToUse.accept(createDescriptor(uri, uriSource));
	}

	/**
	 * Create a {@link HttpDestinationDescriptor} for the given {@code uri} and {@code uriSource}.
	 *
	 * @param uri the URI to check
	 * @param uriSource the source of the URI
	 * @return a suitable descriptor
	 */
	protected HttpDestinationDescriptor createDescriptor(URI uri, UriSource uriSource) {
		return HttpDestinationDescriptor.of(uri, uriSource);
	}

	private final class FallbackDestinationPolicy implements DestinationPolicy<HttpDestinationDescriptor> {

		private final AtomicBoolean missingDestinationPolicyLogged = new AtomicBoolean();

		@Override
		public boolean accept(HttpDestinationDescriptor descriptor) {
			if (descriptor.uriSource() == UriSource.REMOTE) {
				logMissingDestinationPolicy(descriptor.uri());
				return false;
			}
			return true;
		}

		private void logMissingDestinationPolicy(URI uri) {
			Log loggerToUse = AbstractHttpWebServiceMessageSender.this.logger;
			String senderClassName = AbstractHttpWebServiceMessageSender.this.getClass().getName();
			if (this.missingDestinationPolicyLogged.compareAndSet(false, true)) {
				loggerToUse.warn("Rejected remote destination [" + uri + "]: no DestinationPolicy is configured on "
						+ senderClassName + ", so every destination supplied by a remote peer is rejected. "
						+ "Call setDestinationPolicy with an explicit allowlist of the destinations that out-of-band "
						+ "replies may target. Further rejections are logged at debug level.");
			}
			else if (loggerToUse.isDebugEnabled()) {
				loggerToUse.debug("Rejected remote destination [" + uri + "]: no DestinationPolicy is configured on "
						+ senderClassName);
			}
		}

	}

}
