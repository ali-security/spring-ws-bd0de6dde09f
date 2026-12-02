/*
 * Copyright 2005-2026 the original author or authors.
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

package org.springframework.ws.client.support.interceptor;

import static org.assertj.core.api.Assertions.*;
import static org.easymock.EasyMock.*;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ws.MockWebServiceMessage;
import org.springframework.ws.MockWebServiceMessageFactory;
import org.springframework.ws.WebServiceMessage;
import org.springframework.ws.WebServiceMessageFactory;
import org.springframework.ws.client.core.WebServiceMessageExtractor;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.context.MessageContext;
import org.springframework.ws.transport.FaultAwareWebServiceConnection;
import org.springframework.ws.transport.WebServiceConnection;
import org.springframework.ws.transport.WebServiceMessageSender;

/**
 * Tests that a response rejected by {@link PayloadValidatingInterceptor} is not handed to the caller of a
 * {@link WebServiceTemplate}.
 */
public class ClientResponseValidationTest {

	private final List<String> calls = new ArrayList<>();

	@Test
	public void invalidResponseIsNotExtracted() throws Exception {

		WebServiceTemplate template = createTemplate("invalidMessage.xml");

		assertThatExceptionOfType(WebServiceValidationException.class)
				.isThrownBy(() -> template.sendAndReceive(message -> {}, new RecordingExtractor()))
				.withMessageContaining("XML validation error on response");
		assertThat(calls).doesNotContain("extractData");
	}

	@Test
	public void validResponseIsExtracted() throws Exception {

		WebServiceTemplate template = createTemplate("validMessage.xml");

		template.sendAndReceive(message -> {}, new RecordingExtractor());

		assertThat(calls).contains("outer.handleResponse", "extractData");
	}

	private WebServiceTemplate createTemplate(String responsePayload) throws Exception {

		MockWebServiceMessageFactory messageFactory = new MockWebServiceMessageFactory();
		MockWebServiceMessage response = new MockWebServiceMessage();
		response.setPayload(new ClassPathResource(responsePayload, getClass()));

		URI uri = new URI("http://www.springframework.org/spring-ws");
		final FaultAwareWebServiceConnection connection = createNiceMock(FaultAwareWebServiceConnection.class);
		expect(connection.getUri()).andReturn(uri).anyTimes();
		expect(connection.receive(isA(WebServiceMessageFactory.class))).andReturn(response).anyTimes();
		replay(connection);

		WebServiceTemplate template = new WebServiceTemplate(messageFactory);
		template.setMessageSender(new WebServiceMessageSender() {

			@Override
			public WebServiceConnection createConnection(URI uri) {
				return connection;
			}

			@Override
			public boolean supports(URI uri) {
				return true;
			}

			@Override
			public boolean supports(URI uri, UriSource uriSource) {
				return true;
			}
		});
		template.setDefaultUri(uri.toString());

		// stands in for an interceptor configured before the validating one, such as a
		// security interceptor validating the response
		ClientInterceptor outer = new ClientInterceptorAdapter() {

			@Override
			public boolean handleResponse(MessageContext messageContext) {
				calls.add("outer.handleResponse");
				return true;
			}
		};

		PayloadValidatingInterceptor validating = new PayloadValidatingInterceptor();
		validating.setSchema(new ClassPathResource("schema.xsd", getClass()));
		validating.setValidateRequest(false);
		validating.setValidateResponse(true);
		validating.afterPropertiesSet();

		template.setInterceptors(new ClientInterceptor[] { outer, validating });
		return template;
	}

	private final class RecordingExtractor implements WebServiceMessageExtractor<Object> {

		@Override
		public Object extractData(WebServiceMessage message) {
			calls.add("extractData");
			return message;
		}
	}
}
