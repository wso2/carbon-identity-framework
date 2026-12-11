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

import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.io.HttpClientResponseHandler;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.wso2.carbon.identity.mgt.endpoint.util.client.CompatibilitySettingsRetrievalClient;
import org.wso2.carbon.utils.httpclient5.HTTPClientUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for CompatibilitySettingsRetrievalClient class.
 */
public class CompatibilitySettingsRetrievalClientTest extends RetrievalClientBaseTest {

    private static final String SETTING_GROUP = "authenticationPortal";
    private static final String SETTING = "enableLegacyIdentifierFirstInputLabel";

    private final CompatibilitySettingsRetrievalClient compatibilitySettingsRetrievalClient =
            new CompatibilitySettingsRetrievalClient();

    @Test
    public void testIsSettingEnabledSendsExpectedRequest() throws Exception {

        setResponse("{\"" + SETTING + "\":\"true\",\"otherSetting\":\"false\"}");
        try (MockedStatic<IdentityManagementServiceUtil> identityMgtServiceUtil = mockStatic(
                IdentityManagementServiceUtil.class);
             MockedStatic<HTTPClientUtils> httpclientUtil = mockStatic(HTTPClientUtils.class)) {
            mockClients(identityMgtServiceUtil, httpclientUtil);

            Assert.assertTrue(compatibilitySettingsRetrievalClient.isSettingEnabled(SUPER_TENANT_DOMAIN,
                    SETTING_GROUP, SETTING, false));

            ArgumentCaptor<ClassicHttpRequest> requestCaptor = ArgumentCaptor.forClass(ClassicHttpRequest.class);
            verify(httpClient).execute(requestCaptor.capture(), any(HttpClientResponseHandler.class));
            Assert.assertEquals(requestCaptor.getValue().getMethod(), "GET");
            Assert.assertTrue(requestCaptor.getValue().getRequestUri()
                    .endsWith("/api/server/v1/configs/compatibility-settings/" + SETTING_GROUP));
            Assert.assertTrue(requestCaptor.getValue().getFirstHeader("Authorization").getValue()
                    .startsWith("Client "));
        }
    }

    @DataProvider(name = "unsuccessfulStatusCodes")
    public Object[][] unsuccessfulStatusCodes() {

        return new Object[][]{{401}, {403}, {404}, {500}};
    }

    @Test(dataProvider = "unsuccessfulStatusCodes")
    public void testIsSettingEnabledWithUnsuccessfulResponse(int statusCode) throws Exception {

        // Drop the successful response stubs of the base class, since a non-200 response body is never read.
        reset(httpResponse, httpEntity);
        when(httpResponse.getCode()).thenReturn(statusCode);
        try (MockedStatic<IdentityManagementServiceUtil> identityMgtServiceUtil = mockStatic(
                IdentityManagementServiceUtil.class);
             MockedStatic<HTTPClientUtils> httpclientUtil = mockStatic(HTTPClientUtils.class)) {
            mockClients(identityMgtServiceUtil, httpclientUtil);

            Assert.assertTrue(compatibilitySettingsRetrievalClient.isSettingEnabled(SUPER_TENANT_DOMAIN,
                    SETTING_GROUP, SETTING, true));
            Assert.assertFalse(compatibilitySettingsRetrievalClient.isSettingEnabled(SUPER_TENANT_DOMAIN,
                    SETTING_GROUP, SETTING, false));
        }
    }

    @Test
    public void testIsSettingEnabledWithBlankGroup() throws Exception {

        // No request is sent for a blank group, so drop the request stubs of the base class.
        reset(httpClientBuilder, httpClient, httpResponse, httpEntity, identityManagementServiceUtil);

        Assert.assertTrue(compatibilitySettingsRetrievalClient.isSettingEnabled(SUPER_TENANT_DOMAIN, " ",
                SETTING, true));
        Assert.assertFalse(compatibilitySettingsRetrievalClient.isSettingEnabled(SUPER_TENANT_DOMAIN, null,
                SETTING, false));
        verifyNoInteractions(httpClient);
    }

    @DataProvider(name = "isSettingEnabledData")
    public Object[][] isSettingEnabledData() {

        return new Object[][]{
                // Response, fallback value, expected result.
                {"{\"" + SETTING + "\":\"true\"}", false, true},
                {"{\"" + SETTING + "\":\"false\"}", true, false},
                {"{\"" + SETTING + "\":true}", false, true},
                {"{\"" + SETTING + "\":false}", true, false},
                {"{\"otherSetting\":\"false\"}", true, true},
                {"{\"otherSetting\":\"true\"}", false, false},
                {"{\"" + SETTING + "\":null}", true, true},
                {"{}", true, true},
                {"not-a-json", true, true},
                {"not-a-json", false, false},
                {"", true, true},
                {"", false, false}
        };
    }

    @Test(dataProvider = "isSettingEnabledData")
    public void testIsSettingEnabled(String response, boolean fallbackValue, boolean expected) throws Exception {

        setResponse(response);
        try (MockedStatic<IdentityManagementServiceUtil> identityMgtServiceUtil = mockStatic(
                IdentityManagementServiceUtil.class);
             MockedStatic<HTTPClientUtils> httpclientUtil = mockStatic(HTTPClientUtils.class)) {
            mockClients(identityMgtServiceUtil, httpclientUtil);

            boolean result = compatibilitySettingsRetrievalClient.isSettingEnabled(SUPER_TENANT_DOMAIN,
                    SETTING_GROUP, SETTING, fallbackValue);

            Assert.assertEquals(result, expected);
        }
    }

    @Test
    public void testIsSettingEnabledWhenRequestFails() throws Exception {

        when(httpEntity.getContent()).thenThrow(new IOException("Connection reset"));
        try (MockedStatic<IdentityManagementServiceUtil> identityMgtServiceUtil = mockStatic(
                IdentityManagementServiceUtil.class);
             MockedStatic<HTTPClientUtils> httpclientUtil = mockStatic(HTTPClientUtils.class)) {
            mockClients(identityMgtServiceUtil, httpclientUtil);

            Assert.assertTrue(compatibilitySettingsRetrievalClient.isSettingEnabled(SUPER_TENANT_DOMAIN,
                    SETTING_GROUP, SETTING, true));
            Assert.assertFalse(compatibilitySettingsRetrievalClient.isSettingEnabled(SUPER_TENANT_DOMAIN,
                    SETTING_GROUP, SETTING, false));
        }
    }

    private void mockClients(MockedStatic<IdentityManagementServiceUtil> identityMgtServiceUtil,
                             MockedStatic<HTTPClientUtils> httpclientUtil) {

        identityMgtServiceUtil.when(IdentityManagementServiceUtil::getInstance)
                .thenReturn(identityManagementServiceUtil);
        httpclientUtil.when(HTTPClientUtils::createClientWithCustomHostnameVerifier).thenReturn(httpClientBuilder);
    }

    private void setResponse(String response) throws IOException {

        when(httpEntity.getContent()).thenReturn(
                new ByteArrayInputStream(response.getBytes(StandardCharsets.UTF_8)));
    }
}
