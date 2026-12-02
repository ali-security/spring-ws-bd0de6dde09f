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

package org.springframework.ws.pox.dom;

import static org.assertj.core.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;
import org.springframework.ws.AbstractWebServiceMessageFactoryTestCase;
import org.springframework.ws.WebServiceMessageFactory;

public class DomPoxMessageFactoryTest extends AbstractWebServiceMessageFactoryTestCase {

	@Override
	protected WebServiceMessageFactory createMessageFactory() throws Exception {
		return new DomPoxMessageFactory();
	}

	@Test
	public void testMaxMessageSizeExceeded() {

		DomPoxMessageFactory factory = new DomPoxMessageFactory();
		factory.setMaxMessageSize(DataSize.ofBytes(100));
		StringBuilder sb = new StringBuilder();
		sb.append("<test>");
		for (int i = 0; i < 100; i++) {
			sb.append("<item>AAAAAAAAAAAAAAAAAAAA</item>");
		}
		sb.append("</test>");
		InputStream is = new ByteArrayInputStream(sb.toString().getBytes(StandardCharsets.UTF_8));

		assertThatIOException().isThrownBy(() -> factory.createWebServiceMessage(is))
				.withMessageContaining("Maximum message size exceeded");
	}

	@Test
	public void testMaxGzipDecompressedSizeExceeded() throws Exception {

		DomPoxMessageFactory factory = new DomPoxMessageFactory();
		factory.setMaxMessageSize(DataSize.ofBytes(100));
		StringBuilder sb = new StringBuilder();
		sb.append("<test>");
		for (int i = 0; i < 100; i++) {
			sb.append("<item>AAAAAAAAAAAAAAAAAAAA</item>");
		}
		sb.append("</test>");

		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		try (GZIPOutputStream gzipOut = new GZIPOutputStream(baos)) {
			gzipOut.write(sb.toString().getBytes(StandardCharsets.UTF_8));
		}
		InputStream is = new GZIPInputStream(new ByteArrayInputStream(baos.toByteArray()));

		assertThatIOException().isThrownBy(() -> factory.createWebServiceMessage(is))
				.withMessageContaining("Maximum message size exceeded");
	}

	@Test
	public void defaultMaxMessageSizeExceeded() {

		DomPoxMessageFactory factory = new DomPoxMessageFactory();
		InputStream is = new ByteArrayInputStream(createOversizedContent("<test>", "</test>"));

		assertThatIOException().isThrownBy(() -> factory.createWebServiceMessage(is))
				.withMessageContaining("Maximum message size exceeded");
	}

	@Test
	public void maxMessageSizeCanBeDisabled() throws Exception {

		DomPoxMessageFactory factory = new DomPoxMessageFactory();
		factory.setMaxMessageBytes(-1);
		InputStream is = new ByteArrayInputStream(createOversizedContent("<test>", "</test>"));

		assertThat(factory.createWebServiceMessage(is)).isNotNull();
	}

	@Test
	public void maxMessageSizeCanBeSetInBytes() {

		DomPoxMessageFactory factory = new DomPoxMessageFactory();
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
