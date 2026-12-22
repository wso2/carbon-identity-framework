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
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package org.wso2.carbon.identity.mgt.endpoint.util.client.model.organization.v1;

import org.json.JSONObject;

/**
 * OrganizationCheckResponse model class.
 */
public class OrganizationCheckResponse {

    private final int statusCode;
    private final JSONObject response;

    /**
     * Constructor to initialize OrganizationCheckResponse with status code and response body.
     *
     * @param statusCode HTTP status code from the Organization Management API response.
     * @param response   JSONObject containing the response body from the Organization Management API.
     */
    public OrganizationCheckResponse(int statusCode, JSONObject response) {

        this.statusCode = statusCode;
        this.response = response;
    }

    /**
     * Get the HTTP status code from the Organization Management API response.
     *
     * @return HTTP status code as an integer.
     */
    public int getStatusCode() {

        return statusCode;
    }

    /**
     * Get the response as a JSONObject.
     *
     * @return JSONObject containing the response from the Organization Management API.
     */
    public JSONObject getResponse() {

        return response;
    }
}
