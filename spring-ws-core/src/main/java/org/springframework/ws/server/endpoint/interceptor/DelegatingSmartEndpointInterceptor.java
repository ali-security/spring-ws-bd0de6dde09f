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

package org.springframework.ws.server.endpoint.interceptor;

import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.core.Ordered;
import org.springframework.util.Assert;
import org.springframework.ws.WebServiceMessage;
import org.springframework.ws.context.MessageContext;
import org.springframework.ws.server.EndpointInterceptor;
import org.springframework.ws.server.SmartEndpointInterceptor;

/**
 * Implementation of the {@link SmartEndpointInterceptor} interface that delegates to a delegate
 * {@link EndpointInterceptor}.
 * <p>
 * If the target {@link EndpointInterceptor} does not implement {@link Ordered}, a default order is applied
 * ({@value #DEFAULT_ORDER}), or {@value #WS_SECURITY_ORDER} if the target is a WS-Security interceptor.
 *
 * @author Arjen Poutsma
 * @author Stephane Nicoll
 * @since 2.0
 */
public class DelegatingSmartEndpointInterceptor implements SmartEndpointInterceptor, Ordered {

	/**
	 * Default order for {@link SmartEndpointInterceptor} instances managed by this class that do not implement
	 * {@link Ordered} themselves.
	 *
	 * @since 3.1.9
	 */
	public static final int DEFAULT_ORDER = 100;

	/**
	 * Order applied to a WS-Security interceptor, a subclass of
	 * {@code org.springframework.ws.soap.security.AbstractWsSecurityInterceptor}, that does not implement
	 * {@link Ordered} itself. The {@code spring-ws-security} jar in use then lacks the ordering that the CVE-2026-40999
	 * fix gives that class, so it is applied here, in {@code spring-ws-core}. WS-Security therefore runs before the
	 * WS-Addressing interceptor (order {@code 0}).
	 */
	public static final int WS_SECURITY_ORDER = -200;

	private static final String WS_SECURITY_INTERCEPTOR_CLASS_NAME = "org.springframework.ws.soap.security.AbstractWsSecurityInterceptor";

	private final EndpointInterceptor delegate;

	/**
	 * Creates a new instance of the {@code DelegatingSmartEndpointInterceptor} with the given delegate.
	 *
	 * @param delegate the endpoint interceptor to delegate to.
	 */
	public DelegatingSmartEndpointInterceptor(EndpointInterceptor delegate) {
		Assert.notNull(delegate, "'delegate' must not be null");
		this.delegate = delegate;
	}

	/**
	 * Returns the delegate.
	 *
	 * @return the delegate
	 */
	public EndpointInterceptor getDelegate() {
		return delegate;
	}

	@Override
	public int getOrder() {
		if (this.delegate instanceof Ordered) {
			return ((Ordered) this.delegate).getOrder();
		}
		if (isWsSecurityInterceptor(this.delegate)) {
			return WS_SECURITY_ORDER;
		}
		return DEFAULT_ORDER;
	}

	/**
	 * Returns whether the given interceptor is a WS-Security interceptor, that is an instance of a subclass of
	 * {@code org.springframework.ws.soap.security.AbstractWsSecurityInterceptor}. The class is recognised by name, so
	 * that {@code spring-ws-core} needs no dependency on {@code spring-ws-security}.
	 *
	 * @param interceptor the interceptor to check, possibly a Spring AOP proxy
	 * @return {@code true} if the interceptor is a WS-Security interceptor
	 */
	public static boolean isWsSecurityInterceptor(Object interceptor) {
		Class<?> interceptorClass = AopProxyUtils.ultimateTargetClass(interceptor);
		while (interceptorClass != null) {
			if (WS_SECURITY_INTERCEPTOR_CLASS_NAME.equals(interceptorClass.getName())) {
				return true;
			}
			interceptorClass = interceptorClass.getSuperclass();
		}
		return false;
	}

	/**
	 * {@inheritDoc}
	 * <p>
	 * This implementation delegates to {@link #shouldIntercept(WebServiceMessage, Object)}.
	 */
	@Override
	public boolean shouldIntercept(MessageContext messageContext, Object endpoint) {
		WebServiceMessage request = messageContext.getRequest();
		return request != null && shouldIntercept(request, endpoint);
	}

	/**
	 * Indicates whether this interceptor should intercept the given request message.
	 * <p>
	 * This implementation always returns {@code true}.
	 *
	 * @param request the request message
	 * @param endpoint chosen endpoint to invoke
	 * @return {@code true} to indicate that this interceptor applies; {@code false} otherwise
	 */
	protected boolean shouldIntercept(WebServiceMessage request, Object endpoint) {
		return true;
	}

	@Override
	public boolean handleRequest(MessageContext messageContext, Object endpoint) throws Exception {
		return getDelegate().handleRequest(messageContext, endpoint);
	}

	@Override
	public boolean handleResponse(MessageContext messageContext, Object endpoint) throws Exception {
		return getDelegate().handleResponse(messageContext, endpoint);
	}

	@Override
	public boolean handleFault(MessageContext messageContext, Object endpoint) throws Exception {
		return getDelegate().handleFault(messageContext, endpoint);
	}

	@Override
	public void afterCompletion(MessageContext messageContext, Object endpoint, Exception ex) throws Exception {
		getDelegate().afterCompletion(messageContext, endpoint, ex);
	}
}
