/*
 * Copyright (c) 2026, Choreo Labs LLC. (http://www.choreolabs.com)
 *
 * Choreo Labs LLC. licenses this file to you under the Apache License,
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
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.io.HttpClientResponseHandler;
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
import org.wso2.carbon.identity.mgt.endpoint.util.client.OrganizationDataRetrievalClient;
import org.wso2.carbon.identity.mgt.endpoint.util.client.model.organization.v1.OrganizationCheckResponse;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Test class for OrganizationDataRetrievalClient.
 */
@Listeners(MockitoTestNGListener.class)
public class OrganizationDataRetrievalClientTest {

    private static final String SUPER_TENANT_DOMAIN = "carbon.super";
    private static final String VALID_JSON_BODY = "{\"orgHandle\":\"wardrobe\"}";
    private static final String MOCK_RESPONSE_JSON = "{\"available\":true}";
    private static final String CHECK_HANDLE_PATH = "/api/server/v1/organizations/check-handle";
    private static final String CHECK_HANDLE_URL = "https://localhost:9443/t/" + SUPER_TENANT_DOMAIN
            + CHECK_HANDLE_PATH;
    private static final String APP_NAME = "admin";
    private static final String APP_PASSWORD = "p@ssw0rd";

    private final OrganizationDataRetrievalClient organizationDataRetrievalClient =
            new OrganizationDataRetrievalClient();

    @Mock
    private CloseableHttpClient httpClient;
    @Mock
    private ClassicHttpResponse httpResponse;
    @Mock
    private HttpEntity httpEntity;
    @Mock
    private IdentityManagementServiceUtil identityManagementServiceUtil;

    /**
     * Set up mock behavior before each test method.
     *
     * @throws IOException If an error occurs during mock setup.
     */
    @BeforeMethod
    public void setUp() throws IOException {

        lenient().when(httpClient.execute(any(ClassicHttpRequest.class), any(HttpClientResponseHandler.class)))
                .thenAnswer(invocation -> {
                    HttpClientResponseHandler<?> handler = invocation.getArgument(1);
                    return handler.handleResponse(httpResponse);
                });
        lenient().when(httpResponse.getCode()).thenReturn(200);
        lenient().when(httpResponse.getEntity()).thenReturn(httpEntity);
        InputStream inputStream = new ByteArrayInputStream(MOCK_RESPONSE_JSON.getBytes(StandardCharsets.UTF_8));
        lenient().when(httpEntity.getContent()).thenReturn(inputStream);
    }

    /**
     * Test a successful organization handle check request.
     *
     * @throws Exception If an error occurs.
     */
    @Test
    public void testCheckHandleSuccess() throws Exception {

        try (MockedStatic<IdentityManagementEndpointUtil> endpointUtil = mockStatic(
                     IdentityManagementEndpointUtil.class);
             MockedStatic<HTTPClientManager> httpClientManager = mockStatic(HTTPClientManager.class);
             MockedStatic<IdentityManagementServiceUtil> serviceUtil = mockStatic(
                     IdentityManagementServiceUtil.class)) {

            mockEndpointUtilAndHttp(endpointUtil, httpClientManager);
            mockCredentials(serviceUtil, APP_PASSWORD.toCharArray());

            OrganizationCheckResponse response = organizationDataRetrievalClient.checkHandle(
                    VALID_JSON_BODY, SUPER_TENANT_DOMAIN);

            Assert.assertNotNull(response, "Response should not be null.");
            Assert.assertEquals(response.getStatusCode(), 200, "Status code should be 200.");
            Assert.assertNotNull(response.getResponse(), "Response body should not be null.");
            Assert.assertTrue(response.getResponse().getBoolean("available"),
                    "Handle availability should match the expected value.");

            ArgumentCaptor<ClassicHttpRequest> request = ArgumentCaptor.forClass(ClassicHttpRequest.class);
            verify(httpClient).execute(request.capture(), any(HttpClientResponseHandler.class));
            Assert.assertEquals(request.getValue().getMethod(), "POST");
            Assert.assertEquals(request.getValue().getUri().toString(), CHECK_HANDLE_URL);
            Assert.assertEquals(request.getValue().getFirstHeader(HttpHeaders.ACCEPT).getValue(),
                    "application/json; charset=UTF-8");

            String authorizationHeader = request.getValue().getFirstHeader(HttpHeaders.AUTHORIZATION).getValue();
            Assert.assertEquals(authorizationHeader, "Client " + Base64.getEncoder().encodeToString(
                    (APP_NAME + ":" + APP_PASSWORD).getBytes(StandardCharsets.UTF_8)));
        }
    }

    /**
     * Test that only the organization handle is forwarded to the API, even if the incoming body has more fields.
     *
     * @throws Exception If an error occurs.
     */
    @Test
    public void testCheckHandleForwardsOnlyTheHandle() throws Exception {

        try (MockedStatic<IdentityManagementEndpointUtil> endpointUtil = mockStatic(
                     IdentityManagementEndpointUtil.class);
             MockedStatic<HTTPClientManager> httpClientManager = mockStatic(HTTPClientManager.class);
             MockedStatic<IdentityManagementServiceUtil> serviceUtil = mockStatic(
                     IdentityManagementServiceUtil.class)) {

            mockEndpointUtilAndHttp(endpointUtil, httpClientManager);
            mockCredentials(serviceUtil, APP_PASSWORD.toCharArray());

            organizationDataRetrievalClient.checkHandle(
                    "{\"orgHandle\":\"wardrobe\",\"unexpectedField\":\"value\"}", SUPER_TENANT_DOMAIN);

            ArgumentCaptor<ClassicHttpRequest> request = ArgumentCaptor.forClass(ClassicHttpRequest.class);
            verify(httpClient).execute(request.capture(), any(HttpClientResponseHandler.class));
            String forwardedBody = new String(request.getValue().getEntity().getContent().readAllBytes(),
                    StandardCharsets.UTF_8);
            Assert.assertEquals(forwardedBody, VALID_JSON_BODY,
                    "Only the organization handle should be forwarded to the API.");
        }
    }

    /**
     * Test that a non-JSON unauthorized response is reported as a gateway error.
     *
     * @throws Exception If an error occurs.
     */
    @Test
    public void testCheckHandleWithNonJsonAuthFailureResponse() throws Exception {

        try (MockedStatic<IdentityManagementEndpointUtil> endpointUtil = mockStatic(
                     IdentityManagementEndpointUtil.class);
             MockedStatic<HTTPClientManager> httpClientManager = mockStatic(HTTPClientManager.class);
             MockedStatic<IdentityManagementServiceUtil> serviceUtil = mockStatic(
                     IdentityManagementServiceUtil.class)) {

            mockEndpointUtilAndHttp(endpointUtil, httpClientManager);
            mockCredentials(serviceUtil, APP_PASSWORD.toCharArray());
            when(httpResponse.getCode()).thenReturn(401);
            when(httpEntity.getContent()).thenReturn(new ByteArrayInputStream(
                    "<html>Unauthorized</html>".getBytes(StandardCharsets.UTF_8)));

            OrganizationCheckResponse response = organizationDataRetrievalClient.checkHandle(
                    VALID_JSON_BODY, SUPER_TENANT_DOMAIN);

            Assert.assertEquals(response.getStatusCode(), 502,
                    "Backend authentication failure should be reported as a gateway error.");
            Assert.assertEquals(response.getResponse().length(), 0,
                    "Response body should be an empty JSON object.");
        }
    }

    /**
     * Test that a JSON forbidden response is reported as a gateway error.
     *
     * @throws Exception If an error occurs.
     */
    @Test
    public void testCheckHandleWithJsonAuthFailureResponse() throws Exception {

        try (MockedStatic<IdentityManagementEndpointUtil> endpointUtil = mockStatic(
                     IdentityManagementEndpointUtil.class);
             MockedStatic<HTTPClientManager> httpClientManager = mockStatic(HTTPClientManager.class);
             MockedStatic<IdentityManagementServiceUtil> serviceUtil = mockStatic(
                     IdentityManagementServiceUtil.class)) {

            mockEndpointUtilAndHttp(endpointUtil, httpClientManager);
            mockCredentials(serviceUtil, APP_PASSWORD.toCharArray());
            when(httpResponse.getCode()).thenReturn(403);
            when(httpEntity.getContent()).thenReturn(new ByteArrayInputStream(
                    "{\"code\":\"403\"}".getBytes(StandardCharsets.UTF_8)));

            OrganizationCheckResponse response = organizationDataRetrievalClient.checkHandle(
                    VALID_JSON_BODY, SUPER_TENANT_DOMAIN);

            Assert.assertEquals(response.getStatusCode(), 502,
                    "Backend authorization failure should be reported as a gateway error.");
            Assert.assertEquals(response.getResponse().length(), 0,
                    "Response body should be an empty JSON object.");
        }
    }

    /**
     * Test the organization handle check when the response entity is null.
     *
     * @throws Exception If an error occurs.
     */
    @Test
    public void testCheckHandleWithNullEntity() throws Exception {

        try (MockedStatic<IdentityManagementEndpointUtil> endpointUtil = mockStatic(
                     IdentityManagementEndpointUtil.class);
             MockedStatic<HTTPClientManager> httpClientManager = mockStatic(HTTPClientManager.class);
             MockedStatic<IdentityManagementServiceUtil> serviceUtil = mockStatic(
                     IdentityManagementServiceUtil.class)) {

            mockEndpointUtilAndHttp(endpointUtil, httpClientManager);
            mockCredentials(serviceUtil, APP_PASSWORD.toCharArray());
            when(httpResponse.getEntity()).thenReturn(null);

            OrganizationCheckResponse response = organizationDataRetrievalClient.checkHandle(
                    VALID_JSON_BODY, SUPER_TENANT_DOMAIN);

            Assert.assertNotNull(response, "Response should not be null.");
            Assert.assertEquals(response.getStatusCode(), 502,
                    "An unusable response with a successful status should be reported as a gateway error.");
            Assert.assertEquals(response.getResponse().length(), 0,
                    "Response body should be an empty JSON object.");
        }
    }

    /**
     * Test that a blank body received with a successful status is reported as a gateway error.
     *
     * @throws Exception If an error occurs.
     */
    @Test
    public void testCheckHandleWithBlankSuccessResponse() throws Exception {

        try (MockedStatic<IdentityManagementEndpointUtil> endpointUtil = mockStatic(
                     IdentityManagementEndpointUtil.class);
             MockedStatic<HTTPClientManager> httpClientManager = mockStatic(HTTPClientManager.class);
             MockedStatic<IdentityManagementServiceUtil> serviceUtil = mockStatic(
                     IdentityManagementServiceUtil.class)) {

            mockEndpointUtilAndHttp(endpointUtil, httpClientManager);
            mockCredentials(serviceUtil, APP_PASSWORD.toCharArray());
            when(httpEntity.getContent()).thenReturn(new ByteArrayInputStream(
                    "  ".getBytes(StandardCharsets.UTF_8)));

            OrganizationCheckResponse response = organizationDataRetrievalClient.checkHandle(
                    VALID_JSON_BODY, SUPER_TENANT_DOMAIN);

            Assert.assertNotNull(response, "Response should not be null.");
            Assert.assertEquals(response.getStatusCode(), 502,
                    "A blank body with a successful status should be reported as a gateway error.");
            Assert.assertEquals(response.getResponse().length(), 0,
                    "Response body should be an empty JSON object.");
        }
    }

    /**
     * Test that a non-JSON body received with a successful status is reported as a gateway error.
     *
     * @throws Exception If an error occurs.
     */
    @Test
    public void testCheckHandleWithNonJsonSuccessResponse() throws Exception {

        try (MockedStatic<IdentityManagementEndpointUtil> endpointUtil = mockStatic(
                     IdentityManagementEndpointUtil.class);
             MockedStatic<HTTPClientManager> httpClientManager = mockStatic(HTTPClientManager.class);
             MockedStatic<IdentityManagementServiceUtil> serviceUtil = mockStatic(
                     IdentityManagementServiceUtil.class)) {

            mockEndpointUtilAndHttp(endpointUtil, httpClientManager);
            mockCredentials(serviceUtil, APP_PASSWORD.toCharArray());
            when(httpEntity.getContent()).thenReturn(new ByteArrayInputStream(
                    "<html>Login</html>".getBytes(StandardCharsets.UTF_8)));

            OrganizationCheckResponse response = organizationDataRetrievalClient.checkHandle(
                    VALID_JSON_BODY, SUPER_TENANT_DOMAIN);

            Assert.assertNotNull(response, "Response should not be null.");
            Assert.assertEquals(response.getStatusCode(), 502,
                    "A non-JSON body with a successful status should be reported as a gateway error.");
            Assert.assertEquals(response.getResponse().length(), 0,
                    "Response body should be an empty JSON object.");
        }
    }

    /**
     * Test that missing client credentials throw ApiException instead of a NullPointerException.
     */
    @Test
    public void testCheckHandleWithMissingClientCredentials() {

        try (MockedStatic<IdentityManagementServiceUtil> serviceUtil = mockStatic(
                IdentityManagementServiceUtil.class)) {

            mockCredentials(serviceUtil, null);

            try {
                organizationDataRetrievalClient.checkHandle(VALID_JSON_BODY, SUPER_TENANT_DOMAIN);
                Assert.fail("Expected ApiException for missing client credentials.");
            } catch (ApiException e) {
                Assert.assertTrue(e.getMessage().contains("Client authentication credentials are not configured."),
                        "Unexpected error message: " + e.getMessage());
            }
        }
    }

    /**
     * Test that an empty client password throws ApiException instead of sending an empty credential.
     */
    @Test
    public void testCheckHandleWithEmptyClientPassword() {

        try (MockedStatic<IdentityManagementServiceUtil> serviceUtil = mockStatic(
                IdentityManagementServiceUtil.class)) {

            mockCredentials(serviceUtil, new char[0]);

            try {
                organizationDataRetrievalClient.checkHandle(VALID_JSON_BODY, SUPER_TENANT_DOMAIN);
                Assert.fail("Expected ApiException for an empty client password.");
            } catch (ApiException e) {
                Assert.assertTrue(e.getMessage().contains("Client authentication credentials are not configured."),
                        "Unexpected error message: " + e.getMessage());
            }
        }
    }

    /**
     * Data provider for invalid input scenarios.
     *
     * @return Test data with invalid request bodies and tenant domains.
     */
    @DataProvider(name = "invalidInputProvider")
    public Object[][] invalidInputProvider() {

        return new Object[][]{
                {null, SUPER_TENANT_DOMAIN},
                {"", SUPER_TENANT_DOMAIN},
                {"not-a-json", SUPER_TENANT_DOMAIN},
                {"{}", SUPER_TENANT_DOMAIN},
                {"{\"orgHandle\":123}", SUPER_TENANT_DOMAIN},
                {"{\"orgHandle\":\"\"}", SUPER_TENANT_DOMAIN},
                {"{\"orgHandle\":\"  \"}", SUPER_TENANT_DOMAIN},
                {VALID_JSON_BODY, null},
                {VALID_JSON_BODY, ""}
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
            expectedExceptionsMessageRegExp = "Missing the.*|Invalid request body.*")
    public void testCheckHandleWithInvalidInputs(String jsonBody, String tenantDomain) throws ApiException {

        organizationDataRetrievalClient.checkHandle(jsonBody, tenantDomain);
    }

    /**
     * Test that IOException during HTTP execution throws ApiException with an internal server error code.
     *
     * @throws Exception Expected exception wrapping the IOException.
     */
    @Test
    public void testCheckHandleIOException() throws Exception {

        try (MockedStatic<IdentityManagementEndpointUtil> endpointUtil = mockStatic(
                     IdentityManagementEndpointUtil.class);
             MockedStatic<HTTPClientManager> httpClientManager = mockStatic(HTTPClientManager.class);
             MockedStatic<IdentityManagementServiceUtil> serviceUtil = mockStatic(
                     IdentityManagementServiceUtil.class)) {

            mockEndpointUtilAndHttp(endpointUtil, httpClientManager);
            mockCredentials(serviceUtil, APP_PASSWORD.toCharArray());
            when(httpClient.execute(any(ClassicHttpRequest.class), any(HttpClientResponseHandler.class)))
                    .thenThrow(new IOException("Connection refused"));

            try {
                organizationDataRetrievalClient.checkHandle(VALID_JSON_BODY, SUPER_TENANT_DOMAIN);
                Assert.fail("Expected ApiException for an HTTP execution failure.");
            } catch (ApiException e) {
                Assert.assertEquals(e.getMessage(),
                        "Error while invoking organization handle check request.");
                Assert.assertEquals(e.getCode(), 500, "Request failure should use an internal server error code.");
            }
        }
    }

    private void mockEndpointUtilAndHttp(MockedStatic<IdentityManagementEndpointUtil> endpointUtil,
                                         MockedStatic<HTTPClientManager> httpClientManager) throws ApiException {

        endpointUtil.when(() -> IdentityManagementEndpointUtil.getBasePath(
                SUPER_TENANT_DOMAIN, CHECK_HANDLE_PATH, true, false)).thenReturn(CHECK_HANDLE_URL);
        mockHttpClientManager(httpClientManager);
    }

    private void mockHttpClientManager(MockedStatic<HTTPClientManager> httpClientManager) {

        httpClientManager.when(() -> HTTPClientManager.executeWithHttpClient(any()))
                .thenAnswer(invocation -> {
                    HTTPClientManager.HttpClientOperation<?, ?> operation = invocation.getArgument(0);
                    return operation.execute(httpClient);
                });
    }

    private void mockCredentials(MockedStatic<IdentityManagementServiceUtil> serviceUtil, char[] appPassword) {

        serviceUtil.when(IdentityManagementServiceUtil::getInstance).thenReturn(identityManagementServiceUtil);
        lenient().when(identityManagementServiceUtil.getAppName()).thenReturn(APP_NAME);
        lenient().when(identityManagementServiceUtil.getAppPassword()).thenReturn(appPassword);
    }
}
