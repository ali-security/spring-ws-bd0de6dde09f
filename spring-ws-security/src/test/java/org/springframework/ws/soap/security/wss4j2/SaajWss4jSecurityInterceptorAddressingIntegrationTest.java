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

package org.springframework.ws.soap.security.wss4j2;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.w3c.dom.Document;

import org.springframework.context.support.StaticApplicationContext;
import org.springframework.ws.WebServiceMessage;
import org.springframework.ws.context.DefaultMessageContext;
import org.springframework.ws.context.MessageContext;
import org.springframework.ws.server.EndpointAdapter;
import org.springframework.ws.server.EndpointInterceptor;
import org.springframework.ws.server.MessageDispatcher;
import org.springframework.ws.soap.SoapMessage;
import org.springframework.ws.soap.addressing.server.test.TestAddressingEndpointMapping;
import org.springframework.ws.transport.WebServiceConnection;
import org.springframework.ws.transport.WebServiceMessageSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Integration test using {@link Wss4jSecurityInterceptor} with out-of-band replies
 *
 */
class SaajWss4jSecurityInterceptorAddressingIntegrationTest extends Wss4jTestCase {

	private static final String TIMESTAMP_XPATH = "/SOAP-ENV:Envelope/SOAP-ENV:Header/wsse:Security/wsu:Timestamp";

	@Test
	void outOfBandReplyIsSecuredByWss4jInterceptor() throws Exception {
		URI replyTo = new URI("http://example.com/business/client1");
		WebServiceConnection connection = mock(WebServiceConnection.class);
		AcceptingMessageSender sender = new AcceptingMessageSender(replyTo, connection);

		MessageContext messageContext = dispatch(sender);

		ArgumentCaptor<WebServiceMessage> sent = ArgumentCaptor.forClass(WebServiceMessage.class);
		verify(connection).send(sent.capture());
		verify(connection).close();
		assertThat(sender.connections).containsExactly(replyTo);

		Document sentDocument = getDocument((SoapMessage) sent.getValue());
		assertXpathExists("WS-Security timestamp not applied to out-of-band reply", TIMESTAMP_XPATH, sentDocument);
		assertThat(messageContext.hasResponse()).isFalse();
	}

	@Test
	void inBandFallbackReplyIsSecuredByWss4jInterceptor() throws Exception {
		WebServiceConnection connection = mock(WebServiceConnection.class);
		AcceptingMessageSender sender = new AcceptingMessageSender(new URI("http://replies.example.com/collect"),
				connection);

		MessageContext messageContext = dispatch(sender);

		verify(connection, never()).send(any());
		assertThat(sender.connections).isEmpty();
		assertThat(messageContext.hasResponse()).isTrue();

		Document responseDocument = getDocument((SoapMessage) messageContext.getResponse());
		assertXpathExists("WS-Security timestamp not applied to in-band reply", TIMESTAMP_XPATH, responseDocument);
	}

	private MessageContext dispatch(WebServiceMessageSender sender) throws Exception {
		Wss4jSecurityInterceptor securityInterceptor = new Wss4jSecurityInterceptor();
		securityInterceptor.setValidateRequest(false);
		securityInterceptor.setSecurementActions("Timestamp");
		securityInterceptor.afterPropertiesSet();

		TestAddressingEndpointMapping mapping = TestAddressingEndpointMapping.create(new StaticApplicationContext(),
				(config) -> {
					config.setPreInterceptors(new EndpointInterceptor[] { securityInterceptor });
					config.setMessageSenders(new WebServiceMessageSender[] { sender });
				});

		MessageDispatcher dispatcher = new MessageDispatcher();
		dispatcher.setEndpointMappings(Collections.singletonList(mapping));
		dispatcher.setEndpointAdapters(Collections.singletonList(new ResponseProducingEndpointAdapter()));

		SoapMessage request = loadSaaj11Message("addressing-request.xml");
		MessageContext messageContext = new DefaultMessageContext(request, getSoap11MessageFactory());
		dispatcher.receive(messageContext);
		return messageContext;
	}

	private static final class ResponseProducingEndpointAdapter implements EndpointAdapter {

		@Override
		public boolean supports(Object endpoint) {
			return true;
		}

		@Override
		public void invoke(MessageContext messageContext, Object endpoint) {
			messageContext.getResponse();
		}

	}

	/**
	 * {@link WebServiceMessageSender} that validates remote destinations, and only accepts a single URI.
	 */
	private static final class AcceptingMessageSender implements WebServiceMessageSender {

		private final URI acceptedUri;

		private final WebServiceConnection connection;

		private final List<URI> connections = new ArrayList<>();

		AcceptingMessageSender(URI acceptedUri, WebServiceConnection connection) {
			this.acceptedUri = acceptedUri;
			this.connection = connection;
		}

		@Override
		public WebServiceConnection createConnection(URI uri) {
			this.connections.add(uri);
			return this.connection;
		}

		@Override
		public boolean supports(URI uri) {
			return this.acceptedUri.equals(uri);
		}

		@Override
		public boolean supports(URI uri, UriSource uriSource) {
			return this.acceptedUri.equals(uri);
		}

		@Override
		public boolean supportsRemoteDestinations() {
			return true;
		}

	}

}
