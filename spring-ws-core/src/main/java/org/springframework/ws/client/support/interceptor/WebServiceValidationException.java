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

package org.springframework.ws.client.support.interceptor;

import org.springframework.ws.client.WebServiceClientException;
import org.xml.sax.SAXParseException;

/**
 * Exception thrown whenever a validation error occurs on the client-side.
 *
 * @author Stefan Schmidt
 * @author Arjen Poutsma
 * @since 1.5.4
 */
@SuppressWarnings("serial")
public class WebServiceValidationException extends WebServiceClientException {

	private SAXParseException[] validationErrors;

	/**
	 * Create a new instance of the {@code WebServiceValidationException} class.
	 */
	public WebServiceValidationException(SAXParseException[] validationErrors) {
		this(ValidatedMessage.REQUEST, validationErrors);
	}

	/**
	 * Create a new instance of the {@code WebServiceValidationException} class for validation errors found in the given
	 * message.
	 *
	 * @param validatedMessage the message that failed validation
	 * @param validationErrors the validation errors
	 */
	public WebServiceValidationException(ValidatedMessage validatedMessage, SAXParseException[] validationErrors) {
		super(createMessage(validatedMessage, validationErrors));
		this.validationErrors = validationErrors;
	}

	private static String createMessage(ValidatedMessage validatedMessage, SAXParseException[] validationErrors) {
		StringBuilder builder = new StringBuilder("XML validation error on ");
		builder.append(validatedMessage.description).append(": ");

		for (SAXParseException validationError : validationErrors) {
			builder.append(validationError.getMessage());
		}
		return builder.toString();
	}

	/** Returns the validation errors. */
	public SAXParseException[] getValidationErrors() {
		return validationErrors;
	}

	/**
	 * The message of an exchange that failed validation.
	 */
	public enum ValidatedMessage {

		/**
		 * The request that was about to be sent.
		 */
		REQUEST("request"),

		/**
		 * The response that was received.
		 */
		RESPONSE("response");

		private final String description;

		ValidatedMessage(String description) {
			this.description = description;
		}

	}
}
