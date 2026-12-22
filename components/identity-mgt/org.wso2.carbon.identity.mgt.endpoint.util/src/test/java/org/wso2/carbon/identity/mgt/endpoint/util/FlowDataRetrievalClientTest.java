/*
 * Copyright (c) 2026, WSO2 LLC. (http://www.wso2.com).
 *
 * WSO2 LLC. licenses this file to you under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package org.wso2.carbon.identity.mgt.endpoint.util;

import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.HttpException;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.io.HttpClientResponseHandler;
import org.json.JSONObject;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.testng.MockitoTestNGListener;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Listeners;
import org.testng.annotations.Test;
import org.wso2.carbon.identity.core.HTTPClientManager;
import org.wso2.carbon.identity.mgt.endpoint.util.client.ApiException;
import org.wso2.carbon.identity.mgt.endpoint.util.client.FlowDataRetrievalClient;
import org.wso2.carbon.identity.mgt.endpoint.util.client.model.flow.v1.FlowExecutionResponse;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Test class for FlowDataRetrievalClient.
 */
@Listeners(MockitoTestNGListener.class)
public class FlowDataRetrievalClientTest {

    private static final String SUPER_TENANT_DOMAIN = "carbon.super";
    private static final String VALID_JSON_BODY =
            "{\"flowId\":\"c8e06de8-7123-44ac-8209-02be5b55387e\",\"actionId\":\"button-a2f1\","
                    + "\"inputs\":{\"http://wso2.com/claims/emailaddress\":\"sasha@example.com\"}}";
    private static final String MOCK_RESPONSE_JSON =
            "{\"flowId\":\"c8e06de8-7123-44ac-8209-02be5b55387e\",\"flowType\":\"REGISTRATION\","
                    + "\"flowStatus\":\"INCOMPLETE\",\"type\":\"VIEW\",\"data\":{\"components\":[]}}";

    private static final String FLOW_POLL_PATH = "https://localhost:9443/api/server/v1/flow/poll";
    private static final String POLL_TOKEN = "poll token+/=";

    private final FlowDataRetrievalClient flowDataRetrievalClient = new FlowDataRetrievalClient();

    @Mock
    private CloseableHttpClient httpClient;
    @Mock
    private ClassicHttpResponse httpResponse;
    @Mock
    private HttpEntity httpEntity;

    /**
     * Set up mock behavior before each test method.
     *
     * @throws IOException If an error occurs during mock setup.
     */
    @BeforeMethod
    public void setUp() throws IOException {

        when(httpClient.execute(any(ClassicHttpRequest.class), any(HttpClientResponseHandler.class)))
                .thenAnswer(invocation -> {
                    HttpClientResponseHandler<?> handler = invocation.getArgument(1);
                    return handler.handleResponse(httpResponse);
                });
        when(httpResponse.getCode()).thenReturn(200);
        when(httpResponse.getEntity()).thenReturn(httpEntity);
        InputStream inputStream = new ByteArrayInputStream(MOCK_RESPONSE_JSON.getBytes());
        lenient().when(httpEntity.getContent()).thenReturn(inputStream);
    }

    /**
     * Test successful flow execution request.
     *
     * @throws ApiException If an API error occurs.
     */
    @Test
    public void testExecuteFlowSuccess() throws ApiException {

        try (MockedStatic<IdentityManagementEndpointUtil> endpointUtil = mockStatic(
                     IdentityManagementEndpointUtil.class);
             MockedStatic<HTTPClientManager> httpClientManager = mockStatic(HTTPClientManager.class)) {

            endpointUtil.when(() -> IdentityManagementEndpointUtil.getBasePath(
                    SUPER_TENANT_DOMAIN, "/api/server/v1/flow/execute", true, false))
                    .thenReturn("https://localhost:9443/api/server/v1/flow/execute");
            httpClientManager.when(() -> HTTPClientManager.executeWithHttpClient(any()))
                    .thenAnswer(invocation -> {
                        HTTPClientManager.HttpClientOperation<?, ?> operation = invocation.getArgument(0);
                        return operation.execute(httpClient);
                    });

            FlowExecutionResponse response = flowDataRetrievalClient.executeFlow(
                    VALID_JSON_BODY, SUPER_TENANT_DOMAIN);

            Assert.assertNotNull(response, "Response should not be null.");
            Assert.assertEquals(response.getStatusCode(), 200, "Status code should be 200.");
            Assert.assertNotNull(response.getResponse(), "Response body should not be null.");
            Assert.assertEquals(response.getResponse().getString("flowId"),
                    "c8e06de8-7123-44ac-8209-02be5b55387e",
                    "Flow ID should match the expected value.");
            Assert.assertEquals(response.getResponse().getString("flowStatus"), "INCOMPLETE",
                    "Flow status should match the expected value.");
            Assert.assertEquals(response.getResponse().getString("flowType"), "REGISTRATION",
                    "Flow type should match the expected value.");
        }
    }

    /**
     * Test flow execution when the response entity is null.
     *
     * @throws ApiException If an API error occurs.
     */
    @Test
    public void testExecuteFlowWithNullEntity() throws ApiException {

        try (MockedStatic<IdentityManagementEndpointUtil> endpointUtil = mockStatic(
                     IdentityManagementEndpointUtil.class);
             MockedStatic<HTTPClientManager> httpClientManager = mockStatic(HTTPClientManager.class)) {

            endpointUtil.when(() -> IdentityManagementEndpointUtil.getBasePath(
                    SUPER_TENANT_DOMAIN, "/api/server/v1/flow/execute", true, false))
                    .thenReturn("https://localhost:9443/api/server/v1/flow/execute");
            httpClientManager.when(() -> HTTPClientManager.executeWithHttpClient(any()))
                    .thenAnswer(invocation -> {
                        HTTPClientManager.HttpClientOperation<?, ?> operation = invocation.getArgument(0);
                        return operation.execute(httpClient);
                    });

            // Override the entity to return null.
            when(httpResponse.getEntity()).thenReturn(null);

            FlowExecutionResponse response = flowDataRetrievalClient.executeFlow(
                    VALID_JSON_BODY, SUPER_TENANT_DOMAIN);

            Assert.assertNotNull(response, "Response should not be null.");
            Assert.assertEquals(response.getStatusCode(), 200, "Status code should be 200.");
            Assert.assertNotNull(response.getResponse(), "Response body should not be null.");
            Assert.assertEquals(response.getResponse().length(), 0,
                    "Response body should be an empty JSON object.");
        }
    }

    /**
     * Data provider for invalid input scenarios.
     *
     * @return Test data with null/empty json body and tenant domain combinations.
     */
    @DataProvider(name = "invalidInputProvider")
    public Object[][] invalidInputProvider() {

        return new Object[][]{
                {null, SUPER_TENANT_DOMAIN},
                {"", SUPER_TENANT_DOMAIN},
                {VALID_JSON_BODY, null},
                {VALID_JSON_BODY, ""},
                {null, null},
                {"", ""}
        };
    }

    /**
     * Test that invalid inputs throw ApiException.
     *
     * @param jsonBody     The request body.
     * @param tenantDomain The tenant domain.
     * @throws ApiException Expected exception for invalid inputs.
     */
    @Test(dataProvider = "invalidInputProvider", expectedExceptions = ApiException.class,
            expectedExceptionsMessageRegExp = "Missing the.*")
    public void testExecuteFlowWithInvalidInputs(String jsonBody, String tenantDomain)
            throws ApiException {

        flowDataRetrievalClient.executeFlow(jsonBody, tenantDomain);
    }

    /**
     * Test that IOException during HTTP execution throws ApiException.
     *
     * @throws ApiException Expected exception wrapping the IOException.
     * @throws IOException  If an I/O error occurs during mock setup.
     */
    @Test(expectedExceptions = ApiException.class,
            expectedExceptionsMessageRegExp = "Error while invoking flow execution request.")
    public void testExecuteFlowIOException() throws ApiException, IOException {

        try (MockedStatic<IdentityManagementEndpointUtil> endpointUtil = mockStatic(
                     IdentityManagementEndpointUtil.class);
             MockedStatic<HTTPClientManager> httpClientManager = mockStatic(HTTPClientManager.class)) {

            endpointUtil.when(() -> IdentityManagementEndpointUtil.getBasePath(
                    SUPER_TENANT_DOMAIN, "/api/server/v1/flow/execute", true, false))
                    .thenReturn("https://localhost:9443/api/server/v1/flow/execute");
            httpClientManager.when(() -> HTTPClientManager.executeWithHttpClient(any()))
                    .thenAnswer(invocation -> {
                        HTTPClientManager.HttpClientOperation<?, ?> operation = invocation.getArgument(0);
                        return operation.execute(httpClient);
                    });

            // Override to throw IOException.
            when(httpClient.execute(any(ClassicHttpRequest.class), any(HttpClientResponseHandler.class)))
                    .thenThrow(new IOException("Connection refused"));

            flowDataRetrievalClient.executeFlow(VALID_JSON_BODY, SUPER_TENANT_DOMAIN);
        }
    }

    /**
     * Test that polling a flow sends a GET request with the encoded poll token.
     *
     * @throws Exception If an error occurs.
     */
    @Test
    public void testPollFlowSuccess() throws Exception {

        try (MockedStatic<IdentityManagementEndpointUtil> endpointUtil = mockStatic(
                     IdentityManagementEndpointUtil.class);
             MockedStatic<HTTPClientManager> httpClientManager = mockPollClient()) {

            endpointUtil.when(() -> IdentityManagementEndpointUtil.getBasePath(
                    SUPER_TENANT_DOMAIN, "/api/server/v1/flow/poll", true, false)).thenReturn(FLOW_POLL_PATH);

            FlowExecutionResponse response = flowDataRetrievalClient.pollFlow(POLL_TOKEN, SUPER_TENANT_DOMAIN);

            Assert.assertEquals(response.getStatusCode(), 200);
            ArgumentCaptor<ClassicHttpRequest> request = ArgumentCaptor.forClass(ClassicHttpRequest.class);
            verify(httpClient).execute(request.capture(), any(HttpClientResponseHandler.class));
            Assert.assertEquals(request.getValue().getMethod(), "GET");
            Assert.assertEquals(request.getValue().getUri().toString(),
                    FLOW_POLL_PATH + "?token=poll%20token%2B%2F%3D");
            Assert.assertEquals(request.getValue().getFirstHeader(HttpHeaders.ACCEPT).getValue(),
                    "application/json; charset=UTF-8");
        }
    }

    /**
     * Data provider for invalid poll inputs.
     *
     * @return Poll token and tenant domain combinations.
     */
    @DataProvider(name = "invalidPollInputProvider")
    public Object[][] invalidPollInputProvider() {

        return new Object[][]{
                {null, SUPER_TENANT_DOMAIN},
                {"", SUPER_TENANT_DOMAIN},
                {POLL_TOKEN, null},
                {POLL_TOKEN, ""}
        };
    }

    /**
     * Test that a missing poll token or tenant domain throws ApiException.
     *
     * @param pollToken    The poll token.
     * @param tenantDomain The tenant domain.
     * @throws ApiException Expected exception for invalid inputs.
     */
    @Test(dataProvider = "invalidPollInputProvider", expectedExceptions = ApiException.class,
            expectedExceptionsMessageRegExp = "Missing the.*when polling flow.")
    public void testPollFlowWithInvalidInputs(String pollToken, String tenantDomain) throws ApiException {

        flowDataRetrievalClient.pollFlow(pollToken, tenantDomain);
    }

    /**
     * Test that an IOException while polling throws ApiException.
     *
     * @throws Exception Expected exception wrapping the IOException.
     */
    @Test(expectedExceptions = ApiException.class,
            expectedExceptionsMessageRegExp = "Error while invoking flow poll request.")
    public void testPollFlowIOException() throws Exception {

        try (MockedStatic<IdentityManagementEndpointUtil> endpointUtil = mockStatic(
                     IdentityManagementEndpointUtil.class);
             MockedStatic<HTTPClientManager> httpClientManager = mockPollClient()) {

            endpointUtil.when(() -> IdentityManagementEndpointUtil.getBasePath(
                    SUPER_TENANT_DOMAIN, "/api/server/v1/flow/poll", true, false)).thenReturn(FLOW_POLL_PATH);
            when(httpClient.execute(any(ClassicHttpRequest.class), any(HttpClientResponseHandler.class)))
                    .thenThrow(new IOException("Connection refused"));

            flowDataRetrievalClient.pollFlow(POLL_TOKEN, SUPER_TENANT_DOMAIN);
        }
    }

    /**
     * Test that the HTTP response handler does not build any org.json objects. JSON parsing must happen after
     * the HTTP client returns, so that org.json is never resolved while the httpclient5 frame is on the stack.
     *
     * @throws ApiException  If an API error occurs.
     * @throws IOException   If an I/O error occurs during mock setup.
     * @throws HttpException If the response handler fails.
     */
    @Test
    public void testResponseHandlerDoesNotParseJson() throws ApiException, IOException, HttpException {

        try (MockedStatic<IdentityManagementEndpointUtil> endpointUtil = mockStatic(
                     IdentityManagementEndpointUtil.class);
             MockedStatic<HTTPClientManager> httpClientManager = mockHttpClientManager(endpointUtil)) {

            FlowExecutionResponse response = flowDataRetrievalClient.executeFlow(
                    VALID_JSON_BODY, SUPER_TENANT_DOMAIN);

            // Invoke the handler that was passed to the HTTP client again, and inspect what it returns.
            ArgumentCaptor<HttpClientResponseHandler> handlerCaptor =
                    ArgumentCaptor.forClass(HttpClientResponseHandler.class);
            verify(httpClient).execute(any(ClassicHttpRequest.class), handlerCaptor.capture());
            when(httpEntity.getContent()).thenReturn(new ByteArrayInputStream(MOCK_RESPONSE_JSON.getBytes()));
            Object handlerResult = handlerCaptor.getValue().handleResponse(httpResponse);

            Assert.assertNotNull(handlerResult, "Response handler should return a value.");
            Assert.assertFalse(handlerResult instanceof JSONObject,
                    "Response handler should not return a JSONObject.");
            Assert.assertFalse(handlerResult instanceof FlowExecutionResponse,
                    "Response handler should not build the FlowExecutionResponse.");
            Assert.assertEquals(response.getResponse().getString("flowId"),
                    "c8e06de8-7123-44ac-8209-02be5b55387e", "Flow ID should match the expected value.");
        }
    }

    /**
     * Test that a non-JSON response body results in an ApiException.
     *
     * @throws ApiException Expected exception for the invalid response body.
     * @throws IOException  If an I/O error occurs during mock setup.
     */
    @Test(expectedExceptions = ApiException.class,
            expectedExceptionsMessageRegExp = "Error while invoking flow execution request.")
    public void testExecuteFlowWithNonJsonResponse() throws ApiException, IOException {

        when(httpEntity.getContent()).thenReturn(new ByteArrayInputStream("not-a-json".getBytes()));

        try (MockedStatic<IdentityManagementEndpointUtil> endpointUtil = mockStatic(
                     IdentityManagementEndpointUtil.class);
             MockedStatic<HTTPClientManager> httpClientManager = mockHttpClientManager(endpointUtil)) {

            flowDataRetrievalClient.executeFlow(VALID_JSON_BODY, SUPER_TENANT_DOMAIN);
        }
    }

    /**
     * Test that a non-JSON response body while polling results in an ApiException.
     *
     * @throws ApiException Expected exception for the invalid response body.
     * @throws IOException  If an I/O error occurs during mock setup.
     */
    @Test(expectedExceptions = ApiException.class,
            expectedExceptionsMessageRegExp = "Error while invoking flow poll request.")
    public void testPollFlowWithNonJsonResponse() throws ApiException, IOException {

        when(httpEntity.getContent()).thenReturn(new ByteArrayInputStream("not-a-json".getBytes()));

        try (MockedStatic<IdentityManagementEndpointUtil> endpointUtil = mockStatic(
                     IdentityManagementEndpointUtil.class);
             MockedStatic<HTTPClientManager> httpClientManager = mockPollClient()) {

            endpointUtil.when(() -> IdentityManagementEndpointUtil.getBasePath(
                    SUPER_TENANT_DOMAIN, "/api/server/v1/flow/poll", true, false)).thenReturn(FLOW_POLL_PATH);
            flowDataRetrievalClient.pollFlow(POLL_TOKEN, SUPER_TENANT_DOMAIN);
        }
    }

    /**
     * Test that an error status code and its JSON error body are both kept in the response.
     *
     * @throws ApiException If an API error occurs.
     * @throws IOException  If an I/O error occurs during mock setup.
     */
    @Test
    public void testExecuteFlowWithErrorResponse() throws ApiException, IOException {

        when(httpResponse.getCode()).thenReturn(400);
        when(httpEntity.getContent()).thenReturn(new ByteArrayInputStream(
                "{\"code\":\"FE-60001\",\"message\":\"Invalid request.\"}".getBytes()));

        try (MockedStatic<IdentityManagementEndpointUtil> endpointUtil = mockStatic(
                     IdentityManagementEndpointUtil.class);
             MockedStatic<HTTPClientManager> httpClientManager = mockHttpClientManager(endpointUtil)) {

            FlowExecutionResponse response = flowDataRetrievalClient.executeFlow(
                    VALID_JSON_BODY, SUPER_TENANT_DOMAIN);

            Assert.assertEquals(response.getStatusCode(), 400, "Status code should be 400.");
            Assert.assertEquals(response.getResponse().getString("code"), "FE-60001",
                    "Error code should match the expected value.");
        }
    }

    private MockedStatic<HTTPClientManager> mockHttpClientManager(
            MockedStatic<IdentityManagementEndpointUtil> endpointUtil) {

        endpointUtil.when(() -> IdentityManagementEndpointUtil.getBasePath(
                SUPER_TENANT_DOMAIN, "/api/server/v1/flow/execute", true, false))
                .thenReturn("https://localhost:9443/api/server/v1/flow/execute");
        return mockPollClient();
    }

    private MockedStatic<HTTPClientManager> mockPollClient() {

        MockedStatic<HTTPClientManager> httpClientManager = mockStatic(HTTPClientManager.class);
        httpClientManager.when(() -> HTTPClientManager.executeWithHttpClient(any()))
                .thenAnswer(invocation -> {
                    HTTPClientManager.HttpClientOperation<?, ?> operation = invocation.getArgument(0);
                    return operation.execute(httpClient);
                });
        return httpClientManager;
    }
}
