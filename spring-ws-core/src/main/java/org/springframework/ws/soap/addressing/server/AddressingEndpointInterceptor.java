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

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URI;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.core.Ordered;
import org.springframework.util.Assert;
import org.springframework.ws.context.MessageContext;
import org.springframework.ws.soap.SoapHeaderElement;
import org.springframework.ws.soap.SoapMessage;
import org.springframework.ws.soap.addressing.core.EndpointReference;
import org.springframework.ws.soap.addressing.core.MessageAddressingProperties;
import org.springframework.ws.soap.addressing.messageid.MessageIdStrategy;
import org.springframework.ws.soap.addressing.version.AddressingVersion;
import org.springframework.ws.soap.server.SoapEndpointInterceptor;
import org.springframework.ws.transport.WebServiceConnection;
import org.springframework.ws.transport.WebServiceMessageSender;
import org.springframework.ws.transport.WebServiceMessageSender.UriSource;

/**
 * {@link SoapEndpointInterceptor} implementation that deals with WS-Addressing headers. Stateful, and instantiated by
 * the {@link AbstractAddressingEndpointMapping}.
 *
 * @author Arjen Poutsma
 * @since 1.5.0
 */
class AddressingEndpointInterceptor implements SoapEndpointInterceptor, Ordered {

	/**
	 * Default order for WS-Addressing support. Application endpoint interceptors should
	 * usually be invoked after, so that addressing headers such as required-header checks
	 * and message ID deduplication have been validated. Interceptors with no order or a
	 * positive order can rely on the request being fully WS-Addressing-conformant. Use a
	 * negative value to order an interceptor before WS-Addressing processing.
	 */
	public static final int DEFAULT_ORDER = 0;

	private static final Log logger = LogFactory.getLog(AddressingEndpointInterceptor.class);

	private final AddressingVersion version;

	private final MessageIdStrategy messageIdStrategy;

	private final WebServiceMessageSender[] messageSenders;

	private URI replyAction;

	private URI faultAction;

	private Runnable outOfBandReply;

	AddressingEndpointInterceptor(AddressingVersion version, MessageIdStrategy messageIdStrategy,
			WebServiceMessageSender[] messageSenders, URI replyAction, URI faultAction) {
		Assert.notNull(version, "version must not be null");
		Assert.notNull(messageIdStrategy, "messageIdStrategy must not be null");
		Assert.notNull(messageSenders, "'messageSenders' must not be null");
		this.version = version;
		this.messageIdStrategy = messageIdStrategy;
		this.messageSenders = messageSenders;
		this.replyAction = replyAction;
		this.faultAction = faultAction;
	}

	@Override
	public final boolean handleRequest(MessageContext messageContext, Object endpoint) throws Exception {
		Assert.isInstanceOf(SoapMessage.class, messageContext.getRequest());
		SoapMessage request = (SoapMessage) messageContext.getRequest();
		MessageAddressingProperties requestMap = version.getMessageAddressingProperties(request);
		if (!version.hasRequiredProperties(requestMap)) {
			version.addMessageAddressingHeaderRequiredFault((SoapMessage) messageContext.getResponse());
			return false;
		}
		if (messageIdStrategy.isDuplicate(requestMap.getMessageId())) {
			version.addInvalidAddressingHeaderFault((SoapMessage) messageContext.getResponse());
			return false;
		}
		return true;
	}

	@Override
	public final boolean handleResponse(MessageContext messageContext, Object endpoint) throws Exception {
		return handleResponseOrFault(messageContext, false);
	}

	@Override
	public final boolean handleFault(MessageContext messageContext, Object endpoint) throws Exception {
		return handleResponseOrFault(messageContext, true);
	}

	private boolean handleResponseOrFault(MessageContext messageContext, boolean isFault) throws Exception {
		Assert.isInstanceOf(SoapMessage.class, messageContext.getRequest());
		Assert.isInstanceOf(SoapMessage.class, messageContext.getResponse());
		MessageAddressingProperties requestMap = version
				.getMessageAddressingProperties((SoapMessage) messageContext.getRequest());
		EndpointReference replyEpr = !isFault ? requestMap.getReplyTo() : requestMap.getFaultTo();
		if (handleNoneAddress(messageContext, replyEpr)) {
			return false;
		}
		SoapMessage reply = (SoapMessage) messageContext.getResponse();
		URI replyMessageId = getMessageId(reply);
		URI action = isFault ? faultAction : replyAction;
		MessageAddressingProperties replyMap = requestMap.getReplyProperties(replyEpr, action, replyMessageId);
		version.addAddressingHeaders(reply, replyMap);
		if (handleAnonymousAddress(messageContext, replyEpr)) {
			return true;
		}
		WebServiceMessageSender sender = findSupportingSender(replyEpr.getAddress());
		if (sender != null) {
			// Send the non-anonymous reply out-of-band over a separate connection, once
			// the full response interceptor chain has run.
			this.outOfBandReply = () -> sendOutOfBand(messageContext, replyEpr, sender);
			return true;
		}
		if (logger.isWarnEnabled()) {
			logger.warn("Could not send out-of-band response to [" + replyEpr.getAddress()
					+ "]: no configured WebServiceMessageSender accepts it. A sender supporting this transport "
					+ "must be configured with a DestinationPolicy that allows this destination.");
		}
		// Fall back to an in-band reply, which the rest of the response interceptor chain still processes.
		return true;
	}

	private boolean handleNoneAddress(MessageContext messageContext, EndpointReference replyEpr) {
		if (replyEpr == null || version.hasNoneAddress(replyEpr)) {
			if (logger.isDebugEnabled()) {
				logger.debug("Request [" + messageContext.getRequest() + "] has [" + replyEpr + "] reply address; reply ["
						+ messageContext.getResponse() + "] discarded");
			}
			messageContext.clearResponse();
			return true;
		}
		return false;
	}

	private boolean handleAnonymousAddress(MessageContext messageContext, EndpointReference replyEpr) {
		if (version.hasAnonymousAddress(replyEpr)) {
			if (logger.isDebugEnabled()) {
				logger.debug("Request [" + messageContext.getRequest() + "] has [" + replyEpr
						+ "] reply address; sending in-band reply [" + messageContext.getResponse() + "]");
			}
			return true;
		}
		return false;
	}

	private WebServiceMessageSender findSupportingSender(URI address) {
		for (WebServiceMessageSender messageSender : messageSenders) {
			if (acceptsRemoteDestination(messageSender, address)) {
				return messageSender;
			}
		}
		return null;
	}

	private void sendOutOfBand(MessageContext messageContext, EndpointReference replyEpr,
			WebServiceMessageSender messageSender) {
		if (!messageContext.hasResponse()) {
			return;
		}
		if (logger.isDebugEnabled()) {
			logger.debug("Request [" + messageContext.getRequest() + "] has [" + replyEpr
					+ "] reply address; sending out-of-band reply [" + messageContext.getResponse() + "]");
		}
		try (WebServiceConnection connection = messageSender.createConnection(replyEpr.getAddress())) {
			connection.send(messageContext.getResponse());
		} catch (IOException ex) {
			if (logger.isWarnEnabled()) {
				logger.warn("Could not send out-of-band reply to [" + replyEpr.getAddress() + "]", ex);
			}
		} finally {
			messageContext.clearResponse();
		}
	}

	/**
	 * Whether the given sender accepts the given destination supplied by a remote peer. A sender that does not
	 * implement {@link WebServiceMessageSender#supports(URI, UriSource)} itself cannot tell such a destination apart
	 * from an application-controlled one, and therefore never accepts it.
	 */
	private static boolean acceptsRemoteDestination(WebServiceMessageSender messageSender, URI address) {
		if (validatesRemoteDestinations(messageSender)) {
			return messageSender.supports(address, UriSource.REMOTE);
		}
		if (logger.isWarnEnabled() && messageSender.supports(address)) {
			logger.warn("Not sending out-of-band response to [" + address + "] with ["
					+ messageSender.getClass().getName() + "]: this sender does not override supports(URI, UriSource) "
					+ "and cannot validate destinations supplied by a remote peer.");
		}
		return false;
	}

	/**
	 * Whether the given sender implements {@link WebServiceMessageSender#supports(URI, UriSource)} itself, rather than
	 * inheriting the default implementation that ignores the {@link UriSource}. Only such a sender can validate a
	 * {@link UriSource#REMOTE} destination such as a {@code wsa:ReplyTo} or {@code wsa:FaultTo} address.
	 *
	 * @param messageSender the sender to check, possibly a Spring AOP proxy
	 * @return {@code true} if the sender validates destinations according to their {@link UriSource}
	 */
	static boolean validatesRemoteDestinations(WebServiceMessageSender messageSender) {
		Class<?> senderClass = AopProxyUtils.ultimateTargetClass(messageSender);
		try {
			Method supports = senderClass.getMethod("supports", URI.class, UriSource.class);
			return supports.getDeclaringClass() != WebServiceMessageSender.class;
		} catch (NoSuchMethodException ex) {
			return false;
		}
	}

	private URI getMessageId(SoapMessage response) {
		URI responseMessageId = messageIdStrategy.newMessageId(response);
		if (logger.isTraceEnabled()) {
			logger.trace("Generated reply MessageID [" + responseMessageId + "] for [" + response + "]");
		}
		return responseMessageId;
	}

	@Override
	public int getOrder() {
		return DEFAULT_ORDER;
	}

	@Override
	public void afterCompletion(MessageContext messageContext, Object endpoint, Exception ex) {
		Runnable reply = this.outOfBandReply;
		this.outOfBandReply = null;
		// Do not send a reply whose response interceptor chain failed, as it might not have been secured.
		if (reply != null && ex == null) {
			reply.run();
		}
	}

	@Override
	public boolean understands(SoapHeaderElement header) {
		return version.understands(header);
	}
}
