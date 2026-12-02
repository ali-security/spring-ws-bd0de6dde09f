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

package org.springframework.ws.soap.addressing.server;

import static org.assertj.core.api.Assertions.*;
import static org.easymock.EasyMock.*;

import java.net.URI;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.ws.context.DefaultMessageContext;
import org.springframework.ws.context.MessageContext;
import org.springframework.ws.soap.SoapHeaderElement;
import org.springframework.ws.soap.SoapMessage;
import org.springframework.ws.soap.addressing.AbstractWsAddressingTestCase;
import org.springframework.ws.soap.addressing.messageid.MessageIdStrategy;
import org.springframework.ws.soap.addressing.version.AddressingVersion;
import org.springframework.ws.soap.saaj.SaajSoapMessage;
import org.springframework.ws.soap.saaj.SaajSoapMessageFactory;
import org.springframework.ws.transport.WebServiceConnection;
import org.springframework.ws.transport.WebServiceMessageSender;
import org.springframework.ws.transport.WebServiceMessageSender.UriSource;
import org.springframework.ws.transport.http.AbstractHttpWebServiceMessageSender;

public abstract class AbstractAddressingInterceptorTestCase extends AbstractWsAddressingTestCase {

	protected AddressingEndpointInterceptor interceptor;

	protected MessageIdStrategy strategyMock;

	@BeforeEach
	public void createMocks() throws Exception {

		strategyMock = createMock(MessageIdStrategy.class);
		expect(strategyMock.isDuplicate(isA(URI.class))).andReturn(false).anyTimes();
		URI replyAction = new URI("urn:replyAction");
		URI faultAction = new URI("urn:faultAction");
		interceptor = new AddressingEndpointInterceptor(getVersion(), strategyMock, new WebServiceMessageSender[0],
				replyAction, faultAction);
	}

	@Test
	public void testUnderstands() throws Exception {

		SaajSoapMessage validRequest = loadSaajMessage(getTestPath() + "/valid.xml");
		Iterator<SoapHeaderElement> iterator = validRequest.getSoapHeader().examineAllHeaderElements();

		replay(strategyMock);

		while (iterator.hasNext()) {
			SoapHeaderElement headerElement = iterator.next();
			assertThat(interceptor.understands(headerElement)).isTrue();
		}

		verify(strategyMock);
	}

	@Test
	public void testValidRequest() throws Exception {

		SaajSoapMessage valid = loadSaajMessage(getTestPath() + "/valid.xml");
		MessageContext context = new DefaultMessageContext(valid, new SaajSoapMessageFactory(messageFactory));

		replay(strategyMock);

		boolean result = interceptor.handleRequest(context, null);

		assertThat(result).isTrue();
		assertThat(context.hasResponse()).isFalse();

		verify(strategyMock);
	}

	@Test
	public void testNoMessageId() throws Exception {

		SaajSoapMessage valid = loadSaajMessage(getTestPath() + "/request-no-message-id.xml");
		MessageContext context = new DefaultMessageContext(valid, new SaajSoapMessageFactory(messageFactory));

		replay(strategyMock);

		boolean result = interceptor.handleRequest(context, null);

		assertThat(result).isFalse();
		assertThat(context.hasResponse()).isTrue();

		SaajSoapMessage expectedResponse = loadSaajMessage(getTestPath() + "/response-no-message-id.xml");

		assertXMLSimilar(expectedResponse, (SaajSoapMessage) context.getResponse());

		verify(strategyMock);
	}

	@Test
	public void testNoReplyTo() throws Exception {

		SaajSoapMessage valid = loadSaajMessage(getTestPath() + "/request-no-reply-to.xml");
		MessageContext context = new DefaultMessageContext(valid, new SaajSoapMessageFactory(messageFactory));
		URI messageId = new URI("uid:1234");

		expect(strategyMock.newMessageId((SoapMessage) context.getResponse())).andReturn(messageId);
		replay(strategyMock);

		boolean result = interceptor.handleResponse(context, null);

		assertThat(result).isTrue();
		assertThat(context.hasResponse()).isTrue();

		SaajSoapMessage expectedResponse = loadSaajMessage(getTestPath() + "/response-anonymous.xml");

		assertXMLNotSimilar(expectedResponse, (SaajSoapMessage) context.getResponse());

		verify(strategyMock);
	}

	@Test
	public void testAnonymousReplyTo() throws Exception {

		SaajSoapMessage valid = loadSaajMessage(getTestPath() + "/request-anonymous.xml");
		MessageContext context = new DefaultMessageContext(valid, new SaajSoapMessageFactory(messageFactory));
		URI messageId = new URI("uid:1234");

		expect(strategyMock.newMessageId((SoapMessage) context.getResponse())).andReturn(messageId);
		replay(strategyMock);

		boolean result = interceptor.handleResponse(context, null);

		assertThat(result).isTrue();

		SaajSoapMessage expectedResponse = loadSaajMessage(getTestPath() + "/response-anonymous.xml");

		assertXMLNotSimilar(expectedResponse, (SaajSoapMessage) context.getResponse());

		verify(strategyMock);
	}

	@Test
	public void testNoneReplyTo() throws Exception {

		SaajSoapMessage valid = loadSaajMessage(getTestPath() + "/request-none.xml");
		MessageContext context = new DefaultMessageContext(valid, new SaajSoapMessageFactory(messageFactory));
		replay(strategyMock);
		boolean result = interceptor.handleResponse(context, null);

		assertThat(result).isFalse();
		assertThat(context.hasResponse()).isFalse();

		verify(strategyMock);
	}

	@Test
	public void testFaultTo() throws Exception {

		SaajSoapMessage valid = loadSaajMessage(getTestPath() + "/request-fault-to.xml");
		MessageContext context = new DefaultMessageContext(valid, new SaajSoapMessageFactory(messageFactory));
		SaajSoapMessage response = (SaajSoapMessage) context.getResponse();
		response.getSoapBody().addServerOrReceiverFault("Error", Locale.ENGLISH);
		URI messageId = new URI("uid:1234");

		expect(strategyMock.newMessageId((SoapMessage) context.getResponse())).andReturn(messageId);

		replay(strategyMock);

		boolean result = interceptor.handleFault(context, null);

		assertThat(result).isTrue();

		SaajSoapMessage expectedResponse = loadSaajMessage(getTestPath() + "/response-fault-to.xml");

		assertXMLNotSimilar(expectedResponse, (SaajSoapMessage) context.getResponse());

		verify(strategyMock);
	}

	@Test
	public void testOutOfBandReplyTo() throws Exception {

		WebServiceMessageSender senderMock = createMock(WebServiceMessageSender.class);

		URI replyAction = new URI("urn:replyAction");
		URI faultAction = new URI("urn:replyAction");
		interceptor = new AddressingEndpointInterceptor(getVersion(), strategyMock,
				new WebServiceMessageSender[] { senderMock }, replyAction, faultAction);

		WebServiceConnection connectionMock = createMock(WebServiceConnection.class);

		SaajSoapMessage valid = loadSaajMessage(getTestPath() + "/valid.xml");
		MessageContext context = new DefaultMessageContext(valid, new SaajSoapMessageFactory(messageFactory));
		SaajSoapMessage response = (SaajSoapMessage) context.getResponse();

		URI messageId = new URI("uid:1234");
		expect(strategyMock.newMessageId((SoapMessage) context.getResponse())).andReturn(messageId);

		URI uri = new URI("http://example.com/business/client1");
		expect(senderMock.supports(eq(uri), eq(UriSource.REMOTE))).andReturn(true);
		expect(senderMock.createConnection(uri)).andReturn(connectionMock);
		connectionMock.send(response);
		connectionMock.close();

		replay(strategyMock, senderMock, connectionMock);

		assertThat(interceptor.handleResponse(context, null)).isTrue();
		assertThat(context.hasResponse()).isTrue();

		interceptor.afterCompletion(context, null, null);
		assertThat(context.hasResponse()).isFalse();

		verify(strategyMock, senderMock, connectionMock);
	}

	@Test
	public void testOutOfBandFaultTo() throws Exception {

		WebServiceMessageSender senderMock = createMock(WebServiceMessageSender.class);

		URI replyAction = new URI("urn:replyAction");
		URI faultAction = new URI("urn:faultAction");
		interceptor = new AddressingEndpointInterceptor(getVersion(), strategyMock,
				new WebServiceMessageSender[] { senderMock }, replyAction, faultAction);

		WebServiceConnection connectionMock = createMock(WebServiceConnection.class);

		SaajSoapMessage valid = loadSaajMessage(getTestPath() + "/request-fault-to-mailto.xml");
		MessageContext context = new DefaultMessageContext(valid, new SaajSoapMessageFactory(messageFactory));
		SaajSoapMessage response = (SaajSoapMessage) context.getResponse();
		response.getSoapBody().addServerOrReceiverFault("Error", Locale.ENGLISH);

		URI messageId = new URI("uid:1234");
		expect(strategyMock.newMessageId((SoapMessage) context.getResponse())).andReturn(messageId);

		URI uri = new URI("mailto:client@example.com");
		expect(senderMock.supports(eq(uri), eq(UriSource.REMOTE))).andReturn(true);
		expect(senderMock.createConnection(uri)).andReturn(connectionMock);
		connectionMock.send(response);
		connectionMock.close();

		replay(strategyMock, senderMock, connectionMock);

		assertThat(interceptor.handleFault(context, null)).isTrue();
		assertThat(context.hasResponse()).isTrue();

		interceptor.afterCompletion(context, null, null);
		assertThat(context.hasResponse()).isFalse();
		verify(strategyMock, senderMock, connectionMock);
	}

	@Test
	void outOfBandReplyIsSentOnlyAfterResponseChainCompletes() throws Exception {

		WebServiceMessageSender senderMock = createMock(WebServiceMessageSender.class);

		URI replyAction = new URI("urn:replyAction");
		URI faultAction = new URI("urn:replyAction");
		interceptor = new AddressingEndpointInterceptor(getVersion(), strategyMock,
				new WebServiceMessageSender[] { senderMock }, replyAction, faultAction);

		WebServiceConnection connectionMock = createMock(WebServiceConnection.class);

		SaajSoapMessage valid = loadSaajMessage(getTestPath() + "/valid.xml");
		MessageContext context = new DefaultMessageContext(valid, new SaajSoapMessageFactory(messageFactory));
		SaajSoapMessage response = (SaajSoapMessage) context.getResponse();

		URI messageId = new URI("uid:1234");
		expect(strategyMock.newMessageId((SoapMessage) context.getResponse())).andReturn(messageId);

		URI uri = new URI("http://example.com/business/client1");
		expect(senderMock.supports(eq(uri), eq(UriSource.REMOTE))).andReturn(true);
		expect(senderMock.createConnection(uri)).andReturn(connectionMock);
		connectionMock.send(same(response));
		connectionMock.close();

		replay(strategyMock, senderMock, connectionMock);

		assertThat(interceptor.handleResponse(context, null)).isTrue();
		assertThat(context.hasResponse()).isTrue();

		interceptor.afterCompletion(context, null, null);
		assertThat(context.hasResponse()).isFalse();
		verify(strategyMock, senderMock, connectionMock);
	}

	@Test
	void outOfBandReplyIsNotSentWhenResponseIsClearedByResponseChain() throws Exception {

		WebServiceMessageSender senderMock = createMock(WebServiceMessageSender.class);

		URI replyAction = new URI("urn:replyAction");
		URI faultAction = new URI("urn:faultAction");
		interceptor = new AddressingEndpointInterceptor(getVersion(), strategyMock,
				new WebServiceMessageSender[] { senderMock }, replyAction, faultAction);

		SaajSoapMessage valid = loadSaajMessage(getTestPath() + "/valid.xml");
		MessageContext context = new DefaultMessageContext(valid, new SaajSoapMessageFactory(messageFactory));

		URI messageId = new URI("uid:1234");
		expect(strategyMock.newMessageId((SoapMessage) context.getResponse())).andReturn(messageId);

		URI uri = new URI("http://example.com/business/client1");
		expect(senderMock.supports(eq(uri), eq(UriSource.REMOTE))).andReturn(true);

		replay(strategyMock, senderMock);

		assertThat(interceptor.handleResponse(context, null)).isTrue();

		// an interceptor ordered before WS-Addressing, such as a WS-Security interceptor that could not secure the
		// response, discards it: nothing must be sent out-of-band
		context.clearResponse();

		interceptor.afterCompletion(context, null, null);
		assertThat(context.hasResponse()).isFalse();
		verify(strategyMock, senderMock);
	}

	@Test
	void outOfBandReplyIsNotSentWhenResponseChainFails() throws Exception {

		WebServiceMessageSender senderMock = createMock(WebServiceMessageSender.class);

		URI replyAction = new URI("urn:replyAction");
		URI faultAction = new URI("urn:faultAction");
		interceptor = new AddressingEndpointInterceptor(getVersion(), strategyMock,
				new WebServiceMessageSender[] { senderMock }, replyAction, faultAction);

		SaajSoapMessage valid = loadSaajMessage(getTestPath() + "/valid.xml");
		MessageContext context = new DefaultMessageContext(valid, new SaajSoapMessageFactory(messageFactory));
		SaajSoapMessage response = (SaajSoapMessage) context.getResponse();

		URI messageId = new URI("uid:1234");
		expect(strategyMock.newMessageId((SoapMessage) context.getResponse())).andReturn(messageId);

		URI uri = new URI("http://example.com/business/client1");
		expect(senderMock.supports(eq(uri), eq(UriSource.REMOTE))).andReturn(true);

		replay(strategyMock, senderMock);

		assertThat(interceptor.handleResponse(context, null)).isTrue();

		// an interceptor ordered before WS-Addressing failed while processing the response, so the response has not
		// been secured: it must not be sent out-of-band
		interceptor.afterCompletion(context, null, new IllegalStateException("response processing failed"));
		assertThat(context.getResponse()).isSameAs(response);
		verify(strategyMock, senderMock);
	}

	@Test
	public void testOutOfBandReplyToLinkLocalAddressIsNotSentWithHttpSender() throws Exception {

		List<URI> connections = new ArrayList<>();
		AbstractHttpWebServiceMessageSender httpSender = new AbstractHttpWebServiceMessageSender() {

			@Override
			public WebServiceConnection createConnection(URI uri) {
				connections.add(uri);
				throw new IllegalStateException("Unexpected out-of-band connection to [" + uri + "]");
			}
		};

		URI replyAction = new URI("urn:replyAction");
		URI faultAction = new URI("urn:faultAction");
		interceptor = new AddressingEndpointInterceptor(getVersion(), strategyMock,
				new WebServiceMessageSender[] { httpSender }, replyAction, faultAction);

		SaajSoapMessage request = loadSaajMessage(getTestPath() + "/request-reply-to-link-local.xml");
		MessageContext context = new DefaultMessageContext(request, new SaajSoapMessageFactory(messageFactory));
		SaajSoapMessage response = (SaajSoapMessage) context.getResponse();

		URI messageId = new URI("uid:1234");
		expect(strategyMock.newMessageId((SoapMessage) context.getResponse())).andReturn(messageId);

		replay(strategyMock);

		boolean result = interceptor.handleResponse(context, null);

		// the response falls back to in-band, and is processed by the rest of the response interceptor chain
		assertThat(result).isTrue();
		assertThat(connections).isEmpty();
		assertThat(context.hasResponse()).isTrue();
		assertThat(context.getResponse()).isSameAs(response);

		interceptor.afterCompletion(context, null, null);
		assertThat(connections).isEmpty();
		assertThat(context.getResponse()).isSameAs(response);

		verify(strategyMock);
	}

	@Test
	public void testOutOfBandReplyToIsNotSentWithSenderThatDoesNotValidateRemoteDestinations() throws Exception {

		LegacyMessageSender legacySender = new LegacyMessageSender();

		URI replyAction = new URI("urn:replyAction");
		URI faultAction = new URI("urn:faultAction");
		interceptor = new AddressingEndpointInterceptor(getVersion(), strategyMock,
				new WebServiceMessageSender[] { legacySender }, replyAction, faultAction);

		SaajSoapMessage request = loadSaajMessage(getTestPath() + "/valid.xml");
		MessageContext context = new DefaultMessageContext(request, new SaajSoapMessageFactory(messageFactory));
		SaajSoapMessage response = (SaajSoapMessage) context.getResponse();

		URI messageId = new URI("uid:1234");
		expect(strategyMock.newMessageId((SoapMessage) context.getResponse())).andReturn(messageId);

		replay(strategyMock);

		boolean result = interceptor.handleResponse(context, null);

		assertThat(result).isTrue();
		assertThat(legacySender.connections).isEmpty();
		assertThat(context.hasResponse()).isTrue();
		assertThat(context.getResponse()).isSameAs(response);

		interceptor.afterCompletion(context, null, null);
		assertThat(legacySender.connections).isEmpty();
		assertThat(context.getResponse()).isSameAs(response);

		verify(strategyMock);
	}

	@Test
	public void testOutOfBandFaultToIsNotSentWithSenderThatDoesNotValidateRemoteDestinations() throws Exception {

		LegacyMessageSender legacySender = new LegacyMessageSender();

		URI replyAction = new URI("urn:replyAction");
		URI faultAction = new URI("urn:faultAction");
		interceptor = new AddressingEndpointInterceptor(getVersion(), strategyMock,
				new WebServiceMessageSender[] { legacySender }, replyAction, faultAction);

		SaajSoapMessage request = loadSaajMessage(getTestPath() + "/request-fault-to-mailto.xml");
		MessageContext context = new DefaultMessageContext(request, new SaajSoapMessageFactory(messageFactory));
		SaajSoapMessage response = (SaajSoapMessage) context.getResponse();
		response.getSoapBody().addServerOrReceiverFault("Error", Locale.ENGLISH);

		URI messageId = new URI("uid:1234");
		expect(strategyMock.newMessageId((SoapMessage) context.getResponse())).andReturn(messageId);

		replay(strategyMock);

		boolean result = interceptor.handleFault(context, null);

		assertThat(result).isTrue();
		assertThat(legacySender.connections).isEmpty();
		assertThat(context.hasResponse()).isTrue();
		assertThat(context.getResponse()).isSameAs(response);

		interceptor.afterCompletion(context, null, null);
		assertThat(legacySender.connections).isEmpty();
		assertThat(context.getResponse()).isSameAs(response);

		verify(strategyMock);
	}

	@Test
	public void testOutOfBandReplyToIsNotSentWithProxiedSenderThatDoesNotValidateRemoteDestinations()
			throws Exception {

		LegacyMessageSender legacySender = new LegacyMessageSender();
		WebServiceMessageSender proxiedSender = (WebServiceMessageSender) new ProxyFactory(legacySender).getProxy();

		URI replyAction = new URI("urn:replyAction");
		URI faultAction = new URI("urn:faultAction");
		interceptor = new AddressingEndpointInterceptor(getVersion(), strategyMock,
				new WebServiceMessageSender[] { proxiedSender }, replyAction, faultAction);

		SaajSoapMessage request = loadSaajMessage(getTestPath() + "/valid.xml");
		MessageContext context = new DefaultMessageContext(request, new SaajSoapMessageFactory(messageFactory));
		SaajSoapMessage response = (SaajSoapMessage) context.getResponse();

		URI messageId = new URI("uid:1234");
		expect(strategyMock.newMessageId((SoapMessage) context.getResponse())).andReturn(messageId);

		replay(strategyMock);

		boolean result = interceptor.handleResponse(context, null);

		assertThat(result).isTrue();
		assertThat(legacySender.connections).isEmpty();
		assertThat(context.hasResponse()).isTrue();
		assertThat(context.getResponse()).isSameAs(response);

		interceptor.afterCompletion(context, null, null);
		assertThat(legacySender.connections).isEmpty();
		assertThat(context.getResponse()).isSameAs(response);

		verify(strategyMock);
	}

	@Test
	public void testOutOfBandReplyToIsSentWithSenderThatValidatesRemoteDestinations() throws Exception {

		WebServiceConnection connectionMock = createMock(WebServiceConnection.class);
		List<URI> connections = new ArrayList<>();
		List<UriSource> uriSources = new ArrayList<>();
		WebServiceMessageSender validatingSender = new WebServiceMessageSender() {

			@Override
			public WebServiceConnection createConnection(URI uri) {
				connections.add(uri);
				return connectionMock;
			}

			@Override
			public boolean supports(URI uri) {
				return true;
			}

			@Override
			public boolean supports(URI uri, UriSource uriSource) {
				uriSources.add(uriSource);
				return true;
			}
		};

		URI replyAction = new URI("urn:replyAction");
		URI faultAction = new URI("urn:faultAction");
		interceptor = new AddressingEndpointInterceptor(getVersion(), strategyMock,
				new WebServiceMessageSender[] { validatingSender }, replyAction, faultAction);

		SaajSoapMessage request = loadSaajMessage(getTestPath() + "/valid.xml");
		MessageContext context = new DefaultMessageContext(request, new SaajSoapMessageFactory(messageFactory));
		SaajSoapMessage response = (SaajSoapMessage) context.getResponse();

		URI messageId = new URI("uid:1234");
		expect(strategyMock.newMessageId((SoapMessage) context.getResponse())).andReturn(messageId);
		connectionMock.send(response);
		connectionMock.close();

		replay(strategyMock, connectionMock);

		boolean result = interceptor.handleResponse(context, null);

		assertThat(result).isTrue();
		assertThat(uriSources).containsExactly(UriSource.REMOTE);
		assertThat(connections).isEmpty();
		assertThat(context.hasResponse()).isTrue();

		interceptor.afterCompletion(context, null, null);
		assertThat(uriSources).containsExactly(UriSource.REMOTE);
		assertThat(connections).containsExactly(new URI("http://example.com/business/client1"));
		assertThat(context.hasResponse()).isFalse();

		verify(strategyMock, connectionMock);
	}

	protected abstract AddressingVersion getVersion();

	protected abstract String getTestPath();

	/**
	 * {@link WebServiceMessageSender} that only implements {@link WebServiceMessageSender#supports(URI)}, as senders
	 * written against an earlier version of the interface do, and accepts every URI.
	 */
	static class LegacyMessageSender implements WebServiceMessageSender {

		final List<URI> connections = new ArrayList<>();

		@Override
		public WebServiceConnection createConnection(URI uri) {
			this.connections.add(uri);
			throw new IllegalStateException("Unexpected out-of-band connection to [" + uri + "]");
		}

		@Override
		public boolean supports(URI uri) {
			return true;
		}

	}

}
