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

package org.springframework.ws.server.endpoint.interceptor;

import org.junit.jupiter.api.Test;

import org.springframework.aop.framework.ProxyFactory;
import org.springframework.ws.server.EndpointInterceptor;
import org.springframework.ws.server.test.OrderedEndpointInterceptor;
import org.springframework.ws.soap.security.AbstractWsSecurityInterceptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Tests for {@link DelegatingSmartEndpointInterceptor}.
 *
 */
class DelegatingSmartEndpointInterceptorTest {

	@Test
	void orderIsSetToDefaultIfTargetDoesNotImplementOrdered() {
		EndpointInterceptor endpointInterceptor = mock(EndpointInterceptor.class);
		DelegatingSmartEndpointInterceptor interceptor = new DelegatingSmartEndpointInterceptor(endpointInterceptor);
		assertThat(interceptor.getOrder()).isEqualTo(DelegatingSmartEndpointInterceptor.DEFAULT_ORDER);
	}

	@Test
	void orderIsSetToTargetValueIfTargetImplementsOrdered() {
		EndpointInterceptor endpointInterceptor = OrderedEndpointInterceptor.mockInterceptor(42);
		DelegatingSmartEndpointInterceptor interceptor = new DelegatingSmartEndpointInterceptor(endpointInterceptor);
		assertThat(interceptor.getOrder()).isEqualTo(42);
	}

	@Test
	void orderIsSetToWsSecurityOrderIfTargetIsAWsSecurityInterceptorWithoutOrder() {
		EndpointInterceptor endpointInterceptor = new StubWsSecurityInterceptor();
		DelegatingSmartEndpointInterceptor interceptor = new DelegatingSmartEndpointInterceptor(endpointInterceptor);
		assertThat(interceptor.getOrder()).isEqualTo(DelegatingSmartEndpointInterceptor.WS_SECURITY_ORDER)
			.isEqualTo(-200);
	}

	@Test
	void wsSecurityInterceptorIsRecognisedThroughAProxy() {
		EndpointInterceptor endpointInterceptor = (EndpointInterceptor) new ProxyFactory(new StubWsSecurityInterceptor())
			.getProxy();
		assertThat(DelegatingSmartEndpointInterceptor.isWsSecurityInterceptor(endpointInterceptor)).isTrue();
		assertThat(new DelegatingSmartEndpointInterceptor(endpointInterceptor).getOrder())
			.isEqualTo(DelegatingSmartEndpointInterceptor.WS_SECURITY_ORDER);
	}

	@Test
	void otherInterceptorsAreNotWsSecurityInterceptors() {
		assertThat(DelegatingSmartEndpointInterceptor.isWsSecurityInterceptor(mock(EndpointInterceptor.class))).isFalse();
		assertThat(DelegatingSmartEndpointInterceptor.isWsSecurityInterceptor(new Object())).isFalse();
	}

	private static final class StubWsSecurityInterceptor extends AbstractWsSecurityInterceptor {

	}

}
