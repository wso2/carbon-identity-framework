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

package org.wso2.carbon.identity.mgt.endpoint.util.client;

import org.apache.commons.codec.binary.Base64;
import org.apache.commons.lang.StringUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;
import org.wso2.carbon.identity.mgt.endpoint.util.IdentityManagementEndpointUtil;
import org.wso2.carbon.identity.mgt.endpoint.util.IdentityManagementServiceUtil;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/**
 * Client which interacts with the compatibility settings API to retrieve the compatibility settings of a tenant.
 */
public class CompatibilitySettingsRetrievalClient {

    private static final Log LOG = LogFactory.getLog(CompatibilitySettingsRetrievalClient.class);

    private static final String CLIENT = "Client ";
    private static final String AUTHORIZATION_HEADER = "Authorization";
    private static final String COMPATIBILITY_SETTINGS_API_RELATIVE_PATH =
            "/api/server/v1/configs/compatibility-settings";

    /**
     * Check whether a boolean compatibility setting is enabled for a tenant.
     * The given fallback value is returned when the setting is not available or cannot be retrieved.
     *
     * @param tenantDomain  Tenant domain.
     * @param settingGroup  Compatibility setting group name.
     * @param setting       Compatibility setting name.
     * @param fallbackValue Value to return when the setting cannot be resolved.
     * @return Whether the setting is enabled.
     */
    public boolean isSettingEnabled(String tenantDomain, String settingGroup, String setting,
                                    boolean fallbackValue) {

        try {
            JSONObject settings = getCompatibilitySettingsByGroup(tenantDomain, settingGroup);
            if (StringUtils.isBlank(setting) || !settings.has(setting) || settings.isNull(setting)) {
                if (LOG.isDebugEnabled()) {
                    LOG.debug("Compatibility setting: " + setting + " of group: " + settingGroup +
                            " is not available for tenant: " + tenantDomain + ". Using the fallback value: " +
                            fallbackValue);
                }
                return fallbackValue;
            }
            return Boolean.parseBoolean(String.valueOf(settings.get(setting)));
        } catch (CompatibilitySettingsRetrievalClientException e) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("Error while resolving compatibility setting: " + setting + " of group: " + settingGroup +
                        " for tenant: " + tenantDomain + ". Using the fallback value: " + fallbackValue, e);
            }
            return fallbackValue;
        }
    }

    /**
     * Retrieve the evaluated compatibility settings of the given setting group for a tenant.
     *
     * @param tenantDomain Tenant domain.
     * @param settingGroup Compatibility setting group name.
     * @return Settings of the group as a JSON object keyed by the setting name. Empty if no settings are available.
     * @throws CompatibilitySettingsRetrievalClientException If an error occurs while retrieving the settings.
     */
    private JSONObject getCompatibilitySettingsByGroup(String tenantDomain, String settingGroup)
            throws CompatibilitySettingsRetrievalClientException {

        if (StringUtils.isBlank(settingGroup)) {
            throw new CompatibilitySettingsRetrievalClientException("Compatibility setting group cannot be empty.");
        }

        try {
            HttpGet request = new HttpGet(getCompatibilitySettingsGroupEndpoint(tenantDomain, settingGroup));
            setAuthorizationHeader(request);

            String responseString = IdentityManagementEndpointUtil.getHttpClientResponseString(request);
            if (responseString == null) {
                // A null response means the API did not respond with HTTP 200.
                throw new CompatibilitySettingsRetrievalClientException("Unsuccessful response while retrieving " +
                        "compatibility settings of group: " + settingGroup + " for tenant: " + tenantDomain);
            }
            if (StringUtils.isBlank(responseString)) {
                return new JSONObject();
            }
            return new JSONObject(new JSONTokener(responseString));
        } catch (IOException | JSONException e) {
            throw new CompatibilitySettingsRetrievalClientException("Error while retrieving compatibility settings " +
                    "of group: " + settingGroup + " for tenant: " + tenantDomain, e);
        }
    }

    private String getCompatibilitySettingsGroupEndpoint(String tenantDomain, String settingGroup)
            throws CompatibilitySettingsRetrievalClientException {

        String context = COMPATIBILITY_SETTINGS_API_RELATIVE_PATH + "/" +
                URLEncoder.encode(settingGroup, StandardCharsets.UTF_8);
        try {
            return IdentityManagementEndpointUtil.getBasePath(tenantDomain, context);
        } catch (ApiException e) {
            throw new CompatibilitySettingsRetrievalClientException("Error while building url for context: " +
                    context, e);
        }
    }

    private void setAuthorizationHeader(HttpUriRequestBase httpMethod) {

        String toEncode = IdentityManagementServiceUtil.getInstance().getAppName() + ":"
                + String.valueOf(IdentityManagementServiceUtil.getInstance().getAppPassword());
        byte[] encoding = Base64.encodeBase64(toEncode.getBytes());
        String authHeader = new String(encoding, Charset.defaultCharset());
        httpMethod.addHeader(AUTHORIZATION_HEADER, CLIENT + authHeader);
    }
}
