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

package org.springframework.ws;

import static org.assertj.core.api.Assertions.*;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.unit.DataSize;

public abstract class AbstractWebServiceMessageFactoryTestCase {

	protected WebServiceMessageFactory messageFactory;

	@BeforeEach
	public final void setUp() throws Exception {
		messageFactory = createMessageFactory();
	}

	@Test
	public void testCreateEmptyMessage() throws Exception {

		WebServiceMessage message = messageFactory.createWebServiceMessage();

		assertThat(message).isNotNull();
	}

	@Test
	public void maxMessageSizeCanBeSetInXmlConfiguration() {

		WebServiceMessageFactory factory = loadMessageFactoryFromXmlConfiguration("20971520");

		assertThat(ReflectionTestUtils.getField(factory, "maxMessageSize")).isEqualTo(DataSize.ofMegabytes(20));
	}

	@Test
	public void maxMessageSizeCanBeDisabledInXmlConfiguration() {

		WebServiceMessageFactory factory = loadMessageFactoryFromXmlConfiguration("-1");

		assertThat(ReflectionTestUtils.getField(factory, "maxMessageSize")).isEqualTo(DataSize.ofBytes(-1));
	}

	private WebServiceMessageFactory loadMessageFactoryFromXmlConfiguration(String maxMessageBytes) {

		String xml = """
				<beans xmlns="http://www.springframework.org/schema/beans"
				       xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
				       xsi:schemaLocation="http://www.springframework.org/schema/beans https://www.springframework.org/schema/beans/spring-beans.xsd">
				    <bean id="messageFactory" class="%s">
				        <property name="maxMessageBytes" value="%s"/>
				    </bean>
				</beans>
				""".formatted(this.messageFactory.getClass().getName(), maxMessageBytes);
		try (GenericXmlApplicationContext context = new GenericXmlApplicationContext()) {
			context.load(new ByteArrayResource(xml.getBytes(StandardCharsets.UTF_8)));
			context.refresh();
			return context.getBean("messageFactory", WebServiceMessageFactory.class);
		}
	}

	protected abstract WebServiceMessageFactory createMessageFactory() throws Exception;
}
