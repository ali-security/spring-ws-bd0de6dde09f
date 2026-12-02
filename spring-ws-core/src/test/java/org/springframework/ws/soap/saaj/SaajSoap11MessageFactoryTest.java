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

package org.springframework.ws.soap.saaj;

import static org.assertj.core.api.Assertions.*;

import jakarta.xml.soap.MessageFactory;
import jakarta.xml.soap.SOAPConstants;
import jakarta.xml.soap.SOAPMessage;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;
import org.springframework.ws.WebServiceMessageFactory;
import org.springframework.ws.soap.SoapMessage;
import org.springframework.ws.soap.SoapMessageCreationException;
import org.springframework.ws.soap.soap11.AbstractSoap11MessageFactoryTestCase;

public class SaajSoap11MessageFactoryTest extends AbstractSoap11MessageFactoryTestCase {

	@Override
	protected WebServiceMessageFactory createMessageFactory() throws Exception {

		MessageFactory messageFactory = MessageFactory.newInstance(SOAPConstants.SOAP_1_1_PROTOCOL);
		return new SaajSoapMessageFactory(messageFactory);
	}

	@Test
	public void properties() throws IOException {

		Map<String, ?> properties = Collections.singletonMap(SOAPMessage.WRITE_XML_DECLARATION, "true");
		((SaajSoapMessageFactory) messageFactory).setMessageProperties(properties);
		SoapMessage soapMessage = (SoapMessage) messageFactory.createWebServiceMessage();
		ByteArrayOutputStream os = new ByteArrayOutputStream();
		soapMessage.writeTo(os);
		String result = os.toString(StandardCharsets.UTF_8);

		assertThat(result).startsWith("<?xml version=\"1.0\"");
	}

	@Test
	public void maxMessageSizeExceededThrowsException() throws Exception {

		SaajSoapMessageFactory factory = new SaajSoapMessageFactory(
				MessageFactory.newInstance(SOAPConstants.SOAP_1_1_PROTOCOL));
		factory.setMaxMessageSize(DataSize.ofBytes(100));
		StringBuilder sb = new StringBuilder();
		sb.append("<soapenv:Envelope xmlns:soapenv='http://schemas.xmlsoap.org/soap/envelope/'>");
		sb.append("<soapenv:Body><test>");
		for (int i = 0; i < 100; i++) {
			sb.append("<item>AAAAAAAAAAAAAAAAAAAA</item>");
		}
		sb.append("</test></soapenv:Body></soapenv:Envelope>");
		InputStream is = new ByteArrayInputStream(sb.toString().getBytes(StandardCharsets.UTF_8));

		assertThatExceptionOfType(SoapMessageCreationException.class)
				.isThrownBy(() -> factory.createWebServiceMessage(is))
				.withStackTraceContaining("Maximum message size exceeded: 100B");
	}

	@Test
	public void maxGzipDecompressedSizeExceededThrowsException() throws Exception {

		SaajSoapMessageFactory factory = new SaajSoapMessageFactory(
				MessageFactory.newInstance(SOAPConstants.SOAP_1_1_PROTOCOL));
		factory.setMaxMessageSize(DataSize.ofBytes(100));
		StringBuilder sb = new StringBuilder();
		sb.append("<soapenv:Envelope xmlns:soapenv='http://schemas.xmlsoap.org/soap/envelope/'>");
		sb.append("<soapenv:Body><test>");
		for (int i = 0; i < 100; i++) {
			sb.append("<item>AAAAAAAAAAAAAAAAAAAA</item>");
		}
		sb.append("</test></soapenv:Body></soapenv:Envelope>");

		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		try (GZIPOutputStream gzipOut = new GZIPOutputStream(baos)) {
			gzipOut.write(sb.toString().getBytes(StandardCharsets.UTF_8));
		}
		InputStream is = new GZIPInputStream(new ByteArrayInputStream(baos.toByteArray()));

		assertThatExceptionOfType(SoapMessageCreationException.class)
				.isThrownBy(() -> factory.createWebServiceMessage(is))
				.withStackTraceContaining("Maximum message size exceeded: 100B");
	}

	@Test
	public void defaultMaxMessageSizeExceededThrowsException() throws Exception {

		SaajSoapMessageFactory factory = new SaajSoapMessageFactory(
				MessageFactory.newInstance(SOAPConstants.SOAP_1_1_PROTOCOL));
		InputStream is = new ByteArrayInputStream(createOversizedContent(
				"<soapenv:Envelope xmlns:soapenv='http://schemas.xmlsoap.org/soap/envelope/'><soapenv:Body><test>",
				"</test></soapenv:Body></soapenv:Envelope>"));

		assertThatExceptionOfType(SoapMessageCreationException.class)
				.isThrownBy(() -> factory.createWebServiceMessage(is))
				.withStackTraceContaining("Maximum message size exceeded");
	}

	@Test
	public void maxMessageSizeCanBeSetInBytes() throws Exception {

		SaajSoapMessageFactory factory = new SaajSoapMessageFactory(
				MessageFactory.newInstance(SOAPConstants.SOAP_1_1_PROTOCOL));
		factory.setMaxMessageBytes(2048);

		assertThat(factory).hasFieldOrPropertyWithValue("maxMessageSize", DataSize.ofKilobytes(2));
	}

	private static byte[] createOversizedContent(String prefix, String suffix) {

		byte[] start = prefix.getBytes(StandardCharsets.UTF_8);
		byte[] end = suffix.getBytes(StandardCharsets.UTF_8);
		byte[] content = new byte[(int) WebServiceMessageFactory.DEFAULT_MAX_MESSAGE_SIZE.toBytes() + 1024];
		Arrays.fill(content, (byte) 'A');
		System.arraycopy(start, 0, content, 0, start.length);
		System.arraycopy(end, 0, content, content.length - end.length, end.length);
		return content;
	}
}
