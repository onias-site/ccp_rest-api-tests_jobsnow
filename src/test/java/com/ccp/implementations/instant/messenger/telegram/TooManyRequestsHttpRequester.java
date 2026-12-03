package com.ccp.implementations.instant.messenger.telegram;

import java.util.List;

import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.especifications.http.CcpHttpBodyBinary;
import com.ccp.especifications.http.CcpHttpBodyText;
import com.ccp.especifications.http.CcpHttpMethods;
import com.ccp.especifications.http.CcpHttpRequester;
import com.ccp.especifications.http.CcpHttpResponse;

/**
 * Telegram replaced in the tests: answers 429 (too many requests) to the first calls, then as a successful send; counts
 * every call.
 */
class TooManyRequestsHttpRequester implements CcpHttpRequester {

	private static final String SENT_MESSAGE = "{\"ok\":true,\"result\":{\"message_id\":10}}";

	private static final String TOO_MANY_REQUESTS = "{\"ok\":false,\"error_code\":429,\"description\":\"Too Many Requests: retry after 3\"}";

	/** How many calls are answered 429 before the successful one. */
	private final int refusals;

	int calls = 0;

	TooManyRequestsHttpRequester(int refusals) {
		this.refusals = refusals;
	}

	public CcpHttpResponse executeHttpRequest(String url, CcpHttpMethods method, CcpJsonRepresentation headers, String body) {
		this.calls++;
		boolean refused = this.calls <= this.refusals;
		if (refused) {
			return new CcpHttpResponse(TOO_MANY_REQUESTS, 429, "");
		}
		return new CcpHttpResponse(SENT_MESSAGE, 200, "");
	}

	public CcpHttpResponse executeMultiPartHttpRequest(String url, CcpHttpMethods method, CcpJsonRepresentation headers, List<CcpHttpBodyText> bodyTexts, List<CcpHttpBodyBinary> bodyBinaries) {
		CcpHttpResponse response = this.executeHttpRequest(url, method, headers, "");
		return response;
	}
}
